package de.kurzwellenfreunde.app

import kotlin.math.*

internal data class MapSite(val id:String,val point:QthPoint,val entries:List<SenderScheduleEntry>) {
    val title:String get()=entries.first().transmitter.ifBlank{entries.first().station.ifBlank{"Senderstandort"}}
}
internal data class MapViewport(val west:Double,val east:Double,val south:Double,val north:Double) {
    fun contains(p:QthPoint)=p.longitude in west..east&&p.latitude in south..north
    fun project(p:QthPoint):Pair<Float,Float> =
        ((p.longitude-west)/(east-west)).toFloat() to ((north-p.latitude)/(north-south)).toFloat()
    companion object {
        val WORLD=MapViewport(-180.0,180.0,-90.0,90.0)
        val EUROPE=MapViewport(-35.0,65.0,25.0,75.0)
        fun around(p:QthPoint):MapViewport {
            val west=(p.longitude-40).coerceIn(-180.0,100.0)
            val south=(p.latitude-20).coerceIn(-90.0,50.0)
            return MapViewport(west,west+80,south,south+40)
        }
    }
}

internal object WorldMapMath {
    fun point(entry:SenderScheduleEntry):QthPoint? {
        val lat=entry.latitude?:return null;val lon=entry.longitude?:return null
        if(lat !in -90.0..90.0||lon !in -180.0..180.0||(lat==0.0&&lon==0.0))return null
        return QthPoint(lat,lon)
    }
    fun siteId(point:QthPoint):String = "${(point.latitude*100).roundToInt()},${(point.longitude*100).roundToInt()}"
    fun sites(entries:List<SenderScheduleEntry>):List<MapSite> =
        entries.mapNotNull{e->point(e)?.let{it to e}}.groupBy{siteId(it.first)}.map{(id,group)->
            MapSite(id,group.first().first,group.map{it.second})
        }.sortedBy{it.title.lowercase()}

    private fun vec(p:QthPoint):DoubleArray {
        val lat=Math.toRadians(p.latitude);val lon=Math.toRadians(p.longitude)
        return doubleArrayOf(cos(lat)*cos(lon),cos(lat)*sin(lon),sin(lat))
    }
    /** Spherical interpolation; split at the antimeridian so map lines never jump across the world. */
    fun greatCircle(from:QthPoint,to:QthPoint):List<List<QthPoint>> {
        val path=QthMath.path(from,to)?:return emptyList()
        if(path.distanceKm<1e-6||path.bearingDegrees==null)return emptyList()
        val a=vec(from);val b=vec(to)
        val angle=acos((a[0]*b[0]+a[1]*b[1]+a[2]*b[2]).coerceIn(-1.0,1.0))
        val divisor=sin(angle)
        if(abs(divisor)<1e-10)return emptyList()
        val points=(0..64).map{i->
            if(i==0)from else if(i==64)to else {
                val t=i/64.0
                val m=sin((1.0-t)*angle)/divisor;val n=sin(t*angle)/divisor
                val x=m*a[0]+n*b[0];val y=m*a[1]+n*b[1];val z=m*a[2]+n*b[2]
                QthPoint(Math.toDegrees(atan2(z,hypot(x,y))),Math.toDegrees(atan2(y,x)))
            }
        }
        val segments=mutableListOf<MutableList<QthPoint>>()
        var line=mutableListOf(points.first())
        for((previous,next) in points.zipWithNext()){
            val difference=next.longitude-previous.longitude
            if(abs(difference)>180){
                val edge=if(previous.longitude>next.longitude)180.0 else -180.0
                val adjusted=next.longitude+if(edge>0)360.0 else -360.0
                val denominator=adjusted-previous.longitude
                val fraction=if(abs(denominator)<1e-12)0.0 else ((edge-previous.longitude)/denominator).coerceIn(0.0,1.0)
                val lat=previous.latitude+(next.latitude-previous.latitude)*fraction
                line.add(QthPoint(lat,edge));segments.add(line)
                line=mutableListOf(QthPoint(lat,-edge),next)
            }else line.add(next)
        }
        segments.add(line)
        return segments
    }
}
