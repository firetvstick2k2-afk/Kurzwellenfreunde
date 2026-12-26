package de.kurzwellenfreunde.app

import java.util.Locale
import kotlin.math.*

internal data class QthPoint(val latitude: Double, val longitude: Double)
internal data class QthPath(val distanceKm: Double, val bearingDegrees: Double?)

internal object QthMath {
    fun point(locator: String): QthPoint? =
        Maidenhead.toCoordinates(locator.trim().uppercase(Locale.ROOT))?.let { QthPoint(it.first,it.second) }

    fun coordinate(text: String, latitude: Boolean): Double? {
        val normalized = text.trim()
        if(normalized.length>24||!Regex("[-+]?[0-9]+([.,][0-9]+)?|[-+]?[.,][0-9]+").matches(normalized))return null
        return normalized.replace(',','.').toDoubleOrNull()?.takeIf {
            it.isFinite() && if(latitude) it in -90.0..90.0 else it in -180.0..180.0
        }
    }

    /** Great-circle estimate on a sphere, initial true-north azimuth. */
    fun path(from: QthPoint,to:QthPoint):QthPath? {
        if(from.latitude !in -90.0..90.0||to.latitude !in -90.0..90.0||
            from.longitude !in -180.0..180.0||to.longitude !in -180.0..180.0)return null
        val a=Math.toRadians(from.latitude);val b=Math.toRadians(to.latitude)
        val dLat=b-a;val dLon=Math.toRadians(to.longitude-from.longitude)
        val h=sin(dLat/2).pow(2)+cos(a)*cos(b)*sin(dLon/2).pow(2)
        val central=2*asin(sqrt(h.coerceIn(0.0,1.0)))
        val distance=6371.0*central
        val x=cos(a)*sin(b)-sin(a)*cos(b)*cos(dLon)
        val y=sin(dLon)*cos(b)
        val bearing=if(distance<1e-6||abs(Math.PI-central)<1e-8||abs(cos(a))<1e-12||hypot(x,y)<1e-12)null
            else (Math.toDegrees(atan2(y,x))+360.0)%360.0
        return QthPath(distance,bearing)
    }

    fun between(from:String,to:String):QthPath? {
        val a=point(from)?:return null;val b=point(to)?:return null
        return path(a,b)
    }
    fun logPath(entry:RadioLogEntry):QthPath? {
        val a=RadioLogDraft.pair(entry.rxLat,entry.rxLon)?:point(entry.ownQth)?:return null
        val b=RadioLogDraft.pair(entry.txLat,entry.txLon)?:point(entry.otherQth)?:return null
        return path(a,b)
    }
    fun compass(degrees: Double): String =
        listOf("N","NO","O","SO","S","SW","W","NW")[(floor((degrees+22.5)/45.0).toInt()+8)%8]
}

internal data class DxRecord(val entry:RadioLogEntry,val path:QthPath)
internal data class DxStatistics(
    val total:Int,val swl:Int,val cb:Int,val afu:Int,val differentStations:Int,val countries:Int,
    val bands:List<Pair<String,Int>>,val distanceCount:Int,val record:DxRecord?,val ukw:Int=0
)
internal object DxStatisticsMath {
    fun band(frequencyKHz:Double):String = when {
        frequencyKHz<30.0 -> "VLF"
        frequencyKHz<300.0 -> "LW / LF"
        frequencyKHz<3000.0 -> "MW / MF"
        frequencyKHz<30000.0 -> "KW / HF"
        frequencyKHz<300000.0 -> "VHF"
        frequencyKHz<3000000.0 -> "UHF"
        else -> "SHF"
    }
    fun summarize(entries:List<RadioLogEntry>):DxStatistics {
        fun distinct(values:List<String>)=values.map{it.trim().uppercase(Locale.ROOT)}.filter{it.isNotBlank()}.distinct().size
        val counts=entries.groupingBy{band(it.frequencyKHz)}.eachCount()
        val bands=listOf("VLF","LW / LF","MW / MF","KW / HF","VHF","UHF","SHF")
            .mapNotNull{b->counts[b]?.let{b to it}}
        val distances=entries.mapNotNull{e->QthMath.logPath(e)?.let{DxRecord(e,it)}}
        return DxStatistics(entries.size,entries.count{it.type=="SWL"},entries.count{it.type=="CB"},entries.count{it.type=="AFU"},
            distinct(entries.map{it.station}),distinct(entries.map{it.country}),bands,distances.size,distances.maxByOrNull{it.path.distanceKm},entries.count{it.type=="UKW-DX"})
    }
}
