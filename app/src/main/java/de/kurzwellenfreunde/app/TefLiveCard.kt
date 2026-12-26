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
import kotlinx.coroutines.channels.Channel
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

private data class TefTuneRequest(val source:String,val frequency:Int,val requested:Long)
private data class TefTunePending(val frequency:Int,val sent:Long)
private class TefRemoteSession {
    val armed=AtomicBoolean(false)
    val requests=Channel<TefTuneRequest>(1)
    fun disarm(){armed.set(false);requests.tryReceive()}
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

private data class FreshTef(val data:TefTelemetry,val received:Long,val port:Int)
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
internal fun TefLiveCard(startAutomatically:Boolean=true,hero:Boolean=false,actionLabel:String="Live-Daten in Entwurf übernehmen",onObservation:(TefTelemetry?)->Unit={},onUse:(TefTelemetry)->Unit){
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
    DisposableEffect(remote){onDispose{remote.disarm();remote.requests.close()}}
    LaunchedEffect(snapshot?.port,active){
        if(!active||snapshot?.port!=9100){
            remote.disarm();remoteEnabled=false;tuneBusy=false
        }
    }
    fun requestTune(frequency:Int){
        val current=snapshot
        val source=TefTelemetryParser.localIp(status.source)
        if(!hero||!active||!remoteEnabled||!remote.armed.get()||tuneBusy||
            current==null||current.port!=9100||source==null||
            SystemClock.elapsedRealtime()-current.received>6_000||
            TefRemoteCommand.payload(frequency)==null)return
        if(TefRemoteCommand.matches(frequency,current.data.mhz)){
            tuneMessage="Radio ist bereits auf dieser Frequenz.";return
        }
        if(remote.requests.trySend(TefTuneRequest(source,frequency,SystemClock.elapsedRealtime())).isSuccess){
            tuneBusy=true;tuneMessage="Abstimmbefehl wird vorbereitet …"
        }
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
                    var lastStatus=0L
                    val assembler=LegacyTefAssembler()
                    val buffer=ByteArray(4097)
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
                                if(data!=null){modernData=FreshTef(data,now,9100);hint=""}
                                else if(source==null||source==address){
                                    hint=TefTelemetryParser.diagnosticHeader(row)
                                }
                                data!=null
                            }else assembler.accept(row,now)
                            if(valid&&source==null)source=address
                            if(!valid)rejected=(rejected+1).coerceAtMost(999_999)
                        }
                        val now=SystemClock.elapsedRealtime()
                        // One explicit command at a time; don't retry automatically.
                        // A fresh 9100 report from the same source is the confirmation.
                        if(!remote.armed.get())pending=null
                        pending?.let{sent->
                            val confirmed=modernData?.let{it.received>sent.sent&&TefRemoteCommand.matches(sent.frequency,it.data.mhz)}==true
                            if(confirmed||now-sent.sent>=5_000){
                                pending=null
                                withContext(Dispatchers.Main){
                                    tuneBusy=false
                                    tuneMessage=if(confirmed)"Vom TEF bestätigt: "+TefRemoteCommand.label(sent.frequency)+" MHz"
                                    else "Keine Bestätigung vom Radio. Menü am TEF schließen und erneut versuchen."
                                }
                            }
                        }
                        remote.requests.tryReceive().getOrNull()?.let{request->
                            val current=modernData
                            val payload=TefRemoteCommand.payload(request.frequency)
                            val receiver=sockets.firstOrNull{it.first==9100}?.second
                            val allowed=hero&&remote.armed.get()&&pending==null&&isActive&&
                                current!=null&&TefRemoteCommand.canSend(request.source,source,current.received,request.requested,now,request.frequency)&&
                                payload!=null&&receiver!=null&&
                                onLocalLink(request.source)
                            if(!allowed){
                                withContext(Dispatchers.Main){tuneBusy=false;tuneMessage="Kein frischer lokaler TEF-Empfang oder Netzwerkwechsel. Nicht gesendet."}
                            }else{
                                try{
                                    if(remote.armed.get()&&isActive){
                                        val bytes=payload!!.toByteArray(Charsets.US_ASCII)
                                        val sentAt=SystemClock.elapsedRealtime()
                                        receiver!!.send(DatagramPacket(bytes,bytes.size,InetAddress.getByName(request.source),TefRemoteCommand.PORT))
                                        pending=TefTunePending(request.frequency,sentAt)
                                        withContext(Dispatchers.Main){tuneMessage="Warte auf Bestätigung: "+TefRemoteCommand.label(request.frequency)+" MHz"}
                                    }else withContext(Dispatchers.Main){tuneBusy=false}
                                }catch(cancelled:CancellationException){throw cancelled}
                                catch(_:Exception){
                                    withContext(Dispatchers.Main){tuneBusy=false;tuneMessage="Abstimmbefehl konnte lokal nicht gesendet werden."}
                                }
                            }
                        }
                        if(now-lastStatus>=500){
                            lastStatus=now
                            val current=modernData?.takeIf{now-it.received<=6_000}
                                ?:assembler.snapshot(now)?.let{FreshTef(it,now,9030)}
                            val state=TefStatus(route,source.orEmpty(),modern,legacy,rejected,other,hint,unavailableText)
                            withContext(Dispatchers.Main){status=state;snapshot=current}
                        }
                    }
                }finally{
                    sockets.forEach{it.second.close()}
                    if(lock?.isHeld==true)lock.release()
                }
            }
        }catch(cancelled:CancellationException){throw cancelled}
        catch(_:Exception){error="UDP-Empfang nicht möglich. TEF Logger ganz schließen und WLAN prüfen.";active=false;snapshot=null}
    }
    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("TEF6686 · Live-Daten",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
            if(!hero||snapshot==null||showDetails)Text("Radio und Handy im selben WLAN oder Handy-Hotspot. StationList Client IP im Radio = IP des Handys. Automatische Erkennung über UDP 9100 und 9030. TEF Logger ganz schließen.",style=MaterialTheme.typography.bodySmall)
            if(!active){
                Button(onClick={error="";manualSource=null;active=true},modifier=Modifier.fillMaxWidth()){Text("TEF automatisch finden")}
                OutlinedTextField(ip,{ip=it.take(15)},label={Text("Radio-IP (optional)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                OutlinedButton(onClick={
                    val source=TefTelemetryParser.localIp(ip)
                    if(source==null)error="Bitte eine gültige private IPv4-Adresse eingeben."
                    else{error="";ip=source;prefs.edit().putString("ip",source).apply();manualSource=source;active=true}
                },modifier=Modifier.fillMaxWidth()){Text("Mit Radio-IP verbinden")}
            }else{
                Button(onClick={remote.disarm();remoteEnabled=false;if(status.source.isNotBlank())ip=status.source;active=false;snapshot=null},modifier=Modifier.fillMaxWidth()){Text("Live-Daten trennen")}
                if(status.source.isNotBlank())Text("TEF: "+status.source,fontWeight=FontWeight.Bold)
                else Text("Suche nach lokalem TEF …")
                val current=snapshot
                if(current!=null){
                    Text(String.format(Locale.GERMANY,"%.2f MHz",current.data.mhz),fontWeight=FontWeight.Bold,
                        style=if(hero)MaterialTheme.typography.headlineLarge else MaterialTheme.typography.bodyLarge,
                        color=if(hero)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    if(hero){
                        Text(current.data.ps.ifBlank{"Noch kein RDS-Sendername"},style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                        Text("PI: "+current.data.pi.ifBlank{"–"}+"  ·  "+(current.data.dbuv?.let{String.format(Locale.GERMANY,"%.1f dBµV",it)}?:"Pegel: –"))
                    }else Text(listOf("PI: "+current.data.pi.ifBlank{"–"},"PS: "+current.data.ps.ifBlank{"–"},current.data.dbuv?.let{"$it dBµV"}?:"Pegel: –").joinToString(" · "))
                    Text(if(current.port==9030)"StationList 9030 · Teilmeldungen; Werte am Radio vergleichen." else "Logger 9100",style=MaterialTheme.typography.bodySmall)
                    if(hero&&current.port==9100){
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            Text("TEF-Fernsteuerung",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f).padding(top=12.dp))
                            Switch(checked=remoteEnabled,onCheckedChange={enabled->
                                remoteEnabled=enabled
                                if(enabled){remote.armed.set(true);tuneInput=TefRemoteCommand.label(TefRemoteCommand.nearest(current.data.mhz));tuneMessage=""}
                                else{remote.disarm();tuneBusy=false;tuneMessage=""}
                            })
                        }
                        if(remoteEnabled){
                            Text("Nur dein erkanntes Radio im eigenen WLAN/Hotspot · UDP 9031. Direkte Abstimmung im UKW-Band; kein automatischer Suchlauf.",style=MaterialTheme.typography.bodySmall)
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                FilterChip(selected=step==5,onClick={step=5},label={Text("50 kHz")})
                                FilterChip(selected=step==10,onClick={step=10},label={Text("100 kHz")})
                            }
                            val here=TefRemoteCommand.nearest(current.data.mhz)
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                OutlinedButton(enabled=!tuneBusy&&TefRemoteCommand.payload(here-step)!=null,onClick={requestTune(here-step)},modifier=Modifier.weight(1f)){Text("− ${step*10} kHz")}
                                OutlinedButton(enabled=!tuneBusy&&TefRemoteCommand.payload(here+step)!=null,onClick={requestTune(here+step)},modifier=Modifier.weight(1f)){Text("＋ ${step*10} kHz")}
                            }
                            OutlinedTextField(tuneInput,{tuneInput=it.take(7)},label={Text("Frequenz MHz")},singleLine=true,
                                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
                            val target=TefRemoteCommand.parse(tuneInput)
                            Button(enabled=target!=null&&!tuneBusy,onClick={target?.let(::requestTune)},modifier=Modifier.fillMaxWidth()){Text("Frequenz einstellen")}
                            if(target==null)Text("87,50–107,99 MHz · Schritte von 10 kHz.",style=MaterialTheme.typography.bodySmall)
                            if(tuneMessage.isNotBlank())Text(tuneMessage,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.tertiary)
                        }else Text("Optional aktivieren, um das Radio abzustimmen.",style=MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick={
                        if(SystemClock.elapsedRealtime()-current.received<=6_000)onUse(current.data)
                    },modifier=Modifier.fillMaxWidth()){Text(actionLabel)}
                }else if(status.legacy>0)Text("StationList-Daten vorhanden. Bitte einmal den Sender am TEF wechseln und zurückschalten, damit die Frequenz neu gesendet wird.",style=MaterialTheme.typography.bodySmall)
                else Text("Warte auf frische Daten vom Radio.",style=MaterialTheme.typography.bodySmall)
                if(hero&&snapshot!=null)TextButton(onClick={showDetails=!showDetails}){Text(if(showDetails)"Verbindungsdetails ausblenden" else "Verbindungsdetails anzeigen")}
                if(!hero||showDetails||snapshot==null){
                    Text("${status.network} · 9100: ${status.modern} · 9030: ${status.legacy} · Unbekannt: ${status.rejected}",style=MaterialTheme.typography.bodySmall)
                    if(status.other>0)Text("Weitere IPs ignoriert: ${status.other} Pakete.",style=MaterialTheme.typography.bodySmall)
                    if(status.hint.isNotBlank())Text(status.hint,style=MaterialTheme.typography.bodySmall)
                    if(status.unavailable.isNotBlank())Text("Port belegt oder nicht verfügbar: ${status.unavailable}.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                }
            }
            if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            Text(if(hero)"Lokaler Empfang; Steuerung nur nach Aktivierung. Kein automatisches Speichern oder Hochladen. Beim Verlassen endet die Verbindung." else "Nur lokaler Empfang, keine Fernsteuerung, kein automatisches Speichern und kein Hochladen. Beim Verlassen endet die Verbindung.",style=MaterialTheme.typography.bodySmall)
        }
    }
}
