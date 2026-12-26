package de.kurzwellenfreunde.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.Locale
import kotlin.math.hypot

@Composable
internal fun StationMapScreen(entries:List<SenderScheduleEntry>,initial:SenderScheduleEntry?,
    onBack:()->Unit,onLog:(SenderScheduleEntry)->Unit) {
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("kurzwellenfreunde_settings",android.content.Context.MODE_PRIVATE)}
    val revision=rememberPreferenceRevision(prefs)
    val ownLocator=remember(revision){prefs.getString("location_value","").orEmpty().takeIf{prefs.getString("location_type","") in listOf("gps","locator")}.orEmpty()}
    val own=remember(ownLocator){QthMath.point(ownLocator)}
    val sites=remember(entries){WorldMapMath.sites(entries)}
    var selectedId by rememberSaveable{mutableStateOf(initial?.let{WorldMapMath.point(it)}?.let{WorldMapMath.siteId(it)})}
    var query by rememberSaveable{mutableStateOf("")}
    var view by rememberSaveable{mutableStateOf("Welt")}
    val selected=sites.firstOrNull{it.id==selectedId}
    val shown=remember(sites,query){sites.filter{site->query.isBlank()||site.title.contains(query.trim(),true)||
        site.entries.any{e->e.station.contains(query.trim(),true)||e.country.contains(query.trim(),true)||e.frequencyKHz.toString().contains(query.trim().replace(',','.'))}}}
    val viewport=when(view){"Europa"->MapViewport.EUROPE;"Ziel"->selected?.point?.let{MapViewport.around(it)}?:MapViewport.WORLD;else->MapViewport.WORLD}
    val path=remember(own,selected?.point){if(own!=null&&selected!=null)QthMath.path(own,selected.point)else null}
    val arc=remember(own,selected?.point){if(own!=null&&selected!=null)WorldMapMath.greatCircle(own,selected.point)else emptyList()}
    var land by remember{mutableStateOf<List<List<QthPoint>>>(emptyList())}
    var mapError by remember{mutableStateOf(false)}
    LaunchedEffect(Unit){
        try {
            land=withContext(Dispatchers.IO){
                val raw=context.assets.open("natural_earth_land_tenths.json").bufferedReader().use{it.readText()}
                val array=JSONArray(raw)
                List(array.length()){i->
                    val ring=array.getJSONArray(i)
                    List(ring.length()){j->val p=ring.getJSONArray(j);QthPoint(p.getDouble(1)/10,p.getDouble(0)/10)}
                }
            }
        }catch(cancelled:CancellationException){throw cancelled}
        catch(_:Exception){mapError=true}
    }
    val listState=rememberLazyListState()
    val scope=rememberCoroutineScope()
    BackHandler{onBack()}
    LazyColumn(Modifier.fillMaxSize(),state=listState,contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item("mapHeader"){
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton(onClick=onBack){Text("Zurück")}
                Text("Weltkarte",fontSize=24.sp,fontWeight=FontWeight.Bold)
            }
            Text("${sites.size} Standorte aus ${entries.count{WorldMapMath.point(it)!=null}} Sendeplanzeilen mit Koordinaten.")
            Text(if(own==null)"Eigenen QTH unter Mehr → Standort speichern." else "Eigener QTH: $ownLocator (Rastermitte)",
                style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf("Welt","Europa","Ziel").forEach{v->FilterChip(selected=view==v,enabled=v!="Ziel"||selected!=null,onClick={view=v},label={Text(v)})}
            }
            val bg=Color(0xff081321);val ground=Color(0xff253b52);val coast=Color(0xff537994);val accent=MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxWidth().aspectRatio(2f).pointerInput(shown,viewport) {
                detectTapGestures{tap->
                    val visible=shown.filter{viewport.contains(it.point)}
                    val nearest=visible.minByOrNull{site->
                        val(x,y)=viewport.project(site.point);hypot((tap.x-x*size.width).toDouble(),(tap.y-y*size.height).toDouble())
                    }
                    if(nearest!=null){
                        val(x,y)=viewport.project(nearest.point)
                        if(hypot((tap.x-x*size.width).toDouble(),(tap.y-y*size.height).toDouble())<=20.dp.toPx().toDouble())selectedId=nearest.id
                    }
                }
            }){
                drawRect(bg)
                fun position(p:QthPoint):Offset {
                    val(x,y)=viewport.project(p);return Offset(x*size.width,y*size.height)
                }
                clipRect{
                    land.forEach{ring->
                        if(ring.size>=4){
                            val p=Path();val first=position(ring.first());p.moveTo(first.x,first.y)
                            ring.drop(1).forEach{v->val pt=position(v);p.lineTo(pt.x,pt.y)}
                            p.close();drawPath(p,ground);drawPath(p,coast.copy(alpha=.65f),style=Stroke(.5f))
                        }
                    }
                    for(lon in -180..180 step 30){
                        if(lon.toDouble() in viewport.west..viewport.east)
                            drawLine(coast.copy(alpha=.25f),position(QthPoint(viewport.south,lon.toDouble())),position(QthPoint(viewport.north,lon.toDouble())),strokeWidth=.7f)
                    }
                    for(lat in -90..90 step 30){
                        if(lat.toDouble() in viewport.south..viewport.north)
                            drawLine(coast.copy(alpha=.25f),position(QthPoint(lat.toDouble(),viewport.west)),position(QthPoint(lat.toDouble(),viewport.east)),strokeWidth=.7f)
                    }
                    shown.filter{viewport.contains(it.point)}.forEach{site->drawCircle(accent.copy(alpha=.8f),radius=2.8.dp.toPx(),center=position(site.point))}
                    arc.forEach{line->line.zipWithNext().forEach{(a,b)->drawLine(Color(0xffffd16b),position(a),position(b),strokeWidth=2.dp.toPx())}}
                    if(own!=null&&viewport.contains(own))drawCircle(Color(0xff4dd78b),radius=5.dp.toPx(),center=position(own))
                    if(selected!=null&&viewport.contains(selected.point))drawCircle(Color(0xffffd16b),radius=6.dp.toPx(),center=position(selected.point),style=Stroke(2.dp.toPx()))
                }
            }
            Text("Grün: eigener QTH · Blau: Sender · Gelb: ausgewählter Großkreisweg. Made with Natural Earth.",
                style=MaterialTheme.typography.labelSmall)
            if(mapError)Text("Küstenkarte nicht verfügbar · Standorte bleiben in der Liste.",color=MaterialTheme.colorScheme.error)
            Text("Geplanter Senderstandort, keine bestätigte Empfangsstrecke oder Feldstärke. Tippe auf einen Punkt oder wähle einen Standort.",style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(query,{query=it.take(100)},label={Text("Standort / Sender suchen")},singleLine=true,modifier=Modifier.fillMaxWidth())
        }
        if(selected!=null){
            item("selected_site"){
                Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
                    Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(selected.title,fontWeight=FontWeight.Bold,fontSize=18.sp)
                        Text(String.format(Locale.GERMANY,"%.3f°, %.3f° · %s",selected.point.latitude,selected.point.longitude,
                            Maidenhead.fromCoordinates(selected.point.latitude,selected.point.longitude)))
                        if(path!=null){
                            Text(String.format(Locale.GERMANY,"≈ %.1f km",path.distanceKm),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                            Text(path.bearingDegrees?.let{String.format(Locale.GERMANY,"Startpeilung %.1f° (%s)",it,QthMath.compass(it))} ?: "Richtung nicht eindeutig")
                        }
                        Text("${selected.entries.size} Sendeplanzeilen an diesem Ort")
                    }
                }
            }
            items(selected.entries){entry->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Column(Modifier.weight(1f)){Text(entry.station,fontWeight=FontWeight.Bold);Text(String.format(Locale.GERMANY,"%.1f kHz · %s UTC",entry.frequencyKHz,entry.timeUtc),style=MaterialTheme.typography.bodySmall)}
                    TextButton(onClick={onLog(entry)}){Text("＋ Logbuch")}
                }
            }
        }
        item("site_header"){Text("Standorte · ${shown.size}",fontWeight=FontWeight.Bold)}
        items(shown,key={it.id}){site->
            OutlinedButton(onClick={selectedId=site.id;if(!viewport.contains(site.point))view="Ziel";scope.launch{listState.animateScrollToItem(0)}},modifier=Modifier.fillMaxWidth()){
                Column(Modifier.weight(1f)){
                    Text(site.title,fontWeight=FontWeight.Bold)
                    Text(site.entries.first().station+" · ${site.entries.size} Sendungen",style=MaterialTheme.typography.bodySmall)
                }
                if(site.id==selectedId)Text("✓")
            }
        }
        if(shown.isEmpty())item("no_sites"){Text("Keine passenden Sender mit hinterlegten Koordinaten. AOKI-Sendeplandaten prüfen. Fehlende Standorte werden nicht geraten.")}
    }
}
