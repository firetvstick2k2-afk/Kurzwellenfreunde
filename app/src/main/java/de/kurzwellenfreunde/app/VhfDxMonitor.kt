package de.kurzwellenfreunde.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.*

internal enum class DxPotential { UNKNOWN, NORMAL, ELEVATED, HIGH }
internal data class DxRegion(val latitude: Int, val longitude: Int) {
    val key get() = "$latitude,$longitude"
}
internal data class AtmosphericLevel(val height: Double, val pressure: Double, val tempC: Double, val humidity: Double)
internal data class TropoEstimate(val gradient: Double, val potential: DxPotential)
internal data class TropoForecast(val now: TropoEstimate?, val next12h: TropoEstimate?)
internal data class WsprSummary(val spots: Int, val receivers: Int, val transmitters: Int, val maxKm: Int)
internal data class EsSummary(val maxMufMHz: Double?, val stationCount: Int, val local: Boolean)
internal data class DxSource<T>(val data: T?, val time: Instant? = null, val note: String = "")
internal data class DxSnapshot(
    val wspr: DxSource<Map<Int, WsprSummary>> = DxSource(null),
    val es: DxSource<EsSummary> = DxSource(null),
    val tropo: DxSource<TropoForecast> = DxSource(null)
)

internal object VhfDxMath {
    fun region(lat: Double?, lon: Double?): DxRegion? {
        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite() ||
            lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return DxRegion(lat.roundToInt().coerceIn(-89, 89), lon.roundToInt())
    }

    // ITU-R P.453: dry-air pressure and water vapour pressure in hPa, T in kelvin.
    fun refractivity(level: AtmosphericLevel): Double? {
        if (!level.height.isFinite() || level.pressure !in 100.0..1100.0 ||
            level.tempC !in -80.0..60.0 || level.humidity !in 0.0..100.0) return null
        val t = level.tempC + 273.15
        val e = level.humidity / 100.0 * 6.112 * exp(17.62 * level.tempC / (243.12 + level.tempC))
        if (e >= level.pressure) return null
        return 77.6 * (level.pressure - e) / t + 72.0 * e / t + 375000.0 * e / (t * t)
    }

    fun classify(gradient: Double): DxPotential = when {
        !gradient.isFinite() -> DxPotential.UNKNOWN
        gradient < -157.0 -> DxPotential.HIGH
        gradient < -79.0 -> DxPotential.ELEVATED
        else -> DxPotential.NORMAL
    }

    fun estimate(levels: List<AtmosphericLevel>, ground: Double): TropoEstimate? {
        if (!ground.isFinite()) return null
        val valid = levels.mapNotNull { level ->
            refractivity(level)?.let { n -> (level.height to n) }
        }.filter { (height, _) -> height >= ground && height <= ground + 1500.0 }.sortedBy { it.first }
        val gradients = valid.zipWithNext().mapNotNull { (a, b) ->
            val delta = b.first - a.first
            if (delta in 30.0..600.0) (b.second - a.second) * 1000.0 / delta else null
        }
        val strongest = gradients.minOrNull() ?: return null
        return TropoEstimate(strongest, classify(strongest))
    }

    fun esPotential(muf: Double?, band: Int): DxPotential {
        if (muf == null || !muf.isFinite()) return DxPotential.UNKNOWN
        return when (band) {
            88 -> when {
                muf >= 108.0 -> DxPotential.HIGH
                muf >= 87.5 -> DxPotential.ELEVATED
                else -> DxPotential.NORMAL
            }
            144 -> if (muf >= 144.0) DxPotential.HIGH else DxPotential.NORMAL
            else -> DxPotential.UNKNOWN // No extrapolation to 432 MHz.
        }
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val a = Math.toRadians(lat2 - lat1)
        val b = Math.toRadians(lon2 - lon1)
        val h = sin(a / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(b / 2).pow(2)
        return 6371.0 * 2.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}

internal class VhfDxRepository(context: Context) {
    companion object { private val refreshLock = Mutex() }
    private val cache = context.getSharedPreferences("vhf_dx_cache", Context.MODE_PRIVATE)
    private val settings = context.getSharedPreferences("kurzwellenfreunde_settings", Context.MODE_PRIVATE)
    fun region(): DxRegion? = VhfDxMath.region(
        settings.getString("location_latitude", null)?.toDoubleOrNull(),
        settings.getString("location_longitude", null)?.toDoubleOrNull()
    )
    fun enabled() = settings.getBoolean("vhf_tropo_enabled", false)
    fun setEnabled(enabled: Boolean) {
        settings.edit().putBoolean("vhf_tropo_enabled", enabled).apply()
        if (!enabled) cache.edit().remove("weather_body").remove("weather_at").remove("weather_region").apply()
    }

    suspend fun refresh(offline: Boolean, region: DxRegion?, weatherEnabled: Boolean, force: Boolean = false, includeWspr: Boolean = true): DxSnapshot = withContext(Dispatchers.IO) {
        refreshLock.withLock {
        val now = Instant.now()
        val cacheOnly = offline || settings.getBoolean("offline_mode", false)
        val sql = "SELECT band,count() AS spots,uniqExact(rx_sign) AS receivers,uniqExact(tx_sign) AS transmitters,max(distance) AS max_km " +
            "FROM wspr.rx WHERE time > now() - INTERVAL 6 HOUR AND time <= now() AND band IN (144,432) " +
            "AND rx_lat BETWEEN 35 AND 72 AND rx_lon BETWEEN -15 AND 35 AND tx_lat BETWEEN 35 AND 72 AND tx_lon BETWEEN -15 AND 35 " +
            "AND distance BETWEEN 100 AND 2500 GROUP BY band FORMAT JSON"
        val wspr = if (!includeWspr) DxSource<Map<Int, WsprSummary>>(null) else source("wspr", "https://db1.wspr.live/?query=" + URLEncoder.encode(sql, "UTF-8"),
            cacheOnly, now, if (force) 0 else 300, 3600, null) { raw -> parseWspr(raw) }
        currentCoroutineContext().ensureActive()
        val es = source("es", "https://prop.kc2g.com/api/stations.json?maxage=3600",
            cacheOnly || settings.getBoolean("offline_mode", false), now, if (force) 0 else 300, 3600, null) { raw -> parseEs(raw, now, region) }
        currentCoroutineContext().ensureActive()
        val tropo = if (!weatherEnabled || !enabled()) DxSource<TropoForecast>(null, note = "Regionale Wetterprognose ausgeschaltet.")
            else if (region == null) DxSource<TropoForecast>(null, note = "Zuerst QTH unter Mehr → Standort speichern.")
            else {
                val variables = listOf("temperature_2m","relative_humidity_2m","surface_pressure") +
                    listOf(1000,975,950,925,900,850).flatMap { p ->
                        listOf("temperature_${p}hPa","relative_humidity_${p}hPa","geopotential_height_${p}hPa")
                    }
                val url = "https://api.open-meteo.com/v1/forecast?latitude=${region.latitude}&longitude=${region.longitude}" +
                    "&hourly=${variables.joinToString(",")}&forecast_days=2&timezone=GMT"
                source("weather", url, cacheOnly || settings.getBoolean("offline_mode", false), now, if (force) 0 else 3600, 21600, region.key) { raw -> parseTropo(raw, now) }
            }
        DxSnapshot(wspr, es, tropo)
        }
    }

    private fun <T> source(key: String, url: String, offline: Boolean, now: Instant,
                           minAge: Long, maxAge: Long, region: String?, parse: (String) -> T): DxSource<T> {
        val storedAt = cache.getLong("${key}_at", 0L)
        val matching = region == null || cache.getString("${key}_region", null) == region
        val raw = if (matching) cache.getString("${key}_body", null) else null
        val age = now.epochSecond - storedAt
        fun cached(note: String): DxSource<T> {
            if (raw != null && age in 0..maxAge) {
                try { return DxSource(parse(raw), Instant.ofEpochSecond(storedAt), note) } catch (_: Exception) {}
            }
            return DxSource(null, note = if (raw != null && age > maxAge) "Daten veraltet · $note" else note)
        }
        if (offline) return cached("Offline · gespeicherter Stand")
        if (raw != null && age in 0L until minAge) return cached("Zwischengespeichert")
        return try {
            val text = get(url)
            val parsed = parse(text)
            if (key == "weather" && (!enabled() || this.region()?.key != region)) return DxSource(null, note = "Region oder Einstellung geändert.")
            val edit = cache.edit().putString("${key}_body", text).putLong("${key}_at", now.epochSecond)
            if (region != null) edit.putString("${key}_region", region)
            edit.apply()
            DxSource(parsed, now)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val reason = when(error) {
                is java.net.SocketTimeoutException -> "Zeitüberschreitung"
                is java.net.UnknownHostException -> "DNS/Netzwerk"
                else -> error.message?.takeIf { it.matches(Regex("HTTP [0-9]{3}")) } ?: error.javaClass.simpleName
            }
            cached("Abruf fehlgeschlagen ($reason) · letzter brauchbarer Stand")
        }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "Kurzwellenfreunde/1.0 (+https://github.com/firetvstick2k2-afk/Kurzwellenfreunde)")
        try {
            require(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            return c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(out.size() + n <= 262144) { "Antwort zu groß" }
                    out.write(buffer, 0, n)
                }
                out.toString("UTF-8")
            }
        } finally { c.disconnect() }
    }

    private fun parseWspr(raw: String): Map<Int, WsprSummary> {
        val rows = JSONObject(raw).getJSONArray("data")
        val result = mutableMapOf(144 to WsprSummary(0,0,0,0), 432 to WsprSummary(0,0,0,0))
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val band = row.getInt("band")
            if (band != 144 && band != 432) continue
            val v = WsprSummary(row.getInt("spots"),row.getInt("receivers"),row.getInt("transmitters"),row.getInt("max_km"))
            require(v.spots >= 0 && v.receivers in 0..v.spots && v.transmitters in 0..v.spots && v.maxKm in 0..2500)
            result[band] = v
        }
        return result
    }

    private fun parseEs(raw: String, now: Instant, region: DxRegion?): EsSummary {
        val rows = JSONArray(raw)
        var count = 0
        var maxMuf: Double? = null
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val station = row.optJSONObject("station") ?: continue
            val lat = station.optDouble("latitude")
            val lonRaw = station.optDouble("longitude")
            if (!lat.isFinite() || !lonRaw.isFinite() || lat !in -90.0..90.0) continue
            val lon = ((lonRaw + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
            if (region != null) {
                if (VhfDxMath.distanceKm(region.latitude.toDouble(),region.longitude.toDouble(),lat,lon) > 1600.0) continue
            } else if (lat !in 35.0..72.0 || lon !in -15.0..35.0) continue
            val timestamp = try { Instant.parse(row.getString("time")) }
                catch (_: Exception) {
                    try { LocalDateTime.parse(row.getString("time")).toInstant(ZoneOffset.UTC) } catch (_: Exception) { continue }
                }
            if (now.epochSecond - timestamp.epochSecond !in -300..3600 || row.optDouble("cs") !in 50.0..100.0) continue
            val foes = row.optDouble("foes")
            if (!foes.isFinite() || foes <= 0.0 || foes > 40.0) continue
            count++
            val muf = foes * 5.38 // reference geometry: about 2000 km Es hop; not a path-specific MUF.
            maxMuf = max(maxMuf ?: 0.0, muf)
        }
        return EsSummary(maxMuf,count,region != null)
    }

    private fun parseTropo(raw: String, now: Instant): TropoForecast {
        val root = JSONObject(raw)
        val ground = root.getDouble("elevation")
        require(ground.isFinite())
        val hourly = root.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val current = now.truncatedTo(ChronoUnit.HOURS)
        fun number(key: String, i: Int) = hourly.getJSONArray(key).optDouble(i)
        var currentEstimate: TropoEstimate? = null
        var upcoming: TropoEstimate? = null
        for (i in 0 until times.length()) {
            val at = LocalDateTime.parse(times.getString(i)).toInstant(ZoneOffset.UTC)
            if (at < current || at > current.plus(12, ChronoUnit.HOURS)) continue
            val levels = mutableListOf(AtmosphericLevel(ground + 2.0, number("surface_pressure",i),
                number("temperature_2m",i),number("relative_humidity_2m",i)))
            for (p in listOf(1000,975,950,925,900,850)) {
                levels += AtmosphericLevel(number("geopotential_height_${p}hPa",i),p.toDouble(),
                    number("temperature_${p}hPa",i),number("relative_humidity_${p}hPa",i))
            }
            val estimate = VhfDxMath.estimate(levels,ground) ?: continue
            if (at == current) currentEstimate = estimate
            else if (upcoming == null || estimate.gradient < upcoming.gradient) upcoming = estimate
        }
        require(currentEstimate != null || upcoming != null) { "Keine gültigen Höhenprofile" }
        return TropoForecast(currentEstimate,upcoming)
    }
}

private fun potentialText(p: DxPotential) = when(p) {
    DxPotential.UNKNOWN -> "Unbekannt"
    DxPotential.NORMAL -> "Normal"
    DxPotential.ELEVATED -> "Erhöhtes DX-Potenzial"
    DxPotential.HIGH -> "Starkes DX-Potenzial"
}
private fun gradientText(e: TropoEstimate?) = e?.let {
    val label = when(it.potential) {
        DxPotential.HIGH -> "Ducting-Potenzial"
        DxPotential.ELEVATED -> "Überrefraktion"
        DxPotential.NORMAL -> "Keine auffällige Überrefraktion"
        else -> "Unbekannt"
    }
    "$label (${it.gradient.roundToInt()} N/km)"
} ?: "Keine Daten"
private fun sourceStamp(s: DxSource<*>) = s.time?.let {
    it.atOffset(ZoneOffset.UTC).toLocalTime().truncatedTo(ChronoUnit.MINUTES).toString() + " UTC" +
        if(s.note.isBlank()) "" else " · ${s.note}"
} ?: s.note.ifBlank { "Nicht verfügbar" }

@Composable
internal fun VhfDxPanel(fm: Boolean, offline: Boolean) {
    val context = LocalContext.current
    val repo = remember { VhfDxRepository(context.applicationContext) }
    val region = repo.region()
    var enabled by remember { mutableStateOf(repo.enabled()) }
    var revision by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var snapshot by remember { mutableStateOf(DxSnapshot()) }
    LaunchedEffect(offline, region, enabled, revision) {
        loading = true
        try {
            snapshot = repo.refresh(true, region, enabled)
            if (!offline) snapshot = repo.refresh(false, region, enabled, force = revision > 0)
        }
        finally { loading = false }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if(fm) "UKW DX" else "VHF / UHF DX", fontSize=23.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
            Text("Überreichweiten · Prognose und Meldungen",style=MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick={revision++},enabled=!offline&&!loading) { Icon(Icons.Filled.Refresh,contentDescription="Aktualisieren") }
    }
    if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    val tropo = snapshot.tropo.data.takeIf { enabled }
    val es = snapshot.es.data
    val bands = if(fm) listOf(88) else listOf(144,432)
    for(band in bands) {
        val esPotential = VhfDxMath.esPotential(es?.maxMufMHz,band)
        val potential = maxOf(tropo?.now?.potential ?: DxPotential.UNKNOWN,
            esPotential.takeIf { it == DxPotential.HIGH || it == DxPotential.ELEVATED } ?: DxPotential.UNKNOWN)
        val tint = when(potential) {
            DxPotential.HIGH -> Color(0xFF39B86B)
            DxPotential.ELEVATED -> Color(0xFFFFC84A)
            DxPotential.NORMAL -> Color(0xFF35A1FF)
            DxPotential.UNKNOWN -> Color(0xFF8A9298)
        }
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Canvas(Modifier.size(20.dp)) { drawCircle(tint) }
                    Column(Modifier.weight(1f)) {
                        Text(when(band){88->"UKW / FM";144->"2 m";else->"70 cm"},fontWeight=FontWeight.Bold,fontSize=20.sp)
                        Text(when(band){88->"87,5–108 MHz";144->"144–146 MHz";else->"430–440 MHz"}, color=MaterialTheme.colorScheme.primary)
                    }
                }
                Text(potentialText(potential),fontWeight=FontWeight.Bold,color=tint)
                Text("Tropo jetzt: ${gradientText(tropo?.now)}")
                Text("Nächste 12 h: ${gradientText(tropo?.next12h)}",style=MaterialTheme.typography.bodySmall)
                if(band != 432) {
                    Text(es?.maxMufMHz?.let {
                        "Sporadic-E: %.1f MHz MUF · %s".format(java.util.Locale.US,it,
                            if(esPotential == DxPotential.HIGH || esPotential == DxPotential.ELEVATED) "Bandöffnung möglich" else "unter Bandgrenze")
                    } ?: "Sporadic-E: keine frische gültige foEs-Messung",style=MaterialTheme.typography.bodySmall)
                    Text(if (es?.local == true) "Ionosonden bis 1600 km um QTH" else "Europäische Ionosonden",
                        style=MaterialTheme.typography.labelSmall)
                }
                if(band != 88) {
                    val report = snapshot.wspr.data?.get(band)
                    Text(if(report == null) "WSPR: keine Daten"
                        else if(report.spots == 0) "WSPR: keine passenden Meldungen (6 h)"
                        else "WSPR: ${report.spots} Meldungen · bis ${report.maxKm} km · ${report.receivers} Empfänger",
                        style=MaterialTheme.typography.bodySmall)
                    Text("Europa · Funkwege 100–2500 km, keine lokale Messung",style=MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Regionale Tropo-Prognose",fontWeight=FontWeight.Bold)
                    Text("Grob gerundeter QTH (1°) an Open-Meteo. Keine GPS-Abfrage.",style=MaterialTheme.typography.bodySmall)
                }
                Switch(checked=enabled,onCheckedChange={repo.setEnabled(it);enabled=it},enabled=!loading)
            }
            if(region == null) Text("QTH zuerst unter Mehr → Standort hinterlegen.",style=MaterialTheme.typography.bodySmall)
            if(enabled) Text("Tropo: ${sourceStamp(snapshot.tropo)}",style=MaterialTheme.typography.labelSmall)
            if(!fm) Text("WSPR: ${sourceStamp(snapshot.wspr)}",style=MaterialTheme.typography.labelSmall)
            Text("Ionosonden: ${sourceStamp(snapshot.es)}",style=MaterialTheme.typography.labelSmall)
            if(offline) Text("Offline · keine Netzwerkabfragen",style=MaterialTheme.typography.labelSmall)
            Text("Wettermodell und Es-Hinweise sind keine Garantie für Fernempfang. Normale Bedingungen schließen lokale Sender nicht aus.",
                style=MaterialTheme.typography.bodySmall)
            TextButton(onClick={
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://open-meteo.com/"))) }
            }) { Text("Wetterdaten: Open-Meteo (CC BY 4.0)") }
            Text("Ionosonden: KC2G / GIRO / INGV · WSPR.live / WSPRnet",style=MaterialTheme.typography.labelSmall)
        }
    }
}
