package de.kurzwellenfreunde.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.Html
import android.util.AtomicFile
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

internal data class LogoCandidate(val title:String,val imageUrl:String,val sourceUrl:String,val author:String,val license:String)
internal data class StoredUkwLogo(val bitmap:Bitmap,val source:String,val author:String,val license:String)

internal object UkwLogoStore {
    private const val LIMIT=2*1024*1024
    fun key(station:String,pi:String,country:String):String =
        MessageDigest.getInstance("SHA-256").digest(listOf(station,pi,country).joinToString("|"){it.trim().uppercase(Locale.ROOT)}.toByteArray())
            .joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}
    fun allowedUrl(value:String,host:String):Boolean=runCatching{
        val u=URL(value)
        u.protocol=="https"&&u.host.equals(host,true)&&u.userInfo==null&&(u.port==-1||u.port==443)&&u.ref==null
    }.getOrDefault(false)
    private fun directory(context:Context)=File(context.filesDir,"ukw_logos").apply{mkdirs()}
    private fun file(context:Context,key:String):File{
        require(key.matches(Regex("[a-f0-9]{64}")))
        return File(directory(context),"$key.json")
    }
    private fun InputStream.bounded(max:Int):ByteArray {
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            val n=read(buffer);if(n<0)break
            require(out.size()+n<=max){"Datei ist zu groß."}
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
    private fun request(url:String,host:String,max:Int):ByteArray {
        require(allowedUrl(url,host))
        val conn=URL(url).openConnection() as HttpsURLConnection
        conn.instanceFollowRedirects=false
        conn.connectTimeout=7000;conn.readTimeout=7000
        conn.setRequestProperty("User-Agent","Kurzwellenfreunde/1.0 (https://github.com/firetvstick2k2-afk/Kurzwellenfreunde)")
        try{
            require(conn.responseCode==200){"Quelle aktuell nicht erreichbar."}
            require(conn.contentLengthLong<=max){"Datei ist zu groß."}
            if(host=="upload.wikimedia.org")require(conn.contentType?.substringBefore(';') in listOf("image/png","image/jpeg","image/webp")){"Bildformat nicht unterstützt."}
            return conn.inputStream.use{it.bounded(max)}
        }finally{conn.disconnect()}
    }
    fun acceptedLicense(code:String):Boolean {
        val c=code.lowercase(Locale.ROOT).trim()
        return c in listOf("public domain","pd","cc0","cc0 1.0")||
            Regex("cc by(-sa)? (1\\.0|2\\.0|2\\.5|3\\.0|4\\.0)").matches(c)
    }
    private fun plain(html:String):String=Html.fromHtml(html.take(4000),Html.FROM_HTML_MODE_LEGACY).toString().trim().take(240)
    suspend fun search(station:String):List<LogoCandidate> = withContext(Dispatchers.IO){
        val q=station.trim().take(100)
        require(q.isNotBlank())
        val query=URLEncoder.encode(q+" logo","UTF-8")
        val url="https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6&gsrlimit=12&gsrsearch=$query&prop=imageinfo&iiprop=url%7Cextmetadata&iiextmetadatafilter=LicenseShortName%7CArtist%7CCredit&iiurlwidth=256&format=json&formatversion=2"
        val root=JSONObject(String(request(url,"commons.wikimedia.org",LIMIT),Charsets.UTF_8))
        check(!root.has("error")){"Logo-Suche aktuell nicht verfügbar."}
        val pages=root.optJSONObject("query")?.optJSONArray("pages")
        val matches=mutableListOf<LogoCandidate>()
        if(pages!=null)for(i in 0 until minOf(pages.length(),12)){
            val page=pages.optJSONObject(i)?:continue
            val info=page.optJSONArray("imageinfo")?.optJSONObject(0)?:continue
            val meta=info.optJSONObject("extmetadata")?:continue
            fun m(k:String)=meta.optJSONObject(k)?.optString("value").orEmpty()
            val license=plain(m("LicenseShortName"))
            val img=info.optString("thumburl")
            val source=info.optString("descriptionurl")
            val author=plain(m("Artist").ifBlank{m("Credit")})
            if(!acceptedLicense(license)||!allowedUrl(img,"upload.wikimedia.org")||!allowedUrl(source,"commons.wikimedia.org"))continue
            if(license.startsWith("CC BY",true)&&author.isBlank())continue
            matches.add(LogoCandidate(page.optString("title").removePrefix("File:").take(160),img,source,author,license))
        }
        matches
    }
    private fun decode(bytes:ByteArray):Bitmap{
        val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
        require(options.outWidth in 1..8192&&options.outHeight in 1..8192){"Ungültiges Bild."}
        var sample=1
        while(maxOf(options.outWidth,options.outHeight)/sample>512)sample*=2
        val b=BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample})
            ?:error("Bild nicht lesbar.")
        val scale=minOf(1.0,256.0/maxOf(b.width,b.height))
        if(scale==1.0)return b
        val scaled=Bitmap.createScaledBitmap(b,(b.width*scale).toInt().coerceAtLeast(1),(b.height*scale).toInt().coerceAtLeast(1),true)
        if(scaled!==b)b.recycle()
        return scaled
    }
    private fun save(context:Context,key:String,bytes:ByteArray,source:String,author:String,license:String){
        val path=file(context,key)
        require(path.exists()||(directory(context).listFiles()?.count{it.extension=="json"}?:0)<300){"Bitte ein altes Senderlogo entfernen."}
        val bitmap=decode(bytes)
        val out=ByteArrayOutputStream()
        try{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,out))}finally{bitmap.recycle()}
        val payload=JSONObject().put("png",Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP))
            .put("source",source).put("author",author).put("license",license).toString().toByteArray()
        require(payload.size<=LIMIT)
        val dest=AtomicFile(path);val stream=dest.startWrite()
        try{stream.write(payload);dest.finishWrite(stream)}catch(e:Exception){dest.failWrite(stream);throw e}
    }
    suspend fun select(context:Context,key:String,item:LogoCandidate)=withContext(Dispatchers.IO){
        require(acceptedLicense(item.license)&&allowedUrl(item.sourceUrl,"commons.wikimedia.org"))
        save(context,key,request(item.imageUrl,"upload.wikimedia.org",LIMIT),item.sourceUrl,item.author,item.license)
    }
    suspend fun local(context:Context,key:String,uri:Uri)=withContext(Dispatchers.IO){
        val input=context.contentResolver.openInputStream(uri)?:error("Bild konnte nicht geöffnet werden.")
        save(context,key,input.use{it.bounded(LIMIT)},"","Eigene Bilddatei","Privat ausgewählt")
    }
    suspend fun load(context:Context,key:String):StoredUkwLogo?=withContext(Dispatchers.IO){
        runCatching{
            val p=file(context,key)
            if(!p.exists())return@runCatching null
            val j=JSONObject(String(AtomicFile(p).openRead().use{it.bounded(LIMIT)},Charsets.UTF_8))
            val image=Base64.decode(j.getString("png"),Base64.DEFAULT)
            StoredUkwLogo(decode(image),j.optString("source"),j.optString("author"),j.optString("license"))
        }.getOrNull()
    }
    suspend fun remove(context:Context,key:String)=withContext(Dispatchers.IO){AtomicFile(file(context,key)).delete()}
}
