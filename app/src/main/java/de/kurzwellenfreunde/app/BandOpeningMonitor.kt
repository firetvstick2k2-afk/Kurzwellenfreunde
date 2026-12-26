package de.kurzwellenfreunde.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class OpeningStatus { UNKNOWN, POOR, FAIR, GOOD }
private data class OpeningBand(val name:String,val type:String,val min:Int,val max:Int,val meters:Int=0)
internal data class OpeningRow(val day:OpeningStatus=OpeningStatus.UNKNOWN,val night:OpeningStatus=OpeningStatus.UNKNOWN)
internal data class OpeningSnapshot(
    val rows:List<OpeningRow> = List(29){OpeningRow()}, val updated:String="", val valid:Boolean=false,
    val stale:Boolean=true, val fetching:Boolean=false, val failed:Boolean=false, val message:String="Warte auf Netzwerk"
)

private val openingBands = listOf(
    OpeningBand("LW Band","LF ~",100,495), OpeningBand("MW1 Band","MF ~",100,1800),
    OpeningBand("MW2 Band","MF ~",495,1701), OpeningBand("MW3 Band","MF ~",1700,3500),
    OpeningBand("160m Band","AFU",1800,2000,160), OpeningBand("90m Band","SWL ~",3200,3400),
    OpeningBand("80m Band","AFU",3500,4000,80), OpeningBand("75m Band","SWL ~",3900,4000),
    OpeningBand("60m Band","AFU",4700,5100,60), OpeningBand("49m Band","SWL ~",5900,6200),
    OpeningBand("40m Band","AFU",7000,7300,40), OpeningBand("41m Band","SWL ~",7200,7500),
    OpeningBand("31m Band","SWL ~",9400,9900), OpeningBand("30m Band","AFU",10000,10200,30),
    OpeningBand("25m Band","SWL ~",11600,12100), OpeningBand("22m Band","SWL ~",13500,13900),
    OpeningBand("20m Band","AFU",14000,14400,20), OpeningBand("19m Band","SWL ~",15100,15900),
    OpeningBand("17m Band","AFU",18000,18200,17), OpeningBand("16m Band","SWL ~",17400,18100),
    OpeningBand("15m Band (BC)","SWL ~",18900,19100), OpeningBand("15m Band (AFU)","AFU",21000,21500,15),
    OpeningBand("13m Band","SWL ~",21500,21900), OpeningBand("12m Band","AFU",24800,25000,12),
    OpeningBand("11m Band","CB ~",25600,26100), OpeningBand("10m Band","AFU",28000,29700,10),
    OpeningBand("2m Band","VHF",144000,146000), OpeningBand("70cm Band","UHF",430000,440000),
    OpeningBand("UKW / FM","DX",87500,108000)
)

internal class BandOpeningRepository(context:Context) {
    private val prefs=context.getSharedPreferences("hf_bandmonitor_cache",Context.MODE_PRIVATE)
    private val worker=Executors.newSingleThreadExecutor()
    private val main=Handler(Looper.getMainLooper())
    var state by mutableStateOf(readCache()); private set
    @Volatile private var offlineMode = false
    private var running = false

    fun refresh(offline:Boolean, force:Boolean = true) {
        offlineMode = offline
        if(offline){state=readCache().copy(message="Offline-Modus · gespeicherter Stand");return}
        if(running)return
        val cached = readCache()
        val last = prefs.getLong("fetched_at", 0L).takeIf { it > 0 }?.let { Instant.ofEpochSecond(it) }
        if(!force && cached.valid && RefreshAge.isFresh(last, Instant.now(), 900)) {
            state = cached
            return
        }
        running = true
        state=cached.copy(fetching=true,failed=false,message="Lade HF-Banddaten …")
        worker.execute {
            try {
                val result=loadOnline()
                prefs.edit().putString("snapshot",encode(result)).putLong("fetched_at", Instant.now().epochSecond).apply()
                main.post{running=false; state=if(offlineMode)readCache().copy(message="Offline-Modus · gespeicherter Stand") else result}
            } catch(e:Exception) {
                val detail=e.message?.take(180) ?: e.javaClass.simpleName
                main.post{running=false; state=readCache().copy(failed=!offlineMode,message=if(offlineMode)"Offline-Modus · gespeicherter Stand" else "Fehler: $detail · gespeicherte Daten bleiben erhalten")}
            }
        }
    }
    fun close(){worker.shutdown()}

    private fun readCache():OpeningSnapshot {
        return try {
            val raw = prefs.getString("snapshot", null) ?: return OpeningSnapshot()
            val j=JSONObject(raw)
            val a=j.getJSONArray("rows")
            val updated = j.optString("updated")
            val time = runCatching { OffsetDateTime.parse(updated).toInstant() }.getOrNull()
            if (!RefreshAge.isFresh(time, Instant.now(), 86400)) return OpeningSnapshot(message="Gespeicherte HF-Daten zu alt.")
            OpeningSnapshot(List(29){i->val r=a.getJSONObject(i);OpeningRow(status(r.optString("day")),status(r.optString("night")))},
                updated,j.optBoolean("valid"),!RefreshAge.isFresh(time, Instant.now(), 7200),false,false,"Gespeicherter Datenstand")
        } catch(e:Exception){OpeningSnapshot()}
    }

    private fun encode(s:OpeningSnapshot):String {
        val a=JSONArray()
        s.rows.forEach{a.put(JSONObject().put("day",it.day.name).put("night",it.night.name))}
        return JSONObject().put("rows",a).put("updated",s.updated).put("valid",s.valid).toString()
    }

    private fun loadOnline():OpeningSnapshot {
        val data=JSONObject(get("https://www.mapforham.com/hf-propagation/data/solar.json",16384))
        val updated=data.optString("updated")
        val instant=OffsetDateTime.parse(updated).toInstant()
        val age=Instant.now().epochSecond-instant.epochSecond
        require(age in -300..86400){"Solar feed is stale"}
        val rows=MutableList(29){OpeningRow()}
        val details=data.optJSONArray("bands_detail")?:throw IllegalStateException("Missing band details")
        var matched=0
        openingBands.forEachIndexed{i,b->
            if(b.meters==0)return@forEachIndexed
            for(n in 0 until details.length()){
                val item=details.optJSONObject(n)?:continue
                if(item.optInt("band_m")==b.meters){
                    rows[i]=OpeningRow(status(item.optString("day")),status(item.optString("night")))
                    if(rows[i].day!=OpeningStatus.UNKNOWN||rows[i].night!=OpeningStatus.UNKNOWN)matched++
                    break
                }
            }
        }
        val groups=data.optJSONArray("bands")?:JSONArray()
        fun group(name:String,day:Boolean):OpeningStatus {
            for(i in 0 until groups.length()){
                val x=groups.optJSONObject(i)?:continue
                if(x.optString("name")==name)return status(x.optString(if(day)"day" else "night"))
            }
            return OpeningStatus.UNKNOWN
        }
        fun estimate(row:Int,name:String){rows[row]=OpeningRow(group(name,true),group(name,false))}
        listOf(5,7,9,11).forEach{estimate(it,"80m-40m")}
        listOf(12,14,15).forEach{estimate(it,"30m-20m")}
        listOf(17,19,20).forEach{estimate(it,"17m-15m")}
        estimate(22,"12m-10m")
        fun between(a:OpeningStatus,b:OpeningStatus)=when{
            a==OpeningStatus.UNKNOWN||b==OpeningStatus.UNKNOWN->OpeningStatus.UNKNOWN
            a==b->a
            else->OpeningStatus.FAIR
        }
        rows[24]=OpeningRow(between(rows[25].day,rows[23].day),between(rows[25].night,rows[23].night))
        require(matched>0){"No rated HF bands"}
        if (!offlineMode) updateWspr(rows)
        return OpeningSnapshot(rows,updated,true,age>=7200,false,false,"Daten aktuell")
    }

    private fun updateWspr(rows:MutableList<OpeningRow>){
        val url="https://db1.wspr.live/?query=SELECT+band%2Ccount%28%29+AS+spots%2CuniqExact%28rx_sign%29+AS+receivers%2Cmax%28distance%29+AS+max_km+FROM+wspr.rx+WHERE+time+%3E+now%28%29+-+INTERVAL+6+HOUR+AND+band+IN+%28-1%2C0%29+AND+rx_lat+BETWEEN+35+AND+72+AND+rx_lon+BETWEEN+-15+AND+35+GROUP+BY+band+FORMAT+JSON"
        try{
            val a=JSONObject(get(url,8192)).optJSONArray("data")?:return
            for(i in 0 until a.length()){
                val x=a.optJSONObject(i)?:continue
                val s=if(x.optInt("spots")>0){if(x.optInt("receivers")>=3&&x.optInt("max_km")>=500)OpeningStatus.GOOD else OpeningStatus.FAIR}else OpeningStatus.UNKNOWN
                when(x.optInt("band")){-1->rows[0]=OpeningRow(s,s);0->for(n in 1..3)rows[n]=OpeningRow(s,s)}
            }
        }catch(e:Exception){}
    }

    private fun get(address:String,max:Int):String{
        val c=URL(address).openConnection() as HttpURLConnection
        c.connectTimeout=8000;c.readTimeout=10000;c.setRequestProperty("Accept","application/json");c.setRequestProperty("User-Agent","ATS-Mini-OS/1.0 (+https://github.com/firetvstick2k2-afk/Mini_OS)");c.setRequestProperty("Connection","close")
        try{
            require(c.responseCode==200){"HTTP ${c.responseCode}"}
            val bytes=c.inputStream.use{it.readBytes()}
            require(bytes.size<=max){"Response too large"}
            return bytes.toString(Charsets.UTF_8)
        }finally{c.disconnect()}
    }
    private fun status(v:String)=when(v){"Good","GOOD"->OpeningStatus.GOOD;"Fair","FAIR"->OpeningStatus.FAIR;"Poor","POOR"->OpeningStatus.POOR;else->OpeningStatus.UNKNOWN}
}

@Composable
internal fun BandOpeningMonitorScreen(offlineMode:Boolean, repo:BandOpeningRepository){
    var page by remember{mutableIntStateOf(0)}
    val s=repo.state
    val isVhfPage = page >= 13
    LaunchedEffect(offlineMode){repo.refresh(offlineMode, force=false)}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        if (isVhfPage) {
            VhfDxPanel(page == 14, offlineMode)
        } else {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Column{Text("HF BANDMONITOR",fontSize=23.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary);Text("Ausbreitung · Tag und Nacht",style=MaterialTheme.typography.bodySmall)}
            OutlinedButton(onClick={repo.refresh(offlineMode)},enabled=!s.fetching&&!offlineMode){Icon(Icons.Filled.Refresh,contentDescription="Aktualisieren")}
        }
        if(!s.valid){
            Card{Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
                if(s.fetching)CircularProgressIndicator()
                Text(if(s.fetching)"Lade HF-Banddaten …" else if(s.failed)"HF-Daten nicht aktualisiert" else s.message,fontWeight=FontWeight.Bold)
                Text(s.message,style=MaterialTheme.typography.bodySmall)
                if(!offlineMode)Button(onClick={repo.refresh(false)}){Text("Erneut versuchen")}
            }}
        }else{
            for(index in (page*2)..(page*2+1)){
                if(index !in openingBands.indices)continue
                val b=openingBands[index];val r=s.rows[index]
                val overall=listOf(r.day,r.night).filter{it!=OpeningStatus.UNKNOWN}.minByOrNull{it.ordinal}?:OpeningStatus.UNKNOWN
                val tint=when(overall){OpeningStatus.GOOD->Color(0xFF39B86B);OpeningStatus.FAIR->Color(0xFFFFC84A);OpeningStatus.POOR->Color(0xFFE45B5B);else->Color(0xFF8A9298)}
                Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
                    Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        Canvas(Modifier.size(22.dp)){drawCircle(tint)}
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Text(b.name,fontWeight=FontWeight.Bold,fontSize=17.sp)
                            Text(if(b.min>=1000)"%.3f – %.3f MHz".format(b.min/1000.0,b.max/1000.0) else "${b.min} – ${b.max} kHz",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                            Text("Tag: ${label(r.day)}   Nacht: ${label(r.night)}",style=MaterialTheme.typography.labelSmall)
                        }
                        Text(b.type,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.65f))
                    }
                }
            }
        }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            OutlinedButton(onClick={page=(page-1+15)%15}){Text("Zurück")}
            Text("${page+1} / 15",fontWeight=FontWeight.Bold)
            Button(onClick={page=(page+1)%15}){Text("Weiter")}
        }
        if (!isVhfPage) {
            Text((if(offlineMode)"Offline · gespeicherter Stand" else if(s.stale)"Daten möglicherweise veraltet" else s.message) + s.updated.takeIf { it.isNotBlank() }?.let { " · Quelle: $it" }.orEmpty(),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.65f))
            Text("~ kennzeichnet abgeleitete Bandwerte, keine direkte Messung.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.65f))
        }
    }
}
private fun label(s:OpeningStatus)=when(s){OpeningStatus.GOOD->"Gut";OpeningStatus.FAIR->"Mittel";OpeningStatus.POOR->"Schwach";OpeningStatus.UNKNOWN->"Keine Daten"}
