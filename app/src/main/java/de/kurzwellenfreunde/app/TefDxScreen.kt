package de.kurzwellenfreunde.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun TefDxScreen(qth:String,offlineMode:Boolean,onLog:(TefLogSelection)->Unit){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("kurzwellenfreunde_settings",android.content.Context.MODE_PRIVATE)}
    val store=remember{UkwStationStore(context)}
    val book=remember{LogbookRepository.get(context)}
    val scope=rememberCoroutineScope()
    var utc by remember{mutableStateOf(LocalDateTime.now(ZoneOffset.UTC))}
    var live by remember{mutableStateOf<TefTelemetry?>(null)}
    var stations by remember{mutableStateOf<List<UkwStation>>(emptyList())}
    var history by remember{mutableStateOf<List<RadioLogEntry>>(emptyList())}
    var selected by remember{mutableStateOf<UkwStation?>(null)}
    var preview by remember{mutableStateOf<UkwCatalogPreview?>(null)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var showImport by remember{mutableStateOf(false)}
    var showManual by remember{mutableStateOf(false)}
    var showOnlineMap by remember{mutableStateOf(false)}
    var limit by remember{mutableIntStateOf(15)}
    val own=remember(qth){
        if(prefs.getString("location_type","")=="gps")RadioLogDraft.pair(prefs.getString("location_latitude","").orEmpty(),prefs.getString("location_longitude","").orEmpty())?:QthMath.point(qth)
        else QthMath.point(qth)
    }
    LaunchedEffect(Unit){
        while(true){utc=LocalDateTime.now(ZoneOffset.UTC);delay(5_000)}
    }
    LaunchedEffect(Unit){
        try{stations=store.load()}catch(e:CancellationException){throw e}catch(_:Exception){error="Lokaler Senderbestand konnte nicht gelesen werden."}
        try{history=book.entries()}catch(e:CancellationException){throw e}catch(_:Exception){error="Eigene Logbucheinträge konnten nicht gelesen werden."}
    }
    LaunchedEffect(live?.mhz,live?.pi){selected=null;limit=15}
    val all=remember(stations,history){(UkwStationCatalog.referenceStations+stations+history.mapNotNull(UkwStationCatalog::fromLog)).distinct()}
    val candidateRows=remember(all,live?.mhz,live?.pi,live?.ps,own){
        live?.let{UkwStationCatalog.candidates(all,it,own)}?:emptyList()
    }
    val hints=remember(history,live?.mhz,live?.pi){live?.let{UkwStationCatalog.programHints(history,it)}?:emptyList()}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){busy=true;error=""
            scope.launch{
                try{preview=store.preview(uri)}
                catch(e:CancellationException){throw e}
                catch(_:Exception){error="Sender-CSV nicht lesbar. UTF-8, Kopfzeile und maximal 8 MiB prüfen."}
                finally{busy=false}
            }
        }
    }
    fun merge(rows:List<UkwStation>){
        busy=true;error=""
        scope.launch{
            try{val result=store.merge(rows);stations=result.first;message="${result.second} neue Standorte · ${stations.size} lokal gespeichert."}
            catch(e:CancellationException){throw e}
            catch(_:Exception){error="Senderbestand konnte nicht gespeichert werden; vorhandene Daten bleiben erhalten."}
            finally{busy=false}
        }
    }
    preview?.let{result->
        AlertDialog(onDismissRequest={preview=null},title={Text("Senderdaten importieren")},
            text={Text("${result.stations.size} gültige Standorte · ${result.rejected} ungültige Zeilen. Nur eigene oder ausdrücklich zur Nutzung freigegebene Daten importieren. Vorhandene Standorte bleiben erhalten; identische Datensätze werden übersprungen.")},
            confirmButton={TextButton(enabled=result.stations.isNotEmpty()&&!busy,onClick={preview=null;merge(result.stations)}){Text("Lokal importieren")}},
            dismissButton={TextButton(onClick={preview=null}){Text("Abbrechen")}})
    }
    if(showOnlineMap&&!offlineMode)TefOnlineMapDialog(candidateRows,own,selected,onSelect={selected=it},onClose={showOnlineMap=false})
    if(showManual)UkwManualStationDialog(live,onClose={showManual=false},onSave={showManual=false;merge(listOf(it))})
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.primaryContainer,RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){
                Icon(Icons.Filled.SmartToy,contentDescription="Robo-Rocky",modifier=Modifier.size(34.dp),tint=MaterialTheme.colorScheme.tertiary)
            }
            Column(Modifier.weight(1f)){
                Text("TEF DX-Logger",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                Text("Robo-Rocky · UKW-DX",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            }
        }
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text("QTH: "+qth.ifBlank{"Nicht eingestellt"},style=MaterialTheme.typography.titleMedium)
                Text(utc.format(DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm"))+" UTC",
                    color=MaterialTheme.colorScheme.tertiary)
            }
        }
        TefLiveCard(hero=true,actionLabel="＋ Ins Logbuch übernehmen",onObservation={live=it},onUse={telemetry->
            val chosen=selected?.takeIf{live?.mhz==telemetry.mhz&&live?.pi==telemetry.pi&&abs(it.frequencyKHz-telemetry.mhz*1000)<=10}
            onLog(TefLogSelection(telemetry,chosen))
        })
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Senderkandidaten",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                Text("${candidateRows.size} passende Standorte · ${all.size} im lokalen Bestand",color=MaterialTheme.colorScheme.tertiary)
                Text("Eigene Daten plus einzelner öffentlicher Testbeleg; noch keine flächendeckende Senderdatenbank.",style=MaterialTheme.typography.labelSmall)
                OutlinedButton(enabled=!offlineMode&&(own!=null||candidateRows.isNotEmpty()),onClick={showOnlineMap=true},modifier=Modifier.fillMaxWidth()){Text("Online-Detailkarte öffnen")}
                Text(if(offlineMode)"Offline-Modus: Detailkarte deaktiviert."else"Kartendaten von OpenFreeMap werden erst beim Öffnen für den angezeigten Bereich geladen; IP und Kartenausschnitt sind für den Anbieter erkennbar. Empfangs-/Logdaten bleiben lokal.",style=MaterialTheme.typography.bodySmall)
                if(hints.isNotEmpty())Text("PI-Namen aus deinem Logbuch: "+hints.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                if(live==null)Text("Warte auf eine Live-Frequenz.")
                else if(candidateRows.isEmpty())Text("Noch kein passender Mast im lokalen Bestand. Sendername ggf. anhand RDS/Ansage bestätigen; Entfernung bleibt unbekannt.")
                else{
                    Text("PI-Treffer zuerst, dann PS und grober Leistungs-/Distanzvergleich. Abweichender PI bleibt als Alternative sichtbar. Kein Empfangsnachweis.",style=MaterialTheme.typography.bodySmall)
                    TefCandidateMap(candidateRows,own,selected,onSelect={selected=it})
                    selected?.let{s->
                        Text("Gewählt: ${s.station} · ${s.site}",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.tertiary)
                        Text("Ins Logbuch übernehmen übernimmt diesen Mast. Prüfe bitte den tatsächlichen Empfang.",style=MaterialTheme.typography.bodySmall)
                        Button(enabled=live!=null,onClick={live?.let{telemetry->if(candidateRows.any{it.station==s})onLog(TefLogSelection(telemetry,s))}},modifier=Modifier.fillMaxWidth()){Text("＋ Gewählten Mast ins Logbuch")}
                        TextButton(onClick={selected=null}){Text("Mastauswahl aufheben")}
                    }
                    candidateRows.take(limit).forEach{c->
                        val s=c.station
                        OutlinedButton(onClick={selected=s},modifier=Modifier.fillMaxWidth()){
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                                Text(s.station,fontWeight=FontWeight.Bold)
                                Text("${s.site} · ${s.country} · "+String.format(Locale.GERMANY,"%.3f MHz",s.frequencyKHz/1000.0),style=MaterialTheme.typography.bodySmall)
                                Text(when{c.piMatch->"PI passt: "+s.piCodes.joinToString("/")
                                    c.piConflict->"Anderer PI: "+s.piCodes.joinToString("/")
                                    s.piCodes.isEmpty()->"PI unbekannt"
                                    else->"PI: "+s.piCodes.joinToString("/")},style=MaterialTheme.typography.bodySmall)
                                Text(listOfNotNull(c.path?.let{path->String.format(Locale.GERMANY,"%.1f km",path.distanceKm)+
                                    (path.bearingDegrees?.let{String.format(Locale.GERMANY," · %.0f° (%s)",it,QthMath.compass(it))}?:"")},
                                    s.erpKw?.let{String.format(Locale.GERMANY,"%.3f kW",it)}).joinToString(" · ").ifBlank{"Entfernung / ERP unbekannt"},style=MaterialTheme.typography.bodySmall)
                                Text("Quelle: "+s.source,style=MaterialTheme.typography.labelSmall)
                            }
                            if(selected==s)Text("✓")
                        }
                    }
                    if(candidateRows.size>limit)TextButton(onClick={limit+=15},modifier=Modifier.fillMaxWidth()){Text("Weitere Standorte anzeigen")}
                }
                TextButton(onClick={showImport=!showImport}){Text(if(showImport)"Lokalen Bestand ausblenden"else"Lokalen Senderbestand verwalten")}
                if(showImport){
                    Text("Eigene oder freigegebene Senderdaten. Keine FMLIST-Daten oder privaten Karten-APIs eingebaut. Import bleibt lokal.",style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(enabled=!busy,onClick={picker.launch(arrayOf("text/csv","text/plain","application/octet-stream","application/vnd.ms-excel"))},modifier=Modifier.fillMaxWidth()){Text("Sender-CSV importieren")}
                    Text(UkwStationCatalog.header.joinToString(";"),style=MaterialTheme.typography.labelSmall)
                    Text("UTF-8 · MHz · Dezimalgrad · ERP in kW (optional) · PI-Codes mit / getrennt · eigene Quellenangabe.",style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(enabled=!busy,onClick={showManual=true},modifier=Modifier.fillMaxWidth()){Text("Sendemast manuell hinzufügen")}
                }
                if(busy)CircularProgressIndicator()
                if(message.isNotBlank())Text(message,color=MaterialTheme.colorScheme.primary)
                if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
            }
        }
        Text("Beim Verlassen des Reiters endet der Live-Empfang.",style=MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun UkwManualStationDialog(live:TefTelemetry?,onClose:()->Unit,onSave:(UkwStation)->Unit){
    var freq by remember{mutableStateOf(live?.mhz?.toString().orEmpty())}
    var name by remember{mutableStateOf(live?.ps.orEmpty())}
    var site by remember{mutableStateOf("")}
    var country by remember{mutableStateOf("")}
    var pi by remember{mutableStateOf(live?.pi.orEmpty())}
    var ps by remember{mutableStateOf(live?.ps.orEmpty())}
    var lat by remember{mutableStateOf("")};var lon by remember{mutableStateOf("")}
    var erp by remember{mutableStateOf("")};var source by remember{mutableStateOf("Eigene Angabe")}
    var error by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest=onClose,title={Text("Sendemast hinzufügen")},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("Tatsächliche Mastkoordinaten eingeben, keine Schätzung aus dem PI.",style=MaterialTheme.typography.bodySmall)
            listOf(
                Triple("Frequenz MHz",freq,{s:String->freq=s}),Triple("Sendername",name,{s:String->name=s}),
                Triple("Sendemast / Ort",site,{s:String->site=s}),Triple("Land",country,{s:String->country=s}),
                Triple("RDS PI (optional)",pi,{s:String->pi=s}),Triple("RDS PS (optional)",ps,{s:String->ps=s}),
                Triple("Breitengrad",lat,{s:String->lat=s}),Triple("Längengrad",lon,{s:String->lon=s}),
                Triple("ERP kW (optional)",erp,{s:String->erp=s}),Triple("Quelle / Nachweis",source,{s:String->source=s})
            ).forEach{(label,value,update)->OutlinedTextField(value,{update(it.take(200))},label={Text(label)},singleLine=true,modifier=Modifier.fillMaxWidth())}
            if(error)Text("Frequenz, Sender, Mast, Land, Koordinaten und Quelle prüfen.",color=MaterialTheme.colorScheme.error)
        }},
        confirmButton={TextButton(onClick={
            val station=UkwStationCatalog.station(listOf(freq,name,site,country,pi,ps,lat,lon,erp,source))
            if(station==null)error=true else onSave(station)
        }){Text("Lokal speichern")}},dismissButton={TextButton(onClick=onClose){Text("Abbrechen")}})
}
