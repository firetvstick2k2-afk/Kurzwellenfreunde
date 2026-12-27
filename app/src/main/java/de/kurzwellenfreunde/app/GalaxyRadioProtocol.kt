package de.kurzwellenfreunde.app

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.math.BigDecimal
import java.util.Locale

internal enum class GalaxyMode(val wire:Int,val unit:String){
    FM(0,"MHz"),AM(3,"kHz"),USB(2,"kHz"),LSB(1,"kHz");
    companion object{fun fromWire(value:Int)=entries.firstOrNull{it.wire==value}}
}
internal data class GalaxyRadioState(
    val hz:Long,val mode:GalaxyMode,val station:String,val radioText:String,val pty:String,
    val band:String,val stereo:Boolean,val rssi:Int,val snr:Int,val volume:Int
)
internal object GalaxyControlMath{
    fun parse(input:String,mode:GalaxyMode):Long?{
        val value=input.trim().replace(',','.')
        if(!value.matches(Regex("[0-9]{1,6}(?:\\.[0-9]{1,3})?")))return null
        val hz=runCatching{BigDecimal(value).multiply(BigDecimal(if(mode==GalaxyMode.FM)1_000_000 else 1000)).longValueExact()}.getOrNull()?:return null
        return hz.takeIf{valid(it,mode)}
    }
    fun valid(hz:Long,mode:GalaxyMode)=when(mode){
        GalaxyMode.FM -> hz in 64_000_000L..108_000_000L&&hz%10_000L==0L
        GalaxyMode.AM -> hz in 100_000L..30_000_000L&&hz%1000L==0L
        GalaxyMode.USB,GalaxyMode.LSB -> hz in 1_800_000L..30_000_000L
    }
    fun label(hz:Long,mode:GalaxyMode):String{
        val divider=if(mode==GalaxyMode.FM)1_000_000 else 1000
        return if(mode==GalaxyMode.FM)String.format(Locale.US,"%.2f",hz.toDouble()/divider)
        else BigDecimal(hz).divide(BigDecimal(divider)).stripTrailingZeros().toPlainString()
    }
}
internal sealed class GalaxyCommand(val path:String){
    class Tune(val hz:Long,val mode:GalaxyMode):GalaxyCommand("/radio/tune"){
        init{require(GalaxyControlMath.valid(hz,mode))}
        override fun body()="freq=$hz&mode=${mode.name}"
    }
    class Step(val up:Boolean):GalaxyCommand("/radio/step"){
        override fun body()="direction="+if(up)"up" else "down"
    }
    class Volume(val value:Int):GalaxyCommand("/radio/volume"){
        init{require(value in 0..63)}
        override fun body()="volume=$value"
    }
    abstract fun body():String
}
internal data class GalaxyHttpResponse(val code:Int,val headers:Map<String,String>,val body:String)

// A strictly bounded HTTP reader for the small JSON replies of the user's
// local radio. No redirect, cookies, HTML or external URL handling.
internal object GalaxyHttpWire{
    private const val MAX_BODY=16_384
    private fun line(input:InputStream):String{
        val out=ByteArrayOutputStream()
        while(out.size()<2048){
            val b=input.read()
            if(b<0)throw IllegalStateException("HTTP-Antwort unvollständig")
            if(b==10)return out.toString(Charsets.US_ASCII.name()).trimEnd('\r')
            out.write(b)
        }
        throw IllegalStateException("HTTP-Zeile zu lang")
    }
    private fun exact(input:InputStream,out:ByteArrayOutputStream,count:Int,limit:Int){
        require(count in 0..(limit-out.size()))
        val buf=ByteArray(minOf(1024,count.coerceAtLeast(1)))
        var remaining=count
        while(remaining>0){
            val n=input.read(buf,0,minOf(remaining,buf.size))
            if(n<=0)throw IllegalStateException("HTTP-Antwort unvollständig")
            out.write(buf,0,n);remaining-=n
        }
    }
    fun read(input:InputStream,limit:Int=MAX_BODY):GalaxyHttpResponse{
        require(limit in 1..160_000)
        val first=line(input)
        val code=Regex("HTTP/1\\.[01] ([0-9]{3})(?: .*)?").matchEntire(first)?.groupValues?.get(1)?.toIntOrNull()
            ?:throw IllegalStateException("Keine HTTP-Antwort")
        val headers=linkedMapOf<String,String>()
        var count=0
        while(true){
            val h=line(input)
            if(h.isEmpty())break
            if(++count>40)throw IllegalStateException("HTTP-Header zu groß")
            val split=h.indexOf(':');require(split>0)
            val key=h.substring(0,split).trim().lowercase(Locale.ROOT)
            require(key !in headers || key !in listOf("content-length","transfer-encoding"))
            headers[key]=h.substring(split+1).trim()
        }
        val out=ByteArrayOutputStream()
        val encoding=headers["transfer-encoding"]
        val length=headers["content-length"]
        if(encoding!=null){
            require(encoding.equals("chunked",ignoreCase=true)&&length==null)
            while(true){
                val n=line(input).substringBefore(';').trim().toIntOrNull(16)?:error("Ungültiger HTTP-Chunk")
                if(n==0){require(line(input).isEmpty());break}
                exact(input,out,n,limit);require(line(input).isEmpty())
            }
        }else if(length!=null){
            exact(input,out,length.toIntOrNull()?:error("Ungültige HTTP-Länge"),limit)
        }else{
            val buf=ByteArray(1024)
            while(true){val n=input.read(buf);if(n<0)break;if(n==0)continue;require(out.size()+n<=limit);out.write(buf,0,n)}
        }
        return GalaxyHttpResponse(code,headers,out.toString(Charsets.UTF_8.name()))
    }
}
