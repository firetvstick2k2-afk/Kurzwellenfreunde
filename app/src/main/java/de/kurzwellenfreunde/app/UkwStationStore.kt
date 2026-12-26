package de.kurzwellenfreunde.app

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

internal class UkwStationStore(context:Context){
    private val app=context.applicationContext
    private val file=AtomicFile(File(app.filesDir,"ukw_station_catalog.csv"))
    private fun bounded(input:InputStream):String{
        val out=ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){
            val n=input.read(buffer);if(n<0)break
            require(out.size()+n<=UkwStationCatalog.MAX_BYTES){"Senderdatei zu groß (maximal 8 MiB)."}
            out.write(buffer,0,n)
        }
        return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(out.toByteArray())).toString()
    }
    private fun read():List<UkwStation>{
        val text=try{file.openRead().use{bounded(it)}}catch(e:FileNotFoundException){
            if(!file.baseFile.exists())return emptyList() else throw e
        }
        val result=UkwStationCatalog.parse(text)
        require(result.rejected==0){"Lokaler Senderbestand konnte nicht gelesen werden."}
        return result.stations
    }
    suspend fun load():List<UkwStation> = withContext(Dispatchers.IO){synchronized(guard){read()}}
    suspend fun preview(uri:Uri):UkwCatalogPreview=withContext(Dispatchers.IO){
        val text=app.contentResolver.openInputStream(uri)?.use{bounded(it)}?:error("Senderdatei nicht lesbar.")
        UkwStationCatalog.parse(text)
    }
    suspend fun merge(new:List<UkwStation>):Pair<List<UkwStation>,Int> = withContext(Dispatchers.IO){
        synchronized(guard){
            val existing=read()
            val merged=(existing+new).distinct()
            require(merged.size<=UkwStationCatalog.MAX_ROWS){"Maximal 50.000 Sendestandorte im lokalen Bestand."}
            val bytes=UkwStationCatalog.encode(merged).toByteArray(Charsets.UTF_8)
            require(bytes.size<=UkwStationCatalog.MAX_BYTES){"Senderbestand zu groß."}
            val output=file.startWrite()
            try{output.write(bytes);file.finishWrite(output)}catch(e:Exception){file.failWrite(output);throw e}
            merged to (merged.size-existing.size)
        }
    }
    companion object{private val guard=Any()}
}
