package de.kurzwellenfreunde.app

import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.util.Locale
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.channels.Channel
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

private data class TefTuneRequest(val source:String,val frequency:Int,val original:Int,val port:Int,val requested:Long,val epoch:Long,val action:TefControlAction?=null)
private data class TefTunePending(val request:TefTuneRequest,val protocol:TefRemoteProtocol,val sent:Long,val triedOther:Boolean=false)
private data class TefActionPending(val request:TefTuneRequest,val sent:Long)
private class TefRemoteSession {
    val armed=AtomicBoolean(false)
    val epoch=AtomicLong(0)
    val requests=Channel<TefTuneRequest>(1)
    fun arm(){epoch.incrementAndGet();armed.set(true)}
    fun disarm(){armed.set(false);epoch.incrementAndGet();requests.tryReceive()}
    fun armedFor(request:TefTuneRequest)=armed.get()&&epoch.get()==request.epoch
}

// A packet must have arrived from this actual on-link peer before a command is
// allowed. The same receiving socket/network is reused; no Internet probing.
private fun onLocalLink(source:String):Boolean=runCatching{
    val address=InetAddress.getByName(source).address
    val interfaces=NetworkInterface.getNetworkInterfaces()?:return@runCatching false
    java.util.Collections.list(interfaces).any{iface->
        iface.isUp&&!iface.isLoopback&&iface.interfaceAddresses.any{link->
            val local=link.address.address
            val prefix=link.networkPrefixLength.toInt()
            prefix in 1..32&&!local.contentEquals(address)&&sameSubnet(local,address,prefix)
        }
    }
}.getOrDefault(false)

private data class FreshTef(val data:TefTelemetry,val received:Long,val port:Int,val frequencyReceived:Long=received)
private data class TefStatus(
    val network:String="",val source:String="",val modern:Int=0,val legacy:Int=0,
    val rejected:Int=0,val other:Int=0,val hint:String="",val unavailable:String=""
)

// Bind only TEF receive sockets, not the app's other network requests.
// A phone acting as hotspot usually has no Wi-Fi client Network; keep wildcard receive in that case.
private fun sameSubnet(a:ByteArray,b:ByteArray,prefix:Int):Boolean{
    if(a.size!=4||b.size!=4||prefix !in 0..32)return false
    for(i in 0 until prefix){
        val mask=1 shl (7-i%8)
        if((a[i/8].toInt() and mask)!=(b[i/8].toInt() and mask))return false
    }
    return true
}
private fun matchingWifi(context:Context,source:String?):Network?{
    val manager=context.getSystemService(ConnectivityManager::class.java)?:return null
    val target=source?.let{InetAddress.getByName(it)}
    return manager.allNetworks.filter{network->
        manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true
    }.firstOrNull{network->
        target==null||manager.getLinkProperties(network)?.linkAddresses?.any{
            sameSubnet(it.address.address,target.address,it.prefixLength)
        }==true
    }
}
private fun openTefPort(port:Int,network:Network?):Pair<DatagramSocket,Boolean>{
    fun open(selected:Network?):DatagramSocket{
        val socket=DatagramSocket(null as SocketAddress?)
        try{
            selected?.bindSocket(socket)
            socket.bind(InetSocketAddress("0.0.0.0",port))
            socket.soTimeout=200
            return socket
        }catch(e:Exception){socket.close();throw e}
    }
    if(network!=null){
        try{return open(network) to true}catch(_:Exception){/* hotspot/wildcard fallback */}
    }
    return open(null) to false
}

@Composable
internal fun TefLiveCard(startAutomatically:Boolean=true,hero:Boolean=false,actionLabel:String="Live-Daten in Entwurf übernehmen",
    heroInfo:String="",mapEnabled:Boolean=true,mapLabel:String="Map",onMap:()->Unit={},heroExtras:@Composable ()->Unit={},
    onObservation:(TefTelemetry?)->Unit={},onUse:(TefTelemetry)->Unit){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("tef_live",Context.MODE_PRIVATE)}
    var ip by rememberSaveable{mutableStateOf(prefs.getString("ip","").orEmpty())}
    var manualSource by remember{mutableStateOf<String?>(null)}
    // Entering a new UKW editor starts passive local discovery. No probes or commands.
    var active by remember{mutableStateOf(startAutomatically)}
    var showDetails by rememberSaveable{mutableStateOf(!hero)}
    var snapshot by remember{mutableStateOf<FreshTef?>(null)}
    var status by remember{mutableStateOf(TefStatus())}
    var error by remember{mutableStateOf("")}
    // Only the dedicated TEF tab exposes commands. Never persist an armed session.
    val remote=remember(active,manualSource){TefRemoteSession()}
    var remoteEnabled by remember(remote){mutableStateOf(false)}
    var tuneInput by remember(remote){mutableStateOf("")}
    var step by remember(remote){mutableIntStateOf(10)}
    var tuneBusy by remember(remote){mutableStateOf(false)}
    var tuneMessage by remember(remote){mutableStateOf("")}
    var confirmedProtocol by remember(remote){mutableStateOf<TefRemoteProtocol?>(null)}
    // Results remain visible after end or disconnect; only this screen session owns them.
    var scanRows by remember{mutableStateOf<List<TefScanReading>>(emptyList())}
    var scanStatus by remember{mutableStateOf("")}
    var showScanResults by remember{mutableStateOf(true)}
    var scanLimit by remember{mutableIntStateOf(12)}
    DisposableEffect(remote){onDispose{remote.disarm();remote.requests.close()}}
    LaunchedEffect(snapshot?.port,active){
        // A change of receive protocol (or loss of live data) invalidates commands.
        remote.disarm();remoteEnabled=false;tuneBusy=false;confirmedProtocol=null
    }
    fun requestTune(frequency:Int){
        val current=snapshot
        val source=TefTelemetryParser.localIp(status.source)
        if(!hero||!active||!remoteEnabled||!remote.armed.get()||tuneBusy||
            current==null||source==null||current.data.scanActive==true||
            SystemClock.elapsedRealtime()-current.frequencyReceived !in 0L..6_000L||
            !TefRemoteCommand.supported(frequency))return
        if(TefRemoteCommand.matches(frequency,current.data.mhz)){
            tuneMessage="Radio ist bereits auf dieser Frequenz.";return
        }
        if(remote.requests.trySend(TefTuneRequest(source,frequency,TefRemoteCommand.nearest(current.data.mhz),current.port,SystemClock.elapsedRealtime(),remote.epoch.get())).isSuccess){
            tuneBusy=true;tuneMessage="Abstimmbefehl wird vorbereitet …"
        }
    }
    fun requestControl(action:TefControlAction){
        val current=snapshot?:return
        val source=TefTelemetryParser.localIp(status.source)?:return
        if(!hero||!active||!remoteEnabled||!remote.armed.get()||tuneBusy||
            current.port!=9100||SystemClock.elapsedRealtime()-current.frequencyReceived !in 0L..6_000L)return
        if(TefRemoteCommand.preferred(current.port,current.data.firmwareVersion,confirmedProtocol)!=TefRemoteProtocol.APP&&action!=TefControlAction.SCAN_STOP)return
        if(action==TefControlAction.SCAN_START&&current.data.scanActive!=false)return
        if(action!=TefControlAction.SCAN_STOP&&current.data.scanActive==true)return
        if(action==TefControlAction.SCAN_STOP&&current.data.scanActive!=true)return
        val original=TefRemoteCommand.nearest(current.data.mhz)
        val req=TefTuneRequest(source,original,original,current.port,SystemClock.elapsedRealtime(),remote.epoch.get(),action)
        if(remote.requests.trySend(req).isSuccess){tuneBusy=true;tuneMessage=action.label+" wird gesendet …"}
    }
    val observation by rememberUpdatedState(onObservation)
    LaunchedEffect(snapshot){observation(snapshot?.data)}
    val owner=remember(context){generateSequence(context){c->(c as? ContextWrapper)?.baseContext?.takeIf{it!==c}}.filterIsInstance<LifecycleOwner>().firstOrNull()}
    DisposableEffect(owner,remote){
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_PAUSE||event==Lifecycle.Event.ON_STOP){remote.disarm();remoteEnabled=false;tuneBusy=false}
            if(event==Lifecycle.Event.ON_STOP){active=false;snapshot=null}
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose{owner?.lifecycle?.removeObserver(observer)}
    }
    LaunchedEffect(active,manualSource,remote){
        if(!active)return@LaunchedEffect
        val manual=manualSource
        status=TefStatus(source=manual.orEmpty())
        snapshot=null
        try{
            withContext(Dispatchers.IO){
                val wifi=context.applicationContext.getSystemService(WifiManager::class.java)
                val lock=runCatching{wifi?.createMulticastLock("Kurzwellenfreunde:TEF")?.apply{
                    setReferenceCounted(false);acquire()
                }}.getOrNull()
                val sockets=mutableListOf<Pair<Int,DatagramSocket>>()
                try{
                    val network=runCatching{matchingWifi(context,manual)}.getOrNull()
                    var boundWifi=false
                    val unavailable=mutableListOf<Int>()
                    for(port in listOf(9100,9030)){
                        try{
                            val (socket,bound)=openTefPort(port,network)
                            sockets+=port to socket
                            boundWifi=boundWifi||bound
                        }catch(_:Exception){unavailable+=port}
                    }
                    if(sockets.isEmpty())throw IllegalStateException("no port")
                    val route=if(boundWifi)"WLAN-Netzwerk" else "Lokaler Empfang / Hotspot"
                    val unavailableText=unavailable.takeIf{it.isNotEmpty()}?.joinToString(", ").orEmpty()
                    var source=manual
                    var modern=0;var legacy=0;var rejected=0;var other=0
                    var hint=""
                    var modernData:FreshTef?=null
                    var pending:TefTunePending?=null
                    var actionPending:TefActionPending?=null
                    var ownedScan:TefTuneRequest?=null
                    var scanSeen=false
                    var scanCollector:TefScanCollector?=null
                    var endStopSent=false
                    val learned=mutableMapOf<Int,TefRemoteProtocol>()
                    var lastStatus=0L
                    val assembler=LegacyTefAssembler()
                    val buffer=ByteArray(4097)
                    // Stop only a scan that THIS session started, to the same recently observed local radio.
                    fun stopOwnedScan(){
                        val req=ownedScan?:return
                        ownedScan=null;scanSeen=false
                        val seen=modernData?:return
                        val now=SystemClock.elapsedRealtime()
                        if(source!=req.source||now-seen.received !in 0L..6_000L||!onLocalLink(req.source))return
                        val receiver=sockets.firstOrNull{it.first==9100}?.second?:return
                        runCatching{
                            val bytes=TefControlAction.SCAN_STOP.payload().toByteArray(Charsets.US_ASCII)
                            receiver.send(DatagramPacket(bytes,bytes.size,InetAddress.getByName(req.source),TefRemoteCommand.PORT))
                        }
                    }
                    try{
                    while(isActive){
                        for((port,socket) in sockets){
                            if(!isActive)break
                            val packet=DatagramPacket(buffer,buffer.size)
                            try{socket.receive(packet)}catch(_:SocketTimeoutException){continue}
                            val address=TefTelemetryParser.localIp(packet.address.hostAddress.orEmpty())?:continue
                            if(source!=null&&address!=source){
                                other=(other+1).coerceAtMost(999_999);continue
                            }
                            if(port==9100)modern=(modern+1).coerceAtMost(999_999) else legacy=(legacy+1).coerceAtMost(999_999)
                            val now=SystemClock.elapsedRealtime()
                            if(packet.length>4096){rejected=(rejected+1).coerceAtMost(999_999);continue}
                            val row=String(buffer,0,packet.length,Charsets.UTF_8)
                            val valid=if(port==9100){
                                val data=TefTelemetryParser.parse(row)
                                if(data!=null){
                                    modernData=FreshTef(data,now,9100);hint=""
                                    // Record every actual 9100 report received for our app-started scan.
                                    ownedScan?.takeIf{it.source==address&&remote.armedFor(it)}?.let{scanCollector?.observe(data)}
                                }
                                else if(source==null||source==address){
                                    hint=TefTelemetryParser.diagnosticHeader(row)
                                }
                                data!=null
                            }else assembler.accept(row,now)
                            if(valid&&source==null)source=address
                            if(!valid)rejected=(rejected+1).coerceAtMost(999_999)
                        }
                        val now=SystemClock.elapsedRealtime()
                        // Prefer complete 9100 telemetry; legacy confirmation uses the timestamp
                        // of an actual frequency datagram, never a new signal/RDS-only report.
                        val current=modernData?.takeIf{now-it.received<=6_000}
                            ?:assembler.snapshot(now)?.let{data->
                                assembler.frequencyReceivedAt?.let{seen->FreshTef(data,now,9030,seen)}
                            }
                        fun sendTune(request:TefTuneRequest,protocol:TefRemoteProtocol):Long?{
                            val receiver=sockets.firstOrNull{it.first==request.port}?.second?:return null
                            val bytes=TefRemoteCommand.payload(request.frequency,protocol)?.toByteArray(Charsets.US_ASCII)?:return null
                            if(!hero||!remote.armedFor(request)||!isActive||source!=request.source||!onLocalLink(request.source))return null
                            val sentAt=SystemClock.elapsedRealtime()
                            receiver.send(DatagramPacket(bytes,bytes.size,InetAddress.getByName(request.source),TefRemoteCommand.PORT))
                            return sentAt
                        }
                        if(ownedScan?.let{!remote.armedFor(it)}==true||ownedScan!=null&&current?.port!=9100){
                            stopOwnedScan()
                            withContext(Dispatchers.Main){scanStatus="Verbindung/Steuerung beendet. Scan ggf. am Radio stoppen."}
                        }
                        if(ownedScan!=null&&scanSeen&&current?.data?.scanActive==false){
                            ownedScan=null;scanSeen=false
                            withContext(Dispatchers.Main){scanStatus=if(endStopSent)"Bandende erreicht · Scan beendet" else "TEF meldet Scan beendet"}
                        }
                        if(actionPending?.let{!remote.armedFor(it.request)}==true)actionPending=null
                        actionPending?.let{attempt->
                            val req=attempt.request
                            val action=req.action!!
                            val report=current?.takeIf{it.port==9100&&source==req.source}
                            val outcome=TefRemoteCommand.controlDecision(action,req.original,attempt.sent,
                                report?.frequencyReceived,report?.data,now)
                            if(outcome!=TefControlDecision.WAIT){
                                actionPending=null
                                if(action==TefControlAction.SCAN_START){
                                    if(outcome==TefControlDecision.CONFIRMED){
                                        scanSeen=true
                                        withContext(Dispatchers.Main){if(remote.armedFor(req))scanStatus="DX-Scan läuft · empfangene Messpunkte"}
                                    }else{
                                        stopOwnedScan()
                                        withContext(Dispatchers.Main){if(remote.armedFor(req))scanStatus="Scanstart nicht bestätigt. Bitte am Radio prüfen."}
                                    }
                                }
                                if(action==TefControlAction.SCAN_STOP){
                                    if(outcome==TefControlDecision.CONFIRMED){ownedScan=null;scanSeen=false}
                                    withContext(Dispatchers.Main){
                                        if(remote.armedFor(req))scanStatus=if(outcome==TefControlDecision.CONFIRMED)
                                            if(endStopSent)"Bandende erreicht · Scan beendet" else "DX-Scan beendet"
                                        else if(endStopSent)"Bandende erreicht · Stop gesendet, Bestätigung fehlt" else "Stop gesendet, Bestätigung fehlt"
                                    }
                                }
                                withContext(Dispatchers.Main){
                                    if(remote.armedFor(req)){
                                        tuneBusy=false
                                        tuneMessage=when{
                                            outcome==TefControlDecision.CONFIRMED&&action==TefControlAction.RDS_RESET -> "RDS-Daten leer gemeldet; warte auf neue RDS-Daten."
                                            outcome==TefControlDecision.CONFIRMED&&(action==TefControlAction.SEEK_DOWN||action==TefControlAction.SEEK_UP) -> {
                                                tuneInput=TefRemoteCommand.inputLabel(TefRemoteCommand.nearest(report!!.data.mhz))
                                                "Neue Frequenz vom TEF gemeldet: "+tuneInput+" MHz"
                                            }
                                            outcome==TefControlDecision.CONFIRMED -> action.label+" · vom TEF bestätigt"
                                            action==TefControlAction.RDS_RESET -> "RDS-Reset gesendet; erneute Dekodierung am Radio."
                                            action==TefControlAction.SCAN_STOP||action==TefControlAction.SCAN_START -> "Scan nicht bestätigt. Bitte am Radio prüfen und ggf. stoppen."
                                            else -> "Suchlauf gesendet, keine neue Frequenz bestätigt."
                                        }
                                    }
                                }
                            }
                        }
                        // A single, explicitly started pass ends at the upper band edge or wrap.
                        // Use the documented stop command once, then wait for the real scan flag.
                        ownedScan?.let{started->
                            val report=current?.takeIf{it.port==9100&&source==started.source}
                            if(scanCollector?.bandEnd==true&&!endStopSent&&actionPending==null&&
                                remote.armedFor(started)&&report!=null&&report.data.scanActive==true&&
                                now-report.frequencyReceived in 0L..6_000L&&onLocalLink(started.source)){
                                endStopSent=true
                                val receiver=sockets.firstOrNull{it.first==9100}?.second
                                val sentAt=runCatching{
                                    if(receiver==null||!remote.armedFor(started))return@runCatching null
                                    val bytes=TefControlAction.SCAN_STOP.payload().toByteArray(Charsets.US_ASCII)
                                    val sent=SystemClock.elapsedRealtime()
                                    receiver.send(DatagramPacket(bytes,bytes.size,InetAddress.getByName(started.source),TefRemoteCommand.PORT))
                                    sent
                                }.getOrNull()
                                if(sentAt!=null){
                                    actionPending=TefActionPending(started.copy(action=TefControlAction.SCAN_STOP,requested=now),sentAt)
                                    withContext(Dispatchers.Main){
                                        if(remote.armedFor(started)){tuneBusy=true;scanStatus="Bandende erreicht · stoppe Scan …"}
                                    }
                                }else withContext(Dispatchers.Main){
                                    scanStatus="Bandende erreicht · Stop nicht gesendet, am Radio prüfen"
                                }
                            }
                        }
                        if(pending?.let{!remote.armedFor(it.request)}==true)pending=null
                        pending?.let{attempt->
                            val req=attempt.request
                            val report=current?.takeIf{it.port==req.port&&source==req.source}
                            val decision=TefRemoteCommand.decide(req.frequency,req.original,attempt.sent,
                                report?.frequencyReceived,report?.data?.mhz,now,attempt.triedOther)
                            when(decision){
                                TefTuneDecision.WAIT -> Unit
                                TefTuneDecision.CONFIRMED -> {
                                    pending=null
                                    // This is the last successful variant, not an asserted firmware identity.
                                    learned[req.port]=attempt.protocol
                                    withContext(Dispatchers.Main){
                                        if(remote.armedFor(req)){
                                            tuneBusy=false;tuneInput=TefRemoteCommand.inputLabel(req.frequency)
                                            confirmedProtocol=attempt.protocol
                                            tuneMessage="Vom TEF bestätigt: "+tuneInput+" MHz · "+attempt.protocol.label
                                        }
                                    }
                                }
                                TefTuneDecision.TRY_OTHER -> {
                                    val alternative=attempt.protocol.other()
                                    val sentAt=runCatching{sendTune(req,alternative)}.getOrNull()
                                    if(sentAt!=null){
                                        pending=TefTunePending(req,alternative,sentAt,true)
                                        withContext(Dispatchers.Main){
                                            if(remote.armedFor(req))tuneMessage="Automatische Protokollwahl: "+alternative.label+" · "+TefRemoteCommand.label(req.frequency)+" MHz"
                                        }
                                    }else{
                                        pending=null
                                        withContext(Dispatchers.Main){
                                            if(remote.armedFor(req)){tuneBusy=false;tuneMessage="Netzwerkwechsel oder lokaler Versand nicht möglich. Kein weiterer Befehl."}
                                        }
                                    }
                                }
                                TefTuneDecision.STOP -> {
                                    pending=null
                                    withContext(Dispatchers.Main){
                                        if(remote.armedFor(req)){
                                            tuneBusy=false
                                            tuneMessage="Keine passende Frequenzbestätigung. Menü am TEF schließen, Live-Daten prüfen und erneut versuchen."
                                        }
                                    }
                                }
                            }
                        }
                        remote.requests.tryReceive().getOrNull()?.let{request->
                            val action=request.action
                            if(action!=null){
                                val report=current?.takeIf{it.port==9100&&source==request.source}
                                val appProtocol=report?.let{TefRemoteCommand.preferred(9100,it.data.firmwareVersion,learned[9100])==TefRemoteProtocol.APP}==true
                                val nowAction=SystemClock.elapsedRealtime()
                                val receiver=sockets.firstOrNull{it.first==9100}?.second
                                val allowed=hero&&remote.armedFor(request)&&pending==null&&actionPending==null&&isActive&&
                                    report!=null&&receiver!=null&&
                                    nowAction-request.requested in 0L..2_500L&&nowAction-report.frequencyReceived in 0L..6_000L&&
                                    TefTelemetryParser.localIp(request.source)==request.source&&onLocalLink(request.source)&&
                                    (appProtocol||action==TefControlAction.SCAN_STOP)&&
                                    (action==TefControlAction.SCAN_STOP||TefRemoteCommand.matches(request.original,report.data.mhz))&&
                                    when(action){
                                        TefControlAction.SCAN_START -> report.data.scanActive==false
                                        TefControlAction.SCAN_STOP -> report.data.scanActive==true
                                        else -> report.data.scanActive!=true
                                    }
                                val sentAt=if(allowed&&remote.armedFor(request))runCatching{
                                    val bytes=action.payload().toByteArray(Charsets.US_ASCII)
                                    val sent=SystemClock.elapsedRealtime()
                                    receiver!!.send(DatagramPacket(bytes,bytes.size,InetAddress.getByName(request.source),TefRemoteCommand.PORT))
                                    sent
                                }.getOrNull() else null
                                if(sentAt!=null){
                                    actionPending=TefActionPending(request,sentAt)
                                    if(action==TefControlAction.SCAN_START){
                                        ownedScan=request;scanSeen=false;endStopSent=false
                                        scanCollector=TefScanCollector(request.original)
                                        withContext(Dispatchers.Main){
                                            scanRows=emptyList();scanLimit=12;showScanResults=true;scanStatus="DX-Scan angefordert …"
                                        }
                                    }
                                    withContext(Dispatchers.Main){
                                        if(remote.armedFor(request))tuneMessage=action.label+" · warte auf Live-Daten"
                                    }
                                }else withContext(Dispatchers.Main){
                                    if(remote.armedFor(request)){tuneBusy=false;tuneMessage="App-Protokoll oder frische lokale Meldung fehlt. Nicht gesendet."}
                                }
                                return@let
                            }
                            val allowed=hero&&remote.armedFor(request)&&pending==null&&actionPending==null&&isActive&&
                                current!=null&&current.port==request.port&&current.data.scanActive!=true&&
                                TefRemoteCommand.matches(request.original,current.data.mhz)&&
                                TefRemoteCommand.canSend(request.source,source,current.frequencyReceived,request.requested,now,request.frequency)
                            if(!allowed){
                                withContext(Dispatchers.Main){
                                    if(remote.armedFor(request)){tuneBusy=false;tuneMessage="Keine frische, unveränderte lokale Frequenz oder Netzwerkwechsel. Nicht gesendet."}
                                }
                            }else{
                                try{
                                    val protocol=TefRemoteCommand.preferred(request.port,current!!.data.firmwareVersion,learned[request.port])
                                    val sentAt=sendTune(request,protocol)
                                    if(sentAt!=null){
                                        pending=TefTunePending(request,protocol,sentAt)
                                        withContext(Dispatchers.Main){
                                            if(remote.armedFor(request))tuneMessage="Warte auf Bestätigung: "+TefRemoteCommand.label(request.frequency)+" MHz · "+protocol.label
                                        }
                                    }else withContext(Dispatchers.Main){
                                        if(remote.armedFor(request)){tuneBusy=false;tuneMessage="Lokaler Abstimmbefehl nicht gesendet."}
                                    }
                                }catch(cancelled:CancellationException){throw cancelled}
                                catch(_:Exception){
                                    withContext(Dispatchers.Main){
                                        if(remote.armedFor(request)){tuneBusy=false;tuneMessage="Abstimmbefehl konnte lokal nicht gesendet werden."}
                                    }
                                }
                            }
                        }
                        if(now-lastStatus>=500){
                            lastStatus=now
                            val state=TefStatus(route,source.orEmpty(),modern,legacy,rejected,other,hint,unavailableText)
                            val rows=scanCollector?.readings()
                            withContext(Dispatchers.Main){status=state;snapshot=current;if(rows!=null)scanRows=rows}
                        }
                    }
                    }finally{stopOwnedScan()}
                }finally{
                    sockets.forEach{it.second.close()}
                    if(lock?.isHeld==true)lock.release()
                }
            }
        }catch(cancelled:CancellationException){throw cancelled}
        catch(_:Exception){error="UDP-Empfang nicht möglich. TEF Logger ganz schließen und WLAN prüfen.";active=false;snapshot=null}
    }
    fun startAuto(){error="";manualSource=null;active=true}
    fun disconnect(){
        if(snapshot?.data?.scanActive==true||scanStatus.contains("angefordert")||scanStatus.contains("stoppe Scan"))scanStatus="Verbindung getrennt. Scan ggf. am Radio stoppen."
        remote.disarm();remoteEnabled=false
        if(status.source.isNotBlank())ip=status.source
        active=false;snapshot=null
    }
    fun connectManual(){
        val source=TefTelemetryParser.localIp(ip)
        if(source==null)error="Bitte eine gültige private IPv4-Adresse eingeben."
        else{error="";ip=source;prefs.edit().putString("ip",source).apply();manualSource=source;active=true}
    }
    val current=snapshot
    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(hero){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.primaryContainer,RoundedCornerShape(8.dp)),contentAlignment=Alignment.Center){
                        Icon(Icons.Filled.SmartToy,contentDescription="Robo-Rocky",modifier=Modifier.size(24.dp),tint=MaterialTheme.colorScheme.tertiary)
                    }
                    Column(Modifier.weight(1f)){
                        Text("TEF6686 DX-Logger",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                        Text("Robo-Rocky · UKW-DX",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                    }
                    OutlinedButton(onClick={if(active)disconnect() else startAuto()},contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp)){
                        Text(if(active&&current!=null)"Trennen" else if(active)"Stopp" else "Verbinden")
                    }
                }
                if(heroInfo.isNotBlank())Text(heroInfo,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.tertiary)
                TefRadioDisplay(current?.data,active&&current!=null)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Column(Modifier.weight(1f)){
                        Text(if(current!=null)"TEF "+status.source else if(active)"Suche nach lokalem TEF …" else "Nicht verbunden",style=MaterialTheme.typography.bodySmall)
                        if(current!=null)Text(listOfNotNull(if(current.port==9030)"StationList 9030" else "Logger 9100",current.data.firmwareVersion.takeIf{it.isNotBlank()}?.let{"FW $it"}).joinToString(" · "),style=MaterialTheme.typography.labelSmall)
                    }
                    Button(enabled=mapEnabled,onClick=onMap){Text(mapLabel)}
                }
                if(current!=null){
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                        Text("TEF-Fernsteuerung",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                        Switch(checked=remoteEnabled,onCheckedChange={enabled->
                            remoteEnabled=enabled
                            if(enabled){remote.arm();tuneInput=TefRemoteCommand.inputLabel(TefRemoteCommand.nearest(current.data.mhz));tuneMessage=""}
                            else{
                                if(current.data.scanActive==true||scanStatus.contains("angefordert"))scanStatus="Fernsteuerung aus. Scan ggf. am Radio stoppen."
                                remote.disarm();tuneBusy=false;tuneMessage=""
                            }
                        })
                    }
                    val freshFrequency=SystemClock.elapsedRealtime()-current.frequencyReceived in 0L..6_000L
                    val scanning=current.data.scanActive==true
                    val extraAvailable=current.port==9100&&TefRemoteCommand.preferred(current.port,current.data.firmwareVersion,confirmedProtocol)==TefRemoteProtocol.APP
                    val ready=remoteEnabled&&freshFrequency&&!tuneBusy&&!scanning
                    Text("Frequenzscan",style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        OutlinedButton(enabled=ready&&extraAvailable,onClick={requestControl(TefControlAction.SEEK_DOWN)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=4.dp,vertical=8.dp)){Text("◀ Suche")}
                        OutlinedButton(enabled=ready&&extraAvailable,onClick={requestControl(TefControlAction.SEEK_UP)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=4.dp,vertical=8.dp)){Text("Suche ▶")}
                        OutlinedButton(enabled=ready&&extraAvailable,onClick={requestControl(TefControlAction.RDS_RESET)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=4.dp,vertical=8.dp)){Text("RDS Reset")}
                    }
                    OutlinedButton(enabled=remoteEnabled&&freshFrequency&&!tuneBusy&&current.port==9100&&(scanning||extraAvailable&&current.data.scanActive==false),
                        onClick={requestControl(if(scanning)TefControlAction.SCAN_STOP else TefControlAction.SCAN_START)},modifier=Modifier.fillMaxWidth()){
                        Text(if(scanning)"■ DX-Scan stoppen" else "▶ DX-Scan starten")
                    }
                    if(scanning)Text("Scan vom Radio gemeldet. Bei Verbindungsverlust ggf. direkt am TEF stoppen.",color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
                    TefScanResults(scanStatus,scanRows,scanLimit,showScanResults,ready,
                        onToggle={showScanResults=!showScanResults},onMore={scanLimit+=24},onTune={requestTune(it)})
                    if(remoteEnabled&&!extraAvailable)Text("Suchlauf/RDS-Reset benötigen das App-Protokoll.",style=MaterialTheme.typography.bodySmall)
                    if(remoteEnabled&&!freshFrequency)Text("Keine frische Frequenzmeldung. Bei StationList am Radio kurz abstimmen.",style=MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    OutlinedTextField(tuneInput,{tuneInput=it.replace(',','.').take(7)},enabled=remoteEnabled&&!scanning,label={Text("Frequenz MHz")},placeholder={Text("95.40")},singleLine=true,
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
                    val target=TefRemoteCommand.parse(tuneInput)
                    Button(enabled=ready&&target!=null,onClick={target?.let(::requestTune)},modifier=Modifier.fillMaxWidth()){Text("Frequenz einstellen")}
                    if(remoteEnabled&&target==null)Text("87.50–107.99 MHz · Schritte von 10 kHz.",style=MaterialTheme.typography.bodySmall)
                    Text("Schrittweite",style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        FilterChip(selected=step==1,enabled=remoteEnabled,onClick={step=1},label={Text("10 kHz")})
                        FilterChip(selected=step==5,enabled=remoteEnabled,onClick={step=5},label={Text("50 kHz")})
                        FilterChip(selected=step==10,enabled=remoteEnabled,onClick={step=10},label={Text("100 kHz")})
                    }
                    val here=TefRemoteCommand.nearest(current.data.mhz)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(enabled=ready&&TefRemoteCommand.supported(here-step),onClick={requestTune(here-step)},modifier=Modifier.weight(1f)){Text("− ${step*10} kHz")}
                        OutlinedButton(enabled=ready&&TefRemoteCommand.supported(here+step),onClick={requestTune(here+step)},modifier=Modifier.weight(1f)){Text("＋ ${step*10} kHz")}
                    }
                    if(tuneMessage.isNotBlank())Text(tuneMessage,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.tertiary)
                }else{
                    if(active&&status.legacy>0)Text("StationList-Daten vorhanden. Bitte einmal am TEF abstimmen.",style=MaterialTheme.typography.bodySmall)
                    TefScanResults(scanStatus,scanRows,scanLimit,showScanResults,false,
                        onToggle={showScanResults=!showScanResults},onMore={scanLimit+=24},onTune={})
                }
                TextButton(onClick={showDetails=!showDetails},modifier=Modifier.fillMaxWidth()){Text(if(showDetails)"Verbindungsdetails ausblenden" else "Verbindungsdetails anzeigen")}
            }else{
                Text("TEF6686 · Live-Daten",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                if(!active)Button(onClick={startAuto()},modifier=Modifier.fillMaxWidth()){Text("TEF automatisch finden")}
                else{
                    Button(onClick={disconnect()},modifier=Modifier.fillMaxWidth()){Text("Live-Daten trennen")}
                    Text(if(status.source.isNotBlank())"TEF: "+status.source else "Suche nach lokalem TEF …",fontWeight=FontWeight.Bold)
                    if(current!=null){
                        Text(String.format(Locale.GERMANY,"%.2f MHz",current.data.mhz),fontWeight=FontWeight.Bold)
                        Text(listOf("PI: "+current.data.pi.ifBlank{"–"},"PS: "+current.data.ps.ifBlank{"–"},current.data.dbuv?.let{"$it dBµV"}?:"Pegel: –").joinToString(" · "))
                        Text(if(current.port==9030)"StationList 9030 · Teilmeldungen; Werte am Radio vergleichen." else "Logger 9100",style=MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick={if(SystemClock.elapsedRealtime()-current.received<=6_000)onUse(current.data)},modifier=Modifier.fillMaxWidth()){Text(actionLabel)}
                    }else Text("Warte auf frische Daten vom Radio.",style=MaterialTheme.typography.bodySmall)
                }
            }
            if(showDetails||!hero){
                Text("Radio und Handy im selben WLAN oder Handy-Hotspot. StationList Client IP im Radio = IP des Handys. Automatische Erkennung über UDP 9100 und 9030. TEF Logger ganz schließen.",style=MaterialTheme.typography.bodySmall)
                if(!active){
                    OutlinedTextField(ip,{ip=it.take(15)},label={Text("Radio-IP (optional)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedButton(onClick={connectManual()},modifier=Modifier.fillMaxWidth()){Text("Mit Radio-IP verbinden")}
                }else{
                    Text("${status.network} · 9100: ${status.modern} · 9030: ${status.legacy} · Unbekannt: ${status.rejected}",style=MaterialTheme.typography.bodySmall)
                    if(status.other>0)Text("Weitere IPs ignoriert: ${status.other} Pakete.",style=MaterialTheme.typography.bodySmall)
                    if(status.hint.isNotBlank())Text(status.hint,style=MaterialTheme.typography.bodySmall)
                    if(status.unavailable.isNotBlank())Text("Port belegt oder nicht verfügbar: ${status.unavailable}.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                }
            }
            if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            if(hero){
                heroExtras()
                Text("Nur lokale Steuerung und manuelles Loggen. Bei Verbindungsverlust ggf. den Scan am TEF stoppen.",style=MaterialTheme.typography.labelSmall)
                Button(enabled=current!=null&&SystemClock.elapsedRealtime()-current.received<=6_000,onClick={
                    current?.let{if(SystemClock.elapsedRealtime()-it.received<=6_000)onUse(it.data)}
                },modifier=Modifier.fillMaxWidth()){Text(actionLabel)}
            }else Text("Nur lokaler Empfang, keine Fernsteuerung, kein automatisches Speichern und kein Hochladen. Beim Verlassen endet die Verbindung.",style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TefScanResults(status:String,rows:List<TefScanReading>,limit:Int,expanded:Boolean,ready:Boolean,
    onToggle:()->Unit,onMore:()->Unit,onTune:(Int)->Unit){
    if(status.isBlank())return
    Text(status,color=MaterialTheme.colorScheme.tertiary,fontWeight=FontWeight.Bold)
    OutlinedButton(onClick=onToggle,modifier=Modifier.fillMaxWidth()){
        Text((if(expanded)"▾ " else "▸ ")+"Scanergebnisse · ${rows.size} Messpunkte · ${rows.count{it.pi.isNotBlank()}} RDS")
    }
    if(expanded){
        Text("Nur vom TEF gemeldete Frequenzen · stärkster gemessener Pegel. Ohne RDS kein bestätigter Sender.",style=MaterialTheme.typography.labelSmall)
        if(rows.isEmpty())Text("Noch keine Messpunkte empfangen.",style=MaterialTheme.typography.bodySmall)
        rows.take(limit).forEach{row->
            OutlinedButton(enabled=ready&&TefRemoteCommand.supported(row.frequency),onClick={onTune(row.frequency)},modifier=Modifier.fillMaxWidth(),
                colors=ButtonDefaults.outlinedButtonColors(disabledContentColor=MaterialTheme.colorScheme.onSurface)){
                Column(Modifier.weight(1f)){
                    Text(TefRemoteCommand.inputLabel(row.frequency)+" MHz · "+row.ps.ifBlank{"RDS-Name —"},fontWeight=FontWeight.Bold)
                    Text("PI: "+row.pi.ifBlank{"—"}+" · "+(row.peakDbuv?.let{String.format(Locale.US,"%.1f dBµV",it)}?:"Pegel —"),style=MaterialTheme.typography.labelSmall)
                }
                if(ready)Text("▶")
            }
        }
        if(rows.size>limit)TextButton(onClick=onMore,modifier=Modifier.fillMaxWidth()){Text("Weitere Messpunkte")}
    }
}
