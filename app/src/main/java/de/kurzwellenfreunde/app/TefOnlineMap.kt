package de.kurzwellenfreunde.app

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.RectF
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.util.Locale
import kotlin.math.abs

private const val OPENFREEMAP_STYLE="https://tiles.openfreemap.org/styles/dark"
private const val TX_SOURCE="kw-tef-tx"
private const val RX_SOURCE="kw-tef-rx"
private const val CHOSEN_SOURCE="kw-tef-chosen"
private const val PATH_SOURCE="kw-tef-path"
private const val TX_LAYER="kw-tef-tx-markers"
private fun key(s:UkwStation)=listOf(s.frequencyKHz,s.station,s.site,s.country,s.point.latitude,s.point.longitude,s.source).joinToString("|")
private fun point(p:QthPoint)=Point.fromLngLat(p.longitude,p.latitude)
private fun latLng(p:QthPoint)=LatLng(p.latitude,p.longitude)

private fun Context.lifecycleOwner():LifecycleOwner?{
    var ctx:Context=this
    while(true){
        if(ctx is LifecycleOwner)return ctx
        if(ctx !is ContextWrapper||ctx.baseContext===ctx)return null
        ctx=ctx.baseContext
    }
}
private fun addOverlays(style:Style){
    listOf(TX_SOURCE,RX_SOURCE,CHOSEN_SOURCE,PATH_SOURCE).forEach{style.addSource(GeoJsonSource(it))}
    style.addLayer(LineLayer("kw-tef-path-line",PATH_SOURCE).withProperties(lineColor(Color.rgb(255,209,107)),lineWidth(3f),lineOpacity(.9f)))
    style.addLayer(CircleLayer(TX_LAYER,TX_SOURCE).withProperties(circleColor(Color.rgb(44,153,255)),circleRadius(6f),circleStrokeColor(Color.WHITE),circleStrokeWidth(1f)))
    style.addLayer(CircleLayer("kw-tef-rx-marker",RX_SOURCE).withProperties(circleColor(Color.rgb(77,215,139)),circleRadius(7f),circleStrokeColor(Color.WHITE),circleStrokeWidth(1.5f)))
    style.addLayer(CircleLayer("kw-tef-chosen-marker",CHOSEN_SOURCE).withProperties(circleColor(Color.rgb(255,209,107)),circleRadius(10f),circleStrokeColor(Color.WHITE),circleStrokeWidth(2f)))
}
private fun updateOverlays(style:Style,candidates:List<UkwCandidate>,own:QthPoint?,selected:UkwStation?){
    val tx=candidates.map{c->Feature.fromGeometry(point(c.station.point)).apply{addStringProperty("txkey",key(c.station))}}
    val rx=listOfNotNull(own?.let{Feature.fromGeometry(point(it))})
    val chosen=listOfNotNull(selected?.let{Feature.fromGeometry(point(it.point))})
    val arc=if(own!=null&&selected!=null)WorldMapMath.greatCircle(own,selected.point).filter{it.size>=2}
        .map{Feature.fromGeometry(LineString.fromLngLats(it.map(::point)))}else emptyList()
    style.getSourceAs<GeoJsonSource>(TX_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(tx))
    style.getSourceAs<GeoJsonSource>(RX_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(rx))
    style.getSourceAs<GeoJsonSource>(CHOSEN_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(chosen))
    style.getSourceAs<GeoJsonSource>(PATH_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(arc))
}
private fun focus(map:MapLibreMap,own:QthPoint?,selected:UkwStation?){
    val target=selected?.point
    if(own!=null&&target!=null&&abs(own.longitude-target.longitude)<=180&&QthMath.path(own,target)?.distanceKm?.let{it>.1}==true){
        try{
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().include(latLng(own)).include(latLng(target)).build(),64))
            return
        }catch(_:Exception){/* view bounds may not be ready yet */}
    }
    val center=target?:own?:QthPoint(50.0,10.0)
    map.moveCamera(CameraUpdateFactory.newLatLngZoom(latLng(center),if(target!=null)13.0 else if(own!=null)9.0 else 4.0))
}

@Composable
internal fun TefOnlineMapDialog(candidates:List<UkwCandidate>,own:QthPoint?,selected:UkwStation?,
    onSelect:(UkwStation)->Unit,onClose:()->Unit){
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
            Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Text("TEF · Detailkarte",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    TextButton(onClick=onClose){Text("Schließen")}
                }
                DetailedMap(Modifier.weight(1f).fillMaxWidth(),candidates,own,selected,onSelect)
                Text("Grün: QTH · Blau: Senderkandidaten · Gelb: ausgewählter Mast und Großkreisweg",style=MaterialTheme.typography.bodySmall)
                if(selected!=null){
                    Text(selected.station+" · "+selected.site,fontWeight=FontWeight.Bold)
                    val path=own?.let{QthMath.path(it,selected.point)}
                    if(path!=null)Text(String.format(Locale.GERMANY,"%.1f km",path.distanceKm)+
                        (path.bearingDegrees?.let{String.format(Locale.GERMANY," · %.0f° (%s)",it,QthMath.compass(it))}?:""))
                }
                Text("OpenFreeMap · © OpenMapTiles · Daten von OpenStreetMap-Mitwirkenden",style=MaterialTheme.typography.labelSmall,
                    color=MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick=onClose,modifier=Modifier.fillMaxWidth()){Text("Zurück zum TEF und Offline-Karte")}
            }
        }
    }
}

@Composable
private fun DetailedMap(modifier:Modifier,candidates:List<UkwCandidate>,own:QthPoint?,selected:UkwStation?,
    onSelect:(UkwStation)->Unit){
    val context=LocalContext.current
    val owner=context.lifecycleOwner()
    var map by remember{mutableStateOf<MapLibreMap?>(null)}
    var style by remember{mutableStateOf<Style?>(null)}
    var failed by remember{mutableStateOf(false)}
    val latestCandidates by rememberUpdatedState(candidates)
    val latestSelect by rememberUpdatedState(onSelect)
    val view=remember{
        runCatching{
            MapLibre.getInstance(context.applicationContext)
            MapView(context,MapLibreMapOptions().textureMode(true).attributionEnabled(true)
                .logoEnabled(false).rotateGesturesEnabled(false).tiltGesturesEnabled(false)).apply{onCreate(null)}
        }.getOrNull()
    }
    if(view==null){
        Box(modifier){Text("Detailkarte auf diesem Gerät nicht verfügbar. Offline-Karte weiterhin nutzbar.")}
        return
    }
    DisposableEffect(view,owner){
        var started=false;var resumed=false;var disposed=false
        fun sync(){
            if(disposed)return
            val state=owner?.lifecycle?.currentState?:Lifecycle.State.RESUMED
            val start=state.isAtLeast(Lifecycle.State.STARTED)
            val resume=state.isAtLeast(Lifecycle.State.RESUMED)
            if(start&&!started){view.onStart();started=true}
            if(resume&&!resumed){view.onResume();resumed=true}
            if(!resume&&resumed){view.onPause();resumed=false}
            if(!start&&started){view.onStop();started=false}
        }
        val observer=LifecycleEventObserver{_,_->sync()}
        owner?.lifecycle?.addObserver(observer);sync()
        view.addOnDidFailLoadingMapListener{if(!disposed)failed=true}
        view.getMapAsync{ready->
            if(!disposed){
                map=ready
                ready.addOnMapClickListener{at->
                    val screen=ready.projection.toScreenLocation(at)
                    val hit=ready.queryRenderedFeatures(RectF(screen.x-24,screen.y-24,screen.x+24,screen.y+24),TX_LAYER)
                        .firstOrNull()?.getStringProperty("txkey")
                    val match=latestCandidates.firstOrNull{key(it.station)==hit}
                    if(match!=null){latestSelect(match.station);true}else false
                }
                ready.setStyle(OPENFREEMAP_STYLE){loaded->
                    if(!disposed){
                        try{addOverlays(loaded);style=loaded;failed=false}catch(_:Exception){failed=true}
                    }
                }
            }
        }
        onDispose{
            disposed=true
            owner?.lifecycle?.removeObserver(observer)
            if(resumed)view.onPause()
            if(started)view.onStop()
            view.onDestroy()
        }
    }
    LaunchedEffect(style,candidates,own,selected){
        style?.let{try{updateOverlays(it,candidates,own,selected)}catch(_:Exception){failed=true}}
    }
    LaunchedEffect(map,style,own,selected){
        if(map!=null&&style!=null){delay(150);try{map?.let{focus(it,own,selected)}}catch(_:Exception){failed=true}}
    }
    LaunchedEffect(style){
        if(style==null){delay(20_000);if(style==null)failed=true}
    }
    Box(modifier){
        AndroidView(factory={view},modifier=Modifier.fillMaxSize())
        if(failed)Surface(color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
            Text("Online-Karte derzeit nicht verfügbar. Bitte zur Offline-Karte zurückkehren.",modifier=Modifier.padding(12.dp),color=MaterialTheme.colorScheme.error)
        }else if(style==null)Surface(color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
            Text("Kartendaten werden geladen …",modifier=Modifier.padding(8.dp))
        }
    }
}
