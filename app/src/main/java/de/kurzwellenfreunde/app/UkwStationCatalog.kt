package de.kurzwellenfreunde.app

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

internal data class UkwStation(
    val frequencyKHz:Int,val station:String,val site:String,val country:String,
    val piCodes:List<String>,val ps:String,val point:QthPoint,val erpKw:Double?,val source:String
)
internal data class UkwCatalogPreview(val stations:List<UkwStation>,val rejected:Int)
internal data class UkwCandidate(val station:UkwStation,val path:QthPath?,val piMatch:Boolean,val piConflict:Boolean,
    val psMatch:Boolean,val relativeScore:Double?)
internal data class TefLogSelection(val telemetry:TefTelemetry,val station:UkwStation?=null)

internal object UkwStationCatalog {
    const val MAX_BYTES=8*1024*1024
    const val MAX_ROWS=50_000
    val header=listOf("frequency_mhz","station","site","country","pi","ps","latitude","longitude","erp_kw","source")
    // Individually researched public facts, not a bulk database or FMLIST export.
    val referenceStations=listOf(UkwStation(95400,"Antenne Münster","Fernmeldeturm Münster","Deutschland",listOf("D399"),"MUENSTER",
        QthPoint(51.95,7.666388889),null,"Einzelbeleg: Medienanstalten Public Value 12.11.2025 / MünsterWiki / Wikidata Q321329"))
    private val piPattern=Regex("[0-9A-F]{4}")
    private fun clean(value:String,max:Int,required:Boolean=false):String? {
        val s=value.trim()
        return s.takeIf{it.length<=max&&it.none{c->c.isISOControl()}&&(!required||it.isNotBlank())}
    }
    fun station(fields:List<String>):UkwStation? {
        if(fields.size!=header.size)return null
        val freq=RadioLogDraft.fmMHz(fields[0])?:return null
        val name=clean(fields[1],120,true)?:return null
        val site=clean(fields[2],120,true)?:return null
        val country=clean(fields[3],80,true)?:return null
        val pi=fields[4].trim().uppercase(Locale.ROOT)
        val codes=if(pi.isBlank())emptyList()else pi.split('/').map{it.trim()}.distinct()
        if(codes.size>8||codes.any{!piPattern.matches(it)||it=="0000"})return null
        val ps=clean(fields[5],8)?:return null
        val point=RadioLogDraft.pair(fields[6],fields[7])?:return null
        if(point.latitude==0.0&&point.longitude==0.0)return null
        val erp=fields[8].trim().let{if(it.isBlank())null else it.replace(',','.').toDoubleOrNull()?.takeIf{n->n.isFinite()&&n>0&&n<=10000}?:return null}
        val source=clean(fields[9],200,true)?:return null
        return UkwStation((freq*1000).roundToInt(),name,site,country,codes,ps,point,erp,source)
    }

    // One-line CSV records, semicolon separator, either plain or standard quoted cells.
    private fun fields(line:String):List<String>?{
        if(line.length>4096)return null
        val result=mutableListOf<String>()
        val value=StringBuilder()
        var quoted=false;var closed=false;var i=0
        while(i<line.length){
            val c=line[i++]
            if(quoted){
                if(c=='"'){
                    if(i<line.length&&line[i]=='"'){value.append('"');i++}else{quoted=false;closed=true}
                }else value.append(c)
            }else if(c==';'){
                result.add(value.toString());value.clear();closed=false
                if(result.size>=header.size)return null
            }else if(closed)return null
            else if(c=='"'){
                if(value.isNotEmpty())return null
                quoted=true
            }else value.append(c)
        }
        if(quoted)return null
        result.add(value.toString())
        return result
    }
    fun parse(text:String):UkwCatalogPreview{
        require(text.length<=MAX_BYTES){"Senderdatei zu groß."}
        val rows=text.removePrefix("\uFEFF").lineSequence().iterator()
        require(rows.hasNext()&&fields(rows.next())==header){"Sender-CSV: Kopfzeile entspricht nicht dem Format."}
        val stations=LinkedHashSet<UkwStation>();var rejected=0;var count=0
        while(rows.hasNext()){
            val row=rows.next()
            if(row.isBlank())continue
            require(++count<=MAX_ROWS){"Maximal $MAX_ROWS Sender pro Import."}
            val station=fields(row)?.let(this::station)
            if(station==null)rejected++ else stations.add(station)
        }
        return UkwCatalogPreview(stations.toList(),rejected)
    }
    fun encode(stations:List<UkwStation>):String {
        fun cell(value:String)="\""+value.replace("\"","\"\"")+"\""
        val out=StringBuilder(header.joinToString(";")).append('\n')
        stations.forEach{s->
            out.append(listOf((s.frequencyKHz/1000.0).toString(),s.station,s.site,s.country,s.piCodes.joinToString("/"),s.ps,
                s.point.latitude.toString(),s.point.longitude.toString(),s.erpKw?.toString().orEmpty(),s.source).joinToString(";"){cell(it)}).append('\n')
        }
        return out.toString()
    }
    fun fromLog(entry:RadioLogEntry):UkwStation? {
        if(entry.type!="UKW-DX")return null
        // Explicit mast coordinates only; never convert a vague locator into a fake mast.
        return station(listOf((entry.frequencyKHz/1000).toString(),entry.station,entry.site.ifBlank{"Eigener Eintrag"},entry.country.ifBlank{"Unbekannt"},
            entry.pi,entry.ps,entry.txLat,entry.txLon,"","Eigenes Logbuch"))
    }
    fun programHints(entries:List<RadioLogEntry>,telemetry:TefTelemetry):List<String>{
        val pi=telemetry.pi.trim().uppercase(Locale.ROOT)
        if(pi.isBlank())return emptyList()
        return entries.asSequence().filter{it.type=="UKW-DX"&&it.pi.trim().uppercase(Locale.ROOT)==pi}
            .sortedBy{abs(it.frequencyKHz-telemetry.mhz*1000)}
            .map{it.station}.filter{it.isNotBlank()}.distinct().take(12).toList()
    }
    fun candidates(stations:List<UkwStation>,telemetry:TefTelemetry,own:QthPoint?):List<UkwCandidate>{
        val khz=(telemetry.mhz*1000).roundToInt()
        val pi=telemetry.pi.trim().uppercase(Locale.ROOT)
        val ps=telemetry.ps.trim().uppercase(Locale.ROOT)
        return stations.asSequence().filter{abs(it.frequencyKHz-khz)<=10}.distinct().map{s->
            val path=own?.let{QthMath.path(it,s.point)}
            val match=pi.isNotBlank()&&pi in s.piCodes
            val conflict=pi.isNotBlank()&&s.piCodes.isNotEmpty()&&!match
            val psMatch=ps.isNotBlank()&&ps==s.ps.trim().uppercase(Locale.ROOT)
            // Relative free-space power/distance indicator only, not a reception prediction.
            val score=if(path!=null&&s.erpKw!=null)10*log10(s.erpKw)-20*log10(path.distanceKm.coerceAtLeast(.1)) else null
            UkwCandidate(s,path,match,conflict,psMatch,score)
        }.sortedWith(compareByDescending<UkwCandidate>{if(it.piMatch)2 else if(!it.piConflict)1 else 0}
            .thenByDescending{it.psMatch}.thenByDescending{it.relativeScore?:Double.NEGATIVE_INFINITY}
            .thenBy{it.path?.distanceKm?:Double.POSITIVE_INFINITY}.thenBy{it.station.station}).toList()
    }
}
