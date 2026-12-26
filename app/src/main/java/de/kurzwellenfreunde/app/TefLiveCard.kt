package de.kurzwellenfreunde.app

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
import java.net.SocketTimeoutException
import java.util.Locale

private data class FreshTef(val data:TefTelemetry,val received:Long)

@Composable
internal fun TefLiveCard(onUse:(TefTelemetry)->Unit){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("tef_live",android.content.Context.MODE_PRIVATE)}
    var ip by rememberSaveable{mutableStateOf(prefs.getString("ip","").orEmpty())}
    var active by remember{mutableStateOf(false)}
    var snapshot by remember{mutableStateOf<FreshTef?>(null)}
    var error by remember{mutableStateOf("")}
    val owner=context as? LifecycleOwner
    DisposableEffect(owner){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP){active=false;snapshot=null}}
        owner?.lifecycle?.addObserver(observer)
        onDispose{owner?.lifecycle?.removeObserver(observer)}
    }
    LaunchedEffect(active){
        if(!active)return@LaunchedEffect
        val source=TefTelemetryParser.localIp(ip)?:return@LaunchedEffect
        try{
            withContext(Dispatchers.IO){
                DatagramSocket(9100).use{socket->
                    socket.soTimeout=750
                    val buffer=ByteArray(4097)
                    var last=0L
                    while(isActive){
                        val packet=DatagramPacket(buffer,buffer.size)
                        try{socket.receive(packet)}catch(_:SocketTimeoutException){continue}
                        if(packet.address.hostAddress!=source||packet.length>4096)continue
                        val data=TefTelemetryParser.parse(String(buffer,0,packet.length,Charsets.UTF_8))?:continue
                        val now=SystemClock.elapsedRealtime()
                        if(now-last<250)continue
                        last=now
                        withContext(Dispatchers.Main){snapshot=FreshTef(data,now)}
                    }
                }
            }
        }catch(cancelled:CancellationException){throw cancelled}
        catch(_:Exception){error="UDP-Empfang nicht möglich. TEF Logger schließen und WLAN prüfen.";active=false;snapshot=null}
    }
    LaunchedEffect(snapshot){
        val current=snapshot?:return@LaunchedEffect
        delay(10_000)
        if(snapshot==current)snapshot=null
    }
    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("TEF6686 · Live-Daten",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
            Text("Radio und Handy im selben WLAN. Im TEF die StationList-/UDP-Ausgabe aktivieren. IP des Radios eingeben; Port 9100. TEF Logger währenddessen schließen.",style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(ip,{ip=it.take(15)},enabled=!active,label={Text("Lokale TEF-IP")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Button(onClick={
                if(active){active=false;snapshot=null}
                else{
                    error="";snapshot=null
                    val source=TefTelemetryParser.localIp(ip)
                    if(source==null)error="Bitte eine gültige private IPv4-Adresse eingeben."
                    else{ip=source;prefs.edit().putString("ip",source).apply();active=true}
                }
            },modifier=Modifier.fillMaxWidth()){Text(if(active)"Live-Daten trennen" else "Live-Daten empfangen")}
            val current=snapshot
            if(active&&current!=null){
                Text(String.format(Locale.GERMANY,"%.2f MHz",current.data.mhz),fontWeight=FontWeight.Bold)
                Text(listOf("PI: "+current.data.pi.ifBlank{"–"},"PS: "+current.data.ps.ifBlank{"–"},current.data.dbuv?.let{"$it dBµV"}?:"Pegel: –").joinToString(" · "))
                OutlinedButton(onClick={
                    if(SystemClock.elapsedRealtime()-current.received<=10_000)onUse(current.data)
                },modifier=Modifier.fillMaxWidth()){Text("Live-Daten in Entwurf übernehmen")}
            }else if(active)Text("Warte auf frische Daten vom gewählten Radio.",style=MaterialTheme.typography.bodySmall)
            if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            Text("Nur lokaler Empfang, keine Fernsteuerung, kein automatisches Speichern und kein Hochladen. Beim Verlassen endet die Verbindung.",style=MaterialTheme.typography.bodySmall)
        }
    }
}
