package de.kurzwellenfreunde.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

private val RadioDraftSaver = listSaver<RadioLogDraft,String>(
    save = { listOf(it.id.toString(),it.type,it.date,it.time,it.frequency,it.station,it.contactName,it.mode,
        it.ownCall,it.ownQth,it.otherQth,it.country,it.site,it.language,it.report,it.receivedReport,it.notes,it.pi,it.ps,it.signal,it.rxLat,it.rxLon,it.txLat,it.txLon) },
    restore = { RadioLogDraft(it[0].toLong(),it[1],it[2],it[3],it[4],it[5],it[6],it[7],it[8],it[9],it[10],
        it[11],it[12],it[13],it[14],it[15],it[16],it.getOrElse(17){""},it.getOrElse(18){""},it.getOrElse(19){""},it.getOrElse(20){""},it.getOrElse(21){""},it.getOrElse(22){""},it.getOrElse(23){""}) }
)

@Composable
internal fun RadioLogbookScreen(prefill: SenderScheduleEntry?, tefPrefill:TefLogSelection?=null, galaxyPrefill:GalaxyRadioState?=null, onPrefillConsumed: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { LogbookRepository.get(context) }
    val prefs = remember { context.getSharedPreferences("kurzwellenfreunde_settings",android.content.Context.MODE_PRIVATE) }
    fun newDraft(type: String = "SWL", schedule: SenderScheduleEntry? = null) =
        RadioLogDraft.create(prefs.getString("own_callsign","").orEmpty(),
            prefs.getString("location_value","").orEmpty().takeIf { prefs.getString("location_type","") in listOf("gps","locator") }.orEmpty(),
            type,schedule).let{draft->
            if(type=="UKW-DX"&&prefs.getString("location_type","")=="gps"){
                val lat=prefs.getString("location_latitude","").orEmpty();val lon=prefs.getString("location_longitude","").orEmpty()
                if(RadioLogDraft.pair(lat,lon)!=null)draft.copy(rxLat=lat,rxLon=lon)else draft
            }else draft
        }
    var draft by rememberSaveable(stateSaver=RadioDraftSaver) { mutableStateOf(newDraft()) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf("Alle") }
    var receivedPrefill by rememberSaveable { mutableStateOf(false) }
    var receivedTefPrefill by rememberSaveable { mutableStateOf(false) }
    var receivedGalaxyPrefill by rememberSaveable { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<RadioLogEntry>>(emptyList()) }
    var revision by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<RadioLogEntry?>(null) }
    var qslId by rememberSaveable { mutableStateOf<Long?>(null) }
    var importPreview by remember { mutableStateOf<LogbookImportPreview?>(null) }
    val scope=rememberCoroutineScope()

    LaunchedEffect(prefill,tefPrefill,galaxyPrefill) {
        if(galaxyPrefill!=null){
            draft=newDraft(galaxyPrefill.logType()).withGalaxyObservation(galaxyPrefill)
            typeFilter=draft.type;editing=true;receivedPrefill=false;receivedTefPrefill=false;receivedGalaxyPrefill=true;error=""
            onPrefillConsumed()
        }else if(tefPrefill!=null){
            draft=newDraft("UKW-DX").withTefTelemetry(tefPrefill.telemetry).let{draft->
                tefPrefill.station?.let{s->draft.copy(station=s.station,site=s.site,country=s.country,
                    otherQth=Maidenhead.fromCoordinates(s.point.latitude,s.point.longitude),
                    txLat=s.point.latitude.toString(),txLon=s.point.longitude.toString(),notes="Mastquelle: "+s.source)}?:draft
            }
            typeFilter="UKW-DX";editing=true;receivedPrefill=false;receivedTefPrefill=true;receivedGalaxyPrefill=false;error=""
            onPrefillConsumed()
        }else if(prefill != null) {
            draft = newDraft("SWL",prefill);editing=true;receivedPrefill=true;receivedTefPrefill=false;receivedGalaxyPrefill=false;error=""
            onPrefillConsumed()
        }
    }
    LaunchedEffect(revision) {
        loading=true
        try { entries=repo.entries() }
        catch(cancelled:CancellationException){throw cancelled}
        catch(_:Exception){error="Logbuch konnte nicht gelesen werden."}
        finally{loading=false}
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){uri->
        if(uri!=null) {
            busy=true;error=""
            scope.launch {
                try { message="${repo.exportCsv(uri)} Einträge als CSV exportiert." }
                catch(cancelled:CancellationException){throw cancelled}
                catch(_:Exception){error="CSV konnte nicht vollständig geschrieben werden."}
                finally{busy=false}
            }
        }
    }

    val importPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            busy=true;error=""
            scope.launch{
                try{importPreview=repo.previewCsv(uri)}
                catch(cancelled:CancellationException){throw cancelled}
                catch(e:Exception){error=e.message?.take(160)?.takeIf{it.contains("CSV")} ?: "Logbuch-CSV konnte nicht gelesen werden."}
                finally{busy=false}
            }
        }
    }
    importPreview?.let{result->
        AlertDialog(onDismissRequest={importPreview=null},title={Text("Logbuch-CSV einlesen")},
            text={Text("${result.entries.size} gültige Zeilen, ${result.rejected} ungültige Zeilen. Duplikate werden übersprungen; vorhandene Einträge bleiben unverändert.")},
            confirmButton={TextButton(enabled=result.entries.isNotEmpty()&&!busy,onClick={
                importPreview=null;busy=true;error=""
                scope.launch{
                    try{val imported=repo.importEntries(result.entries);message="${imported.added} importiert · ${imported.duplicates} Duplikate unverändert.";revision++}
                    catch(cancelled:CancellationException){throw cancelled}
                    catch(_:Exception){error="Einlesen fehlgeschlagen; vorhandene Daten bleiben erhalten."}
                    finally{busy=false}
                }
            }){Text("Einlesen")}},dismissButton={TextButton(onClick={importPreview=null}){Text("Abbrechen")}})
    }
    val qslEntry=entries.firstOrNull{it.id==qslId}
    if(qslEntry!=null){QslCardScreen(qslEntry){qslId=null};return}
    if(editing) {
        BackHandler(enabled=!busy){editing=false;error=""}
        RadioLogEditor(draft=draft,onChange={draft=it},busy=busy,
            prefilled=receivedPrefill,tefPrefilled=receivedTefPrefill,galaxyPrefilled=receivedGalaxyPrefill,error=error,onCancel={editing=false;receivedTefPrefill=false;receivedGalaxyPrefill=false;error=""},onSave={
                val invalid=draft.validate()
                val entry=draft.toEntry()
                if(invalid!=null||entry==null) error=invalid ?: "Eingaben überprüfen."
                else {
                    busy=true;error=""
                    scope.launch {
                        try {
                            repo.save(entry);editing=false;receivedPrefill=false;receivedTefPrefill=false;receivedGalaxyPrefill=false;message="Eintrag gespeichert.";revision++
                        } catch(cancelled:CancellationException){throw cancelled}
                        catch(_:Exception){error="Eintrag konnte nicht gespeichert werden."}
                        finally{busy=false}
                    }
                }
            })
        return
    }

    deleteTarget?.let { target ->
        AlertDialog(onDismissRequest={deleteTarget=null},title={Text("Eintrag löschen?")},
            text={Text("${target.station} · ${target.utcLabel}\nNur dieser lokale Logbucheintrag wird entfernt.")},
            confirmButton={TextButton(enabled=!busy,onClick={
                deleteTarget=null;busy=true;error=""
                scope.launch {
                    try { if(repo.delete(target.id)){message="Eintrag entfernt.";revision++}else error="Eintrag nicht mehr gefunden." }
                    catch(cancelled:CancellationException){throw cancelled}
                    catch(_:Exception){error="Eintrag konnte nicht entfernt werden."}
                    finally{busy=false}
                }
            }){Text("Löschen")}},
            dismissButton={TextButton(onClick={deleteTarget=null}){Text("Abbrechen")}})
    }

    val shown=remember(entries,query,typeFilter) {
        entries.filter { e -> (typeFilter=="Alle"||e.type==typeFilter) &&
            (query.isBlank() || listOf(e.station,e.contactName,e.ownCall,e.ownQth,e.otherQth,e.country,e.site,e.language,e.mode,e.notes,e.pi,e.ps,(e.frequencyKHz/1000).toString(),(e.frequencyKHz/1000).toString().replace('.',','),e.frequencyKHz.toString(),e.frequencyKHz.toString().replace('.',','))
                .any{it.contains(query.trim(),ignoreCase=true)}) }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item("log_header"){
            Text("Logbuch",fontSize=26.sp,fontWeight=FontWeight.Bold)
            Text("Dein persönliches Funk-Tagebuch · nur lokal gespeichert.")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf("UKW-DX" to "＋ UKW-DX", "SWL" to "＋ Gehört", "CB" to "＋ CB-QSO", "AFU" to "＋ AFU-QSO").forEach{(kind,label)->
                    Button(enabled=!busy,onClick={draft=newDraft(kind);typeFilter=kind;editing=true;receivedPrefill=false;receivedTefPrefill=false;receivedGalaxyPrefill=false;error=""}){Text(label)}
                }
            }
            OutlinedTextField(query,{query=it.take(120)},label={Text("Logbuch durchsuchen")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf("Alle","UKW-DX","SWL","CB","AFU").forEach{ t->FilterChip(selected=typeFilter==t,onClick={typeFilter=t},label={Text(t)})}
            }
            Text("${shown.size} von ${entries.size} Einträgen",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
            DxStatisticsCard(entries)
            OutlinedButton(enabled=entries.isNotEmpty()&&!busy&&!loading,onClick={
                export.launch("Kurzwellenfreunde-Logbuch-${LocalDate.now(ZoneOffset.UTC)}.csv")
            },modifier=Modifier.fillMaxWidth()){Text("Alle Einträge als CSV exportieren")}
            OutlinedButton(enabled=!busy&&!loading,onClick={importPicker.launch(arrayOf("text/csv","text/plain","application/csv","application/octet-stream"))},modifier=Modifier.fillMaxWidth()){Text("Logbuch-CSV einlesen") }
            if(loading||busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(message.isNotBlank()) Text(message,color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            if(!loading&&shown.isEmpty()) Text(if(entries.isEmpty())"Noch keine Einträge. Trage deinen ersten Empfang selbst ein." else "Keine passenden Einträge.")
        }
        items(shown,key={it.id}){entry->
            Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
                Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        Text(entry.station,modifier=Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Bold)
                        Text(entry.type,color=MaterialTheme.colorScheme.primary)
                    }
                    Text(if(entry.type=="UKW-DX")String.format(Locale.GERMANY,"%.2f MHz · %s",entry.frequencyKHz/1000,entry.mode)else String.format(Locale.GERMANY,"%.1f kHz · %s",entry.frequencyKHz,entry.mode),color=MaterialTheme.colorScheme.primary)
                    if(entry.type=="UKW-DX"){
                        UkwLogoBadge(entry)
                        val rds=listOf(entry.pi.takeIf{it.isNotBlank()}?.let{"PI $it"},entry.ps.takeIf{it.isNotBlank()},entry.signal.takeIf{it.isNotBlank()}?.let{"$it dBµV"}).filterNotNull()
                        if(rds.isNotEmpty())Text(rds.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                        QthMath.logPath(entry)?.let{path->Text(String.format(Locale.GERMANY,"Luftlinie ≈ %.1f km",path.distanceKm),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)}
                    }
                    Text(entry.utcLabel,style=MaterialTheme.typography.bodySmall)
                    val details=listOf(entry.country,entry.site,entry.otherQth,entry.report).filter{it.isNotBlank()}
                    if(details.isNotEmpty()) Text(details.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                    if(entry.notes.isNotBlank())Text(entry.notes.take(160)+if(entry.notes.length>160)" …" else "",style=MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        TextButton(enabled=!busy,onClick={qslId=entry.id}){Text("QSL-Karte")}
                        TextButton(enabled=!busy,onClick={draft=RadioLogDraft.from(entry);editing=true;receivedPrefill=false;receivedTefPrefill=false;receivedGalaxyPrefill=false;error=""}){Text("Bearbeiten")}
                        TextButton(enabled=!busy,onClick={deleteTarget=entry}){Text("Löschen")}
                    }
                }
            }
        }
        item("qsl_hint"){Text("QSL-Karte am gewünschten Logbucheintrag öffnen · lokal speichern oder selbst teilen.",style=MaterialTheme.typography.bodySmall)}
    }
}

@Composable
private fun RadioLogEditor(draft:RadioLogDraft,onChange:(RadioLogDraft)->Unit,busy:Boolean,
    prefilled:Boolean,tefPrefilled:Boolean,galaxyPrefilled:Boolean,error:String,onCancel:()->Unit,onSave:()->Unit) {
    val context=LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(if(draft.id==0L)"Neuer Logbucheintrag" else "Eintrag bearbeiten",fontSize=22.sp,fontWeight=FontWeight.Bold)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(prefilled) Text("Aus Sendeplandaten vorausgefüllt. Bitte eigenen Empfang, Zeit und Angaben prüfen – der Sendeplan bestätigt keinen Empfang.",color=MaterialTheme.colorScheme.primary)
            if(tefPrefilled) Text("Live-Schnappschuss aus TEF6686 DX-Logger übernommen. Bitte Sendemast und Sendername prüfen, dann speichern.",color=MaterialTheme.colorScheme.primary)
            if(galaxyPrefilled) Text("Live-Schnappschuss aus Galaxy OS. Sendername kann aus dem Gerätespeicher stammen; bitte Empfang und Sender bestätigen. PI und Mast sind nicht durch die Web-API bekannt.",color=MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf("UKW-DX","SWL","CB","AFU").forEach{type->FilterChip(selected=draft.type==type,onClick={
                    if(type!=draft.type){
                        val changed=(type=="UKW-DX")!=(draft.type=="UKW-DX")
                        onChange(draft.copy(type=type,frequency=if(changed)"" else draft.frequency,mode=if(type=="UKW-DX")"FM" else draft.mode))
                    }
                },label={Text(type)})}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(draft.date,{onChange(draft.copy(date=it.take(10)))},label={Text("Datum UTC")},placeholder={Text("JJJJ-MM-TT")},singleLine=true,modifier=Modifier.weight(1f))
                OutlinedTextField(draft.time,{onChange(draft.copy(time=it.take(5)))},label={Text("Zeit UTC")},placeholder={Text("HH:mm")},singleLine=true,modifier=Modifier.weight(1f))
            }
            TextButton(onClick={
                val now=java.time.LocalDateTime.now(ZoneOffset.UTC)
                onChange(draft.copy(date=now.toLocalDate().toString(),time=now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))))
            }){Text("Aktuelle UTC-Zeit übernehmen")}
            OutlinedTextField(draft.frequency,{onChange(draft.copy(frequency=it.take(24)))},label={Text(if(draft.type=="UKW-DX")"Frequenz (MHz)" else "Frequenz (kHz)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
            Field(if(draft.type=="UKW-DX")"Sendername" else if(draft.type=="SWL")"Sender / gehörtes Rufzeichen" else "Gegenstation / Rufzeichen",draft.station,120){onChange(draft.copy(station=it))}
            if(draft.type=="UKW-DX"){
                if(draft.id==0L)TefLiveCard(startAutomatically=!tefPrefilled&&!galaxyPrefilled){telemetry->
                    onChange(draft.withTefTelemetry(telemetry))
                }
                Field("RDS PI (optional, 4 Hex-Zeichen)",draft.pi,4){onChange(draft.copy(pi=it.uppercase(Locale.ROOT)))}
                Field("RDS PS (optional)",draft.ps,8){onChange(draft.copy(ps=it))}
                Field("Signalpegel dBµV (optional)",draft.signal,12){onChange(draft.copy(signal=it))}
            }
            if(draft.type !in listOf("SWL","UKW-DX"))Field("Name (optional)",draft.contactName,120){onChange(draft.copy(contactName=it))}
            Field("Betriebsart",draft.mode,24){onChange(draft.copy(mode=it))}
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("AM","FM","USB","LSB","CW","SSB","DIGI").forEach{m->FilterChip(selected=draft.mode==m,onClick={onChange(draft.copy(mode=m))},label={Text(m)})}
            }
            Field("Eigenes Rufzeichen (optional)",draft.ownCall,32){onChange(draft.copy(ownCall=it))}
            Field("Eigener QTH (optional)",draft.ownQth,80){onChange(draft.copy(ownQth=it,rxLat="",rxLon=""))}
            Field("Sender-/Gegen-QTH (optional)",draft.otherQth,80){onChange(draft.copy(otherQth=it,txLat="",txLon=""))}
            if(draft.type=="UKW-DX"){
                Text("Koordinaten optional · tatsächlichen Sendemast wählen",fontWeight=FontWeight.Bold)
                val fm=RadioLogDraft.fmMHz(draft.frequency)
                OutlinedButton(enabled=fm!=null,onClick={
                    val url=android.net.Uri.parse("https://maps.fmdx.org/").buildUpon()
                        .appendQueryParameter("freq",fm.toString()).build()
                    runCatching{context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,url))}
                },modifier=Modifier.fillMaxWidth()){Text("Sendemast in FM-DX Maps suchen")}
                Text("Öffnet die externe Senderkarte mit der Frequenz, ohne deinen QTH zu übertragen. Standort anschließend selbst übernehmen.",style=MaterialTheme.typography.bodySmall)
                Field("Empfang Breitengrad",draft.rxLat,24){onChange(draft.copy(rxLat=it))}
                Field("Empfang Längengrad",draft.rxLon,24){onChange(draft.copy(rxLon=it))}
                Field("Sender Breitengrad",draft.txLat,24){onChange(draft.copy(txLat=it))}
                Field("Sender Längengrad",draft.txLon,24){onChange(draft.copy(txLon=it))}
                val rx=RadioLogDraft.pair(draft.rxLat,draft.rxLon)?:QthMath.point(draft.ownQth)
                val tx=RadioLogDraft.pair(draft.txLat,draft.txLon)?:QthMath.point(draft.otherQth)
                val path=if(rx!=null&&tx!=null&&RadioLogDraft.validPair(draft.rxLat,draft.rxLon)&&RadioLogDraft.validPair(draft.txLat,draft.txLon))QthMath.path(rx,tx)else null
                Text(path?.let{String.format(Locale.GERMANY,"Luftlinie ≈ %.1f km",it.distanceKm)}?:"Luftlinie: Senderstandort noch unbekannt.",color=MaterialTheme.colorScheme.primary)
                Text("Bei Locator-Angabe wird dessen Rastermitte verwendet. PI oder Sendername alleine identifizieren keinen Sendemast.",style=MaterialTheme.typography.bodySmall)
            }
            Field("Land (optional)",draft.country,80){onChange(draft.copy(country=it))}
            if(draft.type=="UKW-DX")UkwLogoEditor(draft)
            if(draft.type in listOf("SWL","UKW-DX")){
                Field("Senderstandort (optional)",draft.site,120){onChange(draft.copy(site=it))}
                Field("Sprache (optional)",draft.language,40){onChange(draft.copy(language=it))}
                Field("SINPO / Empfangsrapport (optional)",draft.report,40){onChange(draft.copy(report=it))}
            } else {
                Field("Rapport gegeben (optional)",draft.report,40){onChange(draft.copy(report=it))}
                Field("Rapport erhalten (optional)",draft.receivedReport,40){onChange(draft.copy(receivedReport=it))}
            }
            OutlinedTextField(draft.notes,{onChange(draft.copy(notes=it.take(2000)))},label={Text("Notizen (optional)")},minLines=3,maxLines=6,modifier=Modifier.fillMaxWidth())
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedButton(enabled=!busy,onClick=onCancel,modifier=Modifier.weight(1f)){Text("Abbrechen")}
            Button(enabled=!busy,onClick=onSave,modifier=Modifier.weight(1f)){Text("Speichern")}
        }
    }
}

@Composable
private fun Field(label:String,value:String,max:Int,onValue:(String)->Unit) {
    OutlinedTextField(value,{onValue(it.take(max))},label={Text(label)},singleLine=true,modifier=Modifier.fillMaxWidth())
}
