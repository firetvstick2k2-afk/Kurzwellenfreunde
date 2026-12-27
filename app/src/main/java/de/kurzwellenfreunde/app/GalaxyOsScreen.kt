package de.kurzwellenfreunde.app

import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

@Composable
internal fun GalaxyOsScreen(onLog:(GalaxyRadioState)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var ipInput by rememberSaveable{mutableStateOf("")}
    var target by remember{mutableStateOf<String?>(null)}
    var user by remember{mutableStateOf("")}
    var password by remember{mutableStateOf("")}
    var showLogin by remember{mutableStateOf(false)}
    var discovering by remember{mutableStateOf(false)}
    var discovery by remember{mutableStateOf<Job?>(null)}
    var status by remember{mutableStateOf("")}
    val client=remember(target){target?.let{GalaxyLocalClient(context.applicationContext,it,user,password)}}
    val armed=remember(client){AtomicBoolean(false)}
    var remote by remember(client){mutableStateOf(false)}
    var live by remember(client){mutableStateOf<GalaxyRadioState?>(null)}
    var receivedAt by remember(client){mutableLongStateOf(0L)}
    var busy by remember(client){mutableStateOf(false)}
    var operation by remember(client){mutableStateOf<Job?>(null)}
    var inputMode by remember(client){mutableStateOf(GalaxyMode.FM)}
    var frequency by remember(client){mutableStateOf("")}
    var volume by remember(client){mutableFloatStateOf(0f)}
    var volumeEdited by remember(client){mutableStateOf(false)}
    var savedMemories by remember(client){mutableStateOf<List<GalaxyMemory>?>(null)}
    var deviceInfo by remember(client){mutableStateOf<GalaxyDeviceInfo?>(null)}
    var fmSweep by remember(client){mutableStateOf<GalaxySweepResult?>(null)}
    var hfSweep by remember(client){mutableStateOf<GalaxySweepResult?>(null)}
    var scanning by remember(client){mutableStateOf<GalaxyMode?>(null)}
    var scanProgress by remember(client){mutableIntStateOf(0)}
    fun disconnect(){
        armed.set(false);remote=false;operation?.cancel();discovery?.cancel()
        discovering=false;target=null;live=null;status=""
    }
    fun connect(ip:String){
        val valid=TefTelemetryParser.localIp(ip)
        if(valid==null){status="Bitte die private IPv4-Adresse des ATS Mini eingeben.";return}
        ipInput=valid;target=valid;status="Verbinde mit Galaxy OS …"
    }
    fun find(){
        if(discovering||target!=null)return
        discovering=true;status="Suche nach galaxy-os.local im eigenen WLAN …"
        discovery=scope.launch{
            try{
                val found=discoverGalaxy(context)
                if(found==null)status="Galaxy OS nicht gefunden. Prüfe WLAN oder gib die Radio-IP ein."
                else connect(found)
            }catch(cancelled:CancellationException){throw cancelled}
            catch(_:Exception){status="Lokale Erkennung nicht verfügbar. Bitte Radio-IP eingeben."}
            finally{discovering=false}
        }
    }
    DisposableEffect(client){onDispose{armed.set(false)}}
    val owner=remember(context){generateSequence(context){c->(c as? ContextWrapper)?.baseContext?.takeIf{it!==c}}.filterIsInstance<LifecycleOwner>().firstOrNull()}
    DisposableEffect(owner,client){
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_PAUSE){armed.set(false);remote=false;operation?.cancel();busy=false;scanning=null}
            if(event==Lifecycle.Event.ON_STOP)disconnect()
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose{owner?.lifecycle?.removeObserver(observer)}
    }
    LaunchedEffect(client){
        if(client==null)return@LaunchedEffect
        while(isActive){
            try{
                val value=client.readState()
                if(live==null){inputMode=value.mode;frequency=GalaxyControlMath.label(value.hz,value.mode);status="Galaxy OS verbunden"}
                live=value;receivedAt=SystemClock.elapsedRealtime()
                if(!volumeEdited)volume=value.volume.toFloat()
            }catch(cancelled:CancellationException){throw cancelled}
            catch(e:Exception){
                live=null;receivedAt=0L;armed.set(false);remote=false;busy=false
                status=if(e is GalaxyLocalError)e.message.orEmpty() else "Keine gültigen Galaxy-OS-Live-Daten. WLAN und Geräte-Webserver prüfen."
                if(status.contains("Web-Anmeldung")){showLogin=true;target=null;break}
            }
            delay(2_000)
        }
    }
    fun doCommand(command:GalaxyCommand){
        val c=client?:return
        if(!remote||!armed.get()||busy||live==null||SystemClock.elapsedRealtime()-receivedAt !in 0L..6_000L)return
        busy=true;status="Befehl wird an ATS Mini gesendet …"
        operation=scope.launch{
            try{
                val actual=c.control(command){armed.get()}
                if(armed.get()){
                    live=actual;receivedAt=SystemClock.elapsedRealtime();inputMode=actual.mode
                    frequency=GalaxyControlMath.label(actual.hz,actual.mode);volume=actual.volume.toFloat();volumeEdited=false
                    status="Vom ATS Mini bestätigt: "+GalaxyControlMath.label(actual.hz,actual.mode)+" "+actual.mode.unit+" · "+actual.mode.name+" · Vol "+actual.volume
                }
            }catch(cancelled:CancellationException){throw cancelled}
            catch(e:Exception){if(armed.get())status=if(e is GalaxyLocalError)e.message.orEmpty() else "Keine Bestätigung vom ATS Mini. Nicht erneut gesendet."}
            finally{busy=false}
        }
    }
    fun loadMemories(){
        val c=client?:return
        if(busy||live==null||SystemClock.elapsedRealtime()-receivedAt !in 0L..6_000L)return
        busy=true
        operation=scope.launch{
            try{savedMemories=c.memories();status="${savedMemories?.size?:0} benannte Speicher vom ATS Mini gelesen"}
            catch(cancelled:CancellationException){throw cancelled}
            catch(e:Exception){status=if(e is GalaxyLocalError)e.message.orEmpty() else "Speicher konnten nicht gelesen werden."}
            finally{busy=false}
        }
    }
    fun loadInfo(){
        val c=client?:return
        if(busy||live==null||SystemClock.elapsedRealtime()-receivedAt !in 0L..6_000L)return
        busy=true
        operation=scope.launch{
            try{deviceInfo=c.deviceInfo();status="Geräteinfos gelesen"}
            catch(cancelled:CancellationException){throw cancelled}
            catch(e:Exception){status=if(e is GalaxyLocalError)e.message.orEmpty() else "Geräteinfos konnten nicht gelesen werden."}
            finally{busy=false}
        }
    }
    fun startSweep(spec:GalaxySweepSpec){
        val c=client?:return
        if(!remote||!armed.get()||busy||live==null||SystemClock.elapsedRealtime()-receivedAt !in 0L..6_000L)return
        busy=true;scanning=spec.mode;scanProgress=0
        if(spec.fm)fmSweep=null else hfSweep=null
        status="Spektrumscan am ATS Mini angefordert …"
        operation=scope.launch{
            try{
                val (result,actual)=c.sweep(spec,{armed.get()}){seconds->scanProgress=seconds}
                if(armed.get()){
                    if(spec.fm)fmSweep=result else hfSweep=result
                    live=actual;receivedAt=SystemClock.elapsedRealtime()
                    status="Scan abgeschlossen · ${result.samples.size} Messpunkte · ursprünglicher Empfang wieder angezeigt"
                }
            }catch(cancelled:CancellationException){throw cancelled}
            catch(e:Exception){if(armed.get())status=if(e is GalaxyLocalError)e.message.orEmpty() else "Scan-Ergebnis nicht bestätigt."}
            finally{busy=false;scanning=null}
        }
    }
    fun stopViewing(){
        // This only cancels observation. The 1.1 Web API has no remote cancel endpoint.
        armed.set(false);remote=false;operation?.cancel();busy=false;scanning=null
        status="Anzeige beendet. Falls der ATS Mini noch scannt, bitte direkt am Radio abbrechen."
    }
    fun openOriginal(){
        val ip=target?.takeIf{TefTelemetryParser.localIp(it)==it}?:return
        runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("http://$ip/")))}
            .onFailure{status="Lokaler Webcontroller konnte nicht geöffnet werden."}
    }
    val actual=live
    val fresh=actual!=null&&SystemClock.elapsedRealtime()-receivedAt in 0L..6_000L
    val ready=fresh&&remote&&!busy
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)){
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Icon(Icons.Filled.SmartToy,"Robo-Rocky",tint=MaterialTheme.colorScheme.tertiary,modifier=Modifier.size(32.dp))
                    Column(Modifier.weight(1f)){
                        Text("GALAXY OS",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                        Text("ATS Mini · Robo-Rocky",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick={if(target!=null||discovering)disconnect() else find()},contentPadding=PaddingValues(horizontal=10.dp,vertical=6.dp)){
                        Text(if(target!=null||discovering)"Trennen" else "Finden")
                    }
                }
                GalaxyRadioDisplay(actual,fresh)
                if(target!=null)Text("ATS Mini · "+target.orEmpty(),style=MaterialTheme.typography.bodySmall)
                else{
                    Text("Galaxy OS 1.1 Webschnittstelle im eigenen WLAN oder Hotspot. Die Firmware bleibt unverändert.",style=MaterialTheme.typography.bodySmall)
                    OutlinedTextField(ipInput,{ipInput=it.take(15)},label={Text("Radio-IP")},placeholder={Text("10.1.1.1")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(enabled=!discovering,onClick={ipInput="10.1.1.1";connect(ipInput)},modifier=Modifier.weight(1f)){Text("Radio-AP")}
                        Button(enabled=!discovering,onClick={connect(ipInput)},modifier=Modifier.weight(1f)){Text("Verbinden")}
                    }
                    TextButton(onClick={showLogin=!showLogin}){Text(if(showLogin)"Web-Anmeldung ausblenden"else"Web-Anmeldung (optional)")}
                    if(showLogin){
                        Text("Nur wenn du am Galaxy OS einen Web-Benutzer eingerichtet hast. Lokales HTTP ist unverschlüsselt; Zugangsdaten bleiben in dieser Sitzung.",style=MaterialTheme.typography.labelSmall)
                        OutlinedTextField(user,{user=it.take(64)},label={Text("Web-Benutzer")},singleLine=true,modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(password,{password=it.take(64)},label={Text("Web-Passwort")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
                    }
                }
                if(status.isNotBlank())Text(status,color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
                if(actual!=null){
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text("Galaxy-OS-Fernsteuerung",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                        Switch(remote,onCheckedChange={enabled->
                            remote=enabled;armed.set(enabled)
                            if(!enabled){if(scanning!=null)stopViewing() else{operation?.cancel();busy=false}}
                        })
                    }
                    GalaxyMemoryPanel(savedMemories,fresh&&!busy,ready,onLoad={loadMemories()},onTune={hz,mode->doCommand(GalaxyCommand.Tune(hz,mode))})
                    GalaxyGuidePanel(ready,onTune={hz,mode->doCommand(GalaxyCommand.Tune(hz,mode))})
                    HorizontalDivider()
                    Text("Betriebsart",fontWeight=FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        GalaxyMode.entries.forEach{mode->
                            FilterChip(selected=inputMode==mode,enabled=remote&&!busy,onClick={
                                if(inputMode!=mode){inputMode=mode;frequency=if(actual.mode==mode)GalaxyControlMath.label(actual.hz,mode) else ""}
                            },label={Text(mode.name)})
                        }
                    }
                    OutlinedTextField(frequency,{frequency=it.replace(',','.').take(14)},enabled=remote&&!busy,label={Text("Frequenz "+inputMode.unit)},
                        placeholder={Text(if(inputMode==GalaxyMode.FM)"95.40" else "7078.000")},singleLine=true,modifier=Modifier.fillMaxWidth(),
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                    val hz=GalaxyControlMath.parse(frequency,inputMode)
                    Button(enabled=ready&&hz!=null,onClick={hz?.let{doCommand(GalaxyCommand.Tune(it,inputMode))}},modifier=Modifier.fillMaxWidth()){Text("Frequenz einstellen")}
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(enabled=ready,onClick={doCommand(GalaxyCommand.Step(false))},modifier=Modifier.weight(1f)){Text("− Schritt")}
                        OutlinedButton(enabled=ready,onClick={doCommand(GalaxyCommand.Step(true))},modifier=Modifier.weight(1f)){Text("＋ Schritt")}
                    }
                    Text("Schrittweite wie am ATS Mini eingestellt.",style=MaterialTheme.typography.labelSmall)
                    HorizontalDivider()
                    Text("Lautstärke · ${actual.volume} / 63",fontWeight=FontWeight.Bold)
                    Slider(value=volume,onValueChange={volume=it;volumeEdited=true},enabled=ready,valueRange=0f..63f,steps=62)
                    OutlinedButton(enabled=ready&&volumeEdited,onClick={doCommand(GalaxyCommand.Volume(volume.roundToInt()))},modifier=Modifier.fillMaxWidth()){
                        Text("Lautstärke übernehmen · ${volume.roundToInt()}")
                    }
                    if(busy&&scanning==null)LinearProgressIndicator(Modifier.fillMaxWidth())
                    GalaxySweepPanel(true,ready,busy,scanning==GalaxyMode.FM,fmSweep,scanProgress,
                        onStart={startSweep(it)},onTune={hz,mode->doCommand(GalaxyCommand.Tune(hz,mode))},onStopViewing={stopViewing()})
                    GalaxySweepPanel(false,ready,busy,scanning!=null&&scanning!=GalaxyMode.FM,hfSweep,scanProgress,
                        onStart={startSweep(it)},onTune={hz,mode->doCommand(GalaxyCommand.Tune(hz,mode))},onStopViewing={stopViewing()})
                    GalaxyInfoPanel(deviceInfo,fresh&&!busy,onLoad={loadInfo()},onOriginal={openOriginal()})
                }
                Text("Nur lokale Verbindung. Keine Änderungen an Speicherkanälen, Firmware oder Systemkonfiguration. Radioantwort statt angenommener Werte.",style=MaterialTheme.typography.labelSmall)
                Button(enabled=fresh,onClick={actual?.let{if(SystemClock.elapsedRealtime()-receivedAt<=6_000)onLog(it)}},modifier=Modifier.fillMaxWidth()){
                    Text("＋ Ins Logbuch übernehmen")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalaxyRadioDisplay(state:GalaxyRadioState?,connected:Boolean){
    val bg=Color(0xFF020611);val panel=Color(0xFF030D27);val line=Color(0xFF123A78)
    val blue=Color(0xFF2585FF);val cyan=Color(0xFF45DFFF);val muted=Color(0xFF7192C6)
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF04112D),bg))).border(1.dp,line).padding(10.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Text(state?.let{it.band.ifBlank{it.mode.name}}?: "ATS MINI",color=muted,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold)
            Text(if(connected)"● LIVE" else "○ OFFLINE",color=if(connected)cyan else muted,fontWeight=FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().background(bg).border(1.dp,line).padding(8.dp),contentAlignment=Alignment.Center){
            Text(state?.station?.ifBlank{"Sender —"}?:"GALAXY OS",fontSize=22.sp,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold,color=cyan,
                maxLines=1,modifier=Modifier.basicMarquee(iterations=Int.MAX_VALUE))
        }
        Column(Modifier.fillMaxWidth().background(bg).border(1.dp,line).padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally){
            RadioDigits(state?.let{GalaxyControlMath.label(it.hz,it.mode)}?:"--.--",state?.mode?.unit?:"MHz")
            Text((state?.mode?.unit?:"MHz")+"  ·  "+(state?.mode?.name?:"—"),color=blue,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().background(bg).border(1.dp,line).padding(10.dp)){
            Text(state?.radioText?.ifBlank{"Radiotext —"}?:"Radiotext —",color=cyan,fontFamily=FontFamily.Monospace,maxLines=1,
                modifier=Modifier.fillMaxWidth().basicMarquee(iterations=Int.MAX_VALUE))
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            listOf("RSSI" to (state?.rssi?.takeIf{it>=0}?.let{"$it dBµV"}?:"—"),"SNR" to (state?.snr?.let{"$it dB"}?:"—"),
                "MODUS" to (state?.let{if(it.mode==GalaxyMode.FM)if(it.stereo)"STEREO" else "MONO" else it.mode.name}?:"—")).forEach{(label,value)->
                Column(Modifier.weight(1f).background(panel).border(1.dp,line).padding(6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    Text(label,color=muted,style=MaterialTheme.typography.labelSmall)
                    Text(value,color=if(value=="STEREO")Color(0xFFFF4A45)else Color(0xFFE7F1FF),fontWeight=FontWeight.Bold,fontFamily=FontFamily.Monospace)
                }
            }
        }
        Text(state?.pty?.ifBlank{"PI nicht über Web-API verfügbar"}?:"PI nicht über Web-API verfügbar",color=muted,style=MaterialTheme.typography.labelSmall)
    }
}
