package de.kurzwellenfreunde.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal fun tefPathViewport(own:QthPoint,station:QthPoint):MapViewport{
    if(abs(own.longitude-station.longitude)>180.0)return MapViewport.WORLD
    val lonSpan=max(.5,abs(own.longitude-station.longitude)*1.4)
    val latSpan=max(.3,abs(own.latitude-station.latitude)*1.4)
    val width=max(lonSpan,latSpan*1.6).coerceAtMost(360.0)
    val height=max(latSpan,width/2.0).coerceAtMost(180.0)
    val west=((own.longitude+station.longitude)/2-width/2).coerceIn(-180.0,180.0-width)
    val south=((own.latitude+station.latitude)/2-height/2).coerceIn(-90.0,90.0-height)
    return MapViewport(west,west+width,south,south+height)
}
@Composable
internal fun TefCandidateMap(candidates:List<UkwCandidate>,own:QthPoint?,selected:UkwStation?,onSelect:(UkwStation)->Unit){
    val context=LocalContext.current
    var land by remember{mutableStateOf<List<List<QthPoint>>>(emptyList())}
    var mapError by remember{mutableStateOf(false)}
    var view by remember{mutableStateOf("Europa")}
    LaunchedEffect(Unit){
        try{land=withContext(Dispatchers.IO){
            val a=JSONArray(context.assets.open("natural_earth_land_tenths.json").bufferedReader().use{it.readText()})
            List(a.length()){i->val ring=a.getJSONArray(i);List(ring.length()){j->val p=ring.getJSONArray(j);QthPoint(p.getDouble(1)/10,p.getDouble(0)/10)}}
        }}catch(e:CancellationException){throw e}catch(_:Exception){mapError=true}
    }
    val viewport=when(view){
        "Ziel"->if(own!=null&&selected!=null)tefPathViewport(own,selected.point)else MapViewport.EUROPE
        "Welt"->MapViewport.WORLD
        else->MapViewport.EUROPE
    }
    LaunchedEffect(selected){if(selected!=null)view=if(own!=null)"Ziel" else "Welt"}
    val arc=remember(own,selected){if(own!=null&&selected!=null)WorldMapMath.greatCircle(own,selected.point)else emptyList()}
    val accent=MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf("Welt","Europa","Ziel").forEach{v->FilterChip(selected=view==v,enabled=v!="Ziel"||own!=null&&selected!=null,onClick={view=v},label={Text(v)})}
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.7f).pointerInput(candidates,viewport){
        detectTapGestures{tap->
            val nearest=candidates.filter{viewport.contains(it.station.point)}.minByOrNull{
                val (x,y)=viewport.project(it.station.point)
                hypot((tap.x-x*size.width).toDouble(),(tap.y-y*size.height).toDouble())
            }
            if(nearest!=null){
                val(x,y)=viewport.project(nearest.station.point)
                if(hypot((tap.x-x*size.width).toDouble(),(tap.y-y*size.height).toDouble())<=22.dp.toPx())onSelect(nearest.station)
            }
        }
    }){
        drawRect(Color(0xff081321))
        fun position(p:QthPoint):Offset{val(x,y)=viewport.project(p);return Offset(x*size.width,y*size.height)}
        clipRect{
            land.forEach{ring->
                if(ring.size>=4){
                    val p=Path();val first=position(ring.first());p.moveTo(first.x,first.y)
                    ring.drop(1).forEach{val q=position(it);p.lineTo(q.x,q.y)}
                    p.close();drawPath(p,Color(0xff253b52));drawPath(p,Color(0xff537994),style=Stroke(.5f))
                }
            }
            for(i in 1..4){
                val x=size.width*i/5;val y=size.height*i/5
                drawLine(Color(0xff537994).copy(alpha=.2f),Offset(x,0f),Offset(x,size.height))
                drawLine(Color(0xff537994).copy(alpha=.2f),Offset(0f,y),Offset(size.width,y))
            }
            candidates.filter{viewport.contains(it.station.point)}.forEach{
                drawCircle(if(it.piMatch)Color(0xff80c5ff)else accent.copy(alpha=.65f),radius=4.dp.toPx(),center=position(it.station.point))
            }
            arc.forEach{line->line.zipWithNext().forEach{(a,b)->drawLine(Color(0xffffd16b),position(a),position(b),strokeWidth=2.dp.toPx())}}
            if(own!=null&&viewport.contains(own))drawCircle(Color(0xff4dd78b),radius=5.dp.toPx(),center=position(own))
            if(selected!=null&&viewport.contains(selected.point))drawCircle(Color(0xffffd16b),radius=7.dp.toPx(),center=position(selected.point),style=Stroke(2.dp.toPx()))
        }
    }
    Text("Grün: eigener QTH · Blau: Kandidaten · Gelb: ausgewählter Mast. Offline-Küstenkarte, Made with Natural Earth.",style=MaterialTheme.typography.labelSmall)
    if(mapError)Text("Küstenkarte nicht verfügbar; Koordinaten bleiben in der Liste.",style=MaterialTheme.typography.bodySmall)
}
