package de.kurzwellenfreunde.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.Socket
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

internal class GalaxyLocalError(message:String):Exception(message)
private data class GalaxyRoute(val network:Network?,val local:InetAddress?)

private fun sameGalaxySubnet(a:ByteArray,b:ByteArray,prefix:Int):Boolean{
    if(a.size!=4||b.size!=4||prefix !in 1..32||a.contentEquals(b))return false
    for(i in 0 until prefix){
        val mask=1 shl(7-i%8)
        if((a[i/8].toInt() and mask)!=(b[i/8].toInt() and mask))return false
    }
    return true
}
private fun galaxyRoute(context:Context,ip:String):GalaxyRoute?{
    if(TefTelemetryParser.localIp(ip)!=ip)return null
    val target=InetAddress.getByName(ip)
    val cm=context.getSystemService(ConnectivityManager::class.java)?:return null
    cm.allNetworks.forEach{network->
        val caps=cm.getNetworkCapabilities(network)
        if(caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)==true){
            val link=cm.getLinkProperties(network)?.linkAddresses?.firstOrNull{sameGalaxySubnet(it.address.address,target.address,it.prefixLength)}
            if(link!=null)return GalaxyRoute(network,link.address)
        }
    }
    // A Samsung hotspot is generally not represented by a client WIFI Network.
    // Bind only a matching local LAN adapter, never a mobile-data or VPN interface.
    val interfaces=NetworkInterface.getNetworkInterfaces()?:return null
    for(iface in java.util.Collections.list(interfaces)){
        val name=iface.name.lowercase(Locale.ROOT)
        if(!iface.isUp||iface.isLoopback||!(name.startsWith("wlan")||name.startsWith("swlan")||name.startsWith("ap")||
                name.startsWith("softap")||name.startsWith("eth")||name.startsWith("rndis")||name.startsWith("wifi")))continue
        val link=iface.interfaceAddresses.firstOrNull{sameGalaxySubnet(it.address.address,target.address,it.networkPrefixLength.toInt())}
        if(link!=null)return GalaxyRoute(null,link.address)
    }
    return null
}

@Suppress("DEPRECATION")
internal suspend fun discoverGalaxy(context:Context):String?=withTimeoutOrNull(8_000){
    suspendCancellableCoroutine{continuation->
        val manager=context.getSystemService(NsdManager::class.java)
        if(manager==null){continuation.resume(null);return@suspendCancellableCoroutine}
        val wifi=context.applicationContext.getSystemService(WifiManager::class.java)
        val lock=runCatching{wifi?.createMulticastLock("Kurzwellenfreunde:Galaxy")?.apply{setReferenceCounted(false);acquire()}}.getOrNull()
        val finished=AtomicBoolean(false);val resolving=AtomicBoolean(false)
        lateinit var listener:NsdManager.DiscoveryListener
        fun close(){
            runCatching{manager.stopServiceDiscovery(listener)}
            runCatching{if(lock?.isHeld==true)lock.release()}
        }
        fun complete(ip:String?){
            if(finished.compareAndSet(false,true)){
                close()
                if(continuation.isActive)continuation.resume(ip)
            }
        }
        listener=object:NsdManager.DiscoveryListener{
            override fun onDiscoveryStarted(type:String){}
            override fun onDiscoveryStopped(type:String){}
            override fun onStartDiscoveryFailed(type:String,error:Int){complete(null)}
            override fun onStopDiscoveryFailed(type:String,error:Int){complete(null)}
            override fun onServiceLost(service:NsdServiceInfo){}
            override fun onServiceFound(service:NsdServiceInfo){
                val name=service.serviceName.lowercase(Locale.ROOT)
                // Only the specific HTTP service published by Galaxy OS, not arbitrary devices.
                if(finished.get()||!Regex("galaxy[- ]?os(?: \\([0-9]+\\))?").matches(name)||!resolving.compareAndSet(false,true))return
                runCatching{manager.resolveService(service,object:NsdManager.ResolveListener{
                    override fun onResolveFailed(serviceInfo:NsdServiceInfo,errorCode:Int){resolving.set(false)}
                    override fun onServiceResolved(serviceInfo:NsdServiceInfo){
                        val ip=serviceInfo.host?.hostAddress.orEmpty()
                        if(serviceInfo.port==80&&TefTelemetryParser.localIp(ip)==ip&&runCatching{galaxyRoute(context,ip)}.getOrNull()!=null)complete(ip)
                        else resolving.set(false)
                    }
                })}.onFailure{resolving.set(false)}
            }
        }
        continuation.invokeOnCancellation{if(finished.compareAndSet(false,true))close()}
        if(continuation.isActive)runCatching{manager.discoverServices("_http._tcp.",NsdManager.PROTOCOL_DNS_SD,listener)}.onFailure{complete(null)}
    }
}

internal class GalaxyLocalClient(private val context:Context,private val ip:String,private val user:String,private val password:String){
    private val mutex=Mutex()
    private var authenticated=false
    private var verified=false
    private fun request(path:String,body:String?=null,sendCredentials:Boolean=false):GalaxyHttpResponse{
        // Only fixed documented endpoints, private IPv4 and directly connected LAN.
        val readOnly=setOf("/","/rds.json","/radio/tune-status.json","/memories.json","/spectrum.json","/all-spectrum.json")
        val writeOnly=setOf("/radio/tune","/radio/step","/radio/volume","/spectrum/start","/all-spectrum/start")
        require(path in readOnly||path in writeOnly)
        require((body==null)==(path in readOnly))
        val route=galaxyRoute(context,ip)?:throw GalaxyLocalError("Keine direkte WLAN-/Hotspot-Verbindung zum ATS Mini.")
        val socket=route.network?.socketFactory?.createSocket()?:Socket(Proxy.NO_PROXY)
        socket.use{sock->
            if(route.network==null)sock.bind(InetSocketAddress(route.local,0))
            sock.connect(InetSocketAddress(InetAddress.getByName(ip),80),1800)
            sock.soTimeout=2500
            val form=body?.toByteArray(Charsets.US_ASCII)
            val headers=buildString{
                append(if(form==null)"GET" else "POST")
                append(" $path HTTP/1.0\r\nHost: $ip\r\nConnection: close\r\n")
                append(if(path=="/")"Accept: text/html\r\n" else "Accept: application/json\r\n")
                append("Cache-Control: no-store\r\n")
                if(sendCredentials){
                    val token=Base64.encodeToString("$user:$password".toByteArray(Charsets.UTF_8),Base64.NO_WRAP)
                    append("Authorization: Basic $token\r\n")
                }
                if(form!=null)append("Content-Type: application/x-www-form-urlencoded\r\nContent-Length: ${form.size}\r\n")
                append("\r\n")
            }
            sock.getOutputStream().apply{write(headers.toByteArray(Charsets.US_ASCII));if(form!=null)write(form);flush()}
            return GalaxyHttpWire.read(sock.getInputStream().buffered(),if(path=="/")160_000 else 16_384)
        }
    }
    private fun get(path:String):JSONObject{
        var response=request(path,sendCredentials=authenticated)
        if(response.code==401){
            val realm=response.headers["www-authenticate"].orEmpty()
            if(!realm.contains("Basic",ignoreCase=true)||!realm.contains("Galaxy OS",ignoreCase=true))
                throw GalaxyLocalError("Keine bestätigte Galaxy-OS-Anmeldung.")
            if(authenticated||user.isBlank()||password.isBlank()){
                authenticated=false;throw GalaxyLocalError("Galaxy OS verlangt die Web-Anmeldung. Zugangsdaten prüfen.")
            }
            // Only after a matching challenge, never to an arbitrary or redirected address.
            response=request(path,sendCredentials=true)
            if(response.code==200)authenticated=true
        }
        if(response.code!=200)throw GalaxyLocalError("Galaxy OS antwortet mit HTTP ${response.code}.")
        return JSONObject(response.body)
    }
    private fun state():GalaxyRadioState{
        val j=get("/rds.json")
        val mode=GalaxyMode.fromWire(j.getInt("actual_mode"))?:error("Unbekannter Modus")
        val hz=j.getLong("actual_hz")
        val volume=j.getInt("volume")
        require(hz in 99_000L..108_100_000L&&volume in 0..63)
        fun text(key:String,max:Int)=j.getString(key).filterNot{it.isISOControl()}.take(max)
        return GalaxyRadioState(hz,mode,text("station",120),text("text",256),text("pty",40),text("band",40),
            j.getBoolean("stereo"),j.getInt("rssi"),j.getInt("snr"),volume)
    }
    suspend fun readState():GalaxyRadioState=mutex.withLock{
        withContext(Dispatchers.IO){
            val live=state()
            if(!verified){
                val status=get("/radio/tune-status.json")
                require(status.has("request_id")&&status.has("completed_id")&&status.has("result")&&
                    status.has("actual_hz")&&status.has("actual_mode")&&status.has("phase"))
                verified=true
            }
            live
        }
    }
    suspend fun control(command:GalaxyCommand,allowed:()->Boolean):GalaxyRadioState=mutex.withLock{
        withContext(Dispatchers.IO){
            if(!verified||!allowed()||!isActive)throw GalaxyLocalError("Fernsteuerung nicht freigegeben.")
            val response=request(command.path,command.body(),authenticated)
            if(response.code!=202){
                if(response.code==409)throw GalaxyLocalError("ATS Mini beschäftigt. Bitte am Radio prüfen.")
                if(response.code==422)throw GalaxyLocalError("Frequenz oder Befehl für den aktuellen Empfängerbereich ungültig.")
                throw GalaxyLocalError("Radio-Befehl nicht angenommen (HTTP ${response.code}).")
            }
            val id=JSONObject(response.body).getLong("request_id")
            require(id in 1L..4_294_967_295L)
            val until=SystemClock.elapsedRealtime()+18_000L
            while(SystemClock.elapsedRealtime()<until&&isActive&&allowed()){
                delay(400)
                val status=get("/radio/tune-status.json")
                if(status.getLong("completed_id")==id){
                    if(status.getInt("result")!=1)throw GalaxyLocalError("ATS Mini meldet fehlgeschlagenen Befehl.")
                    val live=state()
                    if(command is GalaxyCommand.Tune&&(live.hz!=command.hz||live.mode!=command.mode))
                        throw GalaxyLocalError("Radio meldet eine andere Frequenz bzw. Betriebsart.")
                    if(command is GalaxyCommand.Volume&&live.volume!=command.value)
                        throw GalaxyLocalError("Radio meldet eine andere Lautstärke.")
                    return@withContext live
                }
                if(status.getLong("request_id")!=id)throw GalaxyLocalError("Ein anderer Radio-Befehl ist aktiv. Keine Wiederholung.")
            }
            throw GalaxyLocalError("Keine Bestätigung vom ATS Mini. Nicht erneut gesendet.")
        }
    }
    suspend fun memories():List<GalaxyMemory> = mutex.withLock{
        withContext(Dispatchers.IO){
            if(!verified)throw GalaxyLocalError("Galaxy OS nicht verbunden.")
            val rows=get("/memories.json").getJSONArray("memories")
            require(rows.length()<=99)
            val result=mutableListOf<GalaxyMemory>()
            for(i in 0 until rows.length()){
                val row=rows.getJSONObject(i)
                val mode=runCatching{GalaxyMode.valueOf(row.getString("mode"))}.getOrNull()?:continue
                val hz=row.getLong("freq");val slot=row.getInt("slot")
                val name=row.getString("name").filterNot{it.isISOControl()}.trim().take(120)
                if(slot in 0..98&&name.isNotBlank()&&GalaxyControlMath.valid(hz,mode))result+=GalaxyMemory(slot,name,hz,mode)
            }
            result.distinctBy{it.slot}
        }
    }
    suspend fun deviceInfo():GalaxyDeviceInfo = mutex.withLock{
        withContext(Dispatchers.IO){
            if(!verified)throw GalaxyLocalError("Galaxy OS nicht verbunden.")
            val response=request("/",sendCredentials=authenticated)
            if(response.code!=200)throw GalaxyLocalError("Geräteinfos nicht verfügbar (HTTP ${response.code}).")
            GalaxyDeviceInfoParser.parse(response.body)?:throw GalaxyLocalError("Geräteinfos nicht erkannt.")
        }
    }
    suspend fun sweep(spec:GalaxySweepSpec,allowed:()->Boolean,onProgress:(Int)->Unit):Pair<GalaxySweepResult,GalaxyRadioState> = mutex.withLock{
        withContext(Dispatchers.IO){
            if(!verified||!allowed()||!isActive)throw GalaxyLocalError("Fernsteuerung nicht freigegeben.")
            val response=request(spec.startPath,spec.form(),authenticated)
            if(response.code!=202){
                if(response.code==409)throw GalaxyLocalError("ATS Mini beschäftigt.")
                if(response.code==422)throw GalaxyLocalError("Scanbereich für das Gerät ungültig.")
                throw GalaxyLocalError("Scan nicht angenommen (HTTP ${response.code}).")
            }
            // Existing firmware restores the receiver after a finite scan; there is no remote cancel endpoint.
            for(second in 1..210){
                if(!isActive||!allowed())throw GalaxyLocalError("Scan-Anzeige beendet. Der ATS Mini kann den Bereich weiter messen.")
                delay(1_000)
                val data=get(spec.resultPath)
                withContext(Dispatchers.Main){onProgress(second)}
                if(!data.getBoolean("ready"))continue
                require(data.getBoolean("fm")==spec.fm&&data.getString("mode")==spec.mode.name)
                val rows=data.getJSONArray("samples")
                require(rows.length()<=spec.count)
                val samples=ArrayList<GalaxySpectrumPoint>(rows.length())
                for(i in 0 until rows.length()){
                    val row=rows.getJSONObject(i)
                    val hz=row.getLong("f")*(if(spec.fm)10_000L else 1000L)
                    val r=row.getInt("r");val snr=row.getInt("s")
                    require(spec.accepts(hz)&&r in 0..254&&snr in 0..255)
                    samples+=GalaxySpectrumPoint(hz,r,snr)
                }
                require(samples.map{it.hz}.distinct().size==samples.size)
                return@withContext GalaxySweepResult(spec,samples.sortedBy{it.hz}) to state()
            }
            throw GalaxyLocalError("Keine Scan-Bestätigung. Gerät prüfen.")
        }
    }

}
