package de.kurzwellenfreunde.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

internal data class RadarSettings(
    val enabled: Boolean, val offline: Boolean, val bands: Set<Int>, val elevated: Boolean,
    val interval: Long, val quiet: Boolean, val quietStart: Int, val quietEnd: Int
) {
    companion object {
        fun read(prefs: SharedPreferences) = RadarSettings(
            prefs.getBoolean("radar_enabled", false), prefs.getBoolean("offline_mode", false),
            DxRadarPolicy.bands.filter { prefs.getBoolean("radar_band_${it.id}", it.id == 88) }.map { it.id }.toSet(),
            prefs.getBoolean("radar_elevated", false),
            prefs.getInt("radar_interval", 30).takeIf { it in listOf(15,30,60) }?.toLong() ?: 30L,
            prefs.getBoolean("radar_quiet", false), prefs.getInt("radar_quiet_start", 22).coerceIn(0,23),
            prefs.getInt("radar_quiet_end", 7).coerceIn(0,23)
        )
    }
}

internal object DxRadarScheduler {
    private const val WORK = "kurzwellenfreunde_dx_radar"
    private const val CHANNEL = "dx_radar"
    private const val NOTIFICATION_ID = 7321

    fun settings(context: Context) = context.getSharedPreferences("kurzwellenfreunde_settings", Context.MODE_PRIVATE)

    fun permissionGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val nm = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        return nm.areNotificationsEnabled() && nm.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun createChannel(context: Context) {
        val nm = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        nm.createNotificationChannel(NotificationChannel(CHANNEL,"DX-Radar",NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Regionale Hinweise auf mögliche UKW-, VHF- und UHF-Überreichweiten"
        })
    }

    fun synchronize(context: Context) {
        val cfg = RadarSettings.read(settings(context))
        val wm = WorkManager.getInstance(context)
        if (!cfg.enabled || cfg.offline || cfg.bands.isEmpty() || !permissionGranted(context)) {
            wm.cancelUniqueWork(WORK)
            if (!cfg.enabled || cfg.offline) (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
            return
        }
        createChannel(context)
        val request = PeriodicWorkRequestBuilder<DxRadarWorker>(cfg.interval, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun notify(context: Context, indicators: List<RadarIndicator>): Boolean {
        if (!permissionGranted(context) || indicators.isEmpty()) return false
        val cfg = RadarSettings.read(settings(context))
        if (!cfg.enabled || cfg.offline) return false
        createChannel(context)
        val title = "DX-Radar: " + indicators.map { it.band.title }.distinct().joinToString(", ")
        val content = indicators.joinToString("\n") { "${it.band.title} · ${it.mechanism}: ${it.detail}" } +
            "\nMögliche Überreichweite, keine bestätigte lokale Empfangsmeldung."
        val pending = PendingIntent.getActivity(context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return try {
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
                .setContentText("Regionale Hinweise · Bandmonitor öffnen")
                .setStyle(Notification.BigTextStyle().bigText(content)).setContentIntent(pending)
                .setAutoCancel(true).build()
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID,notification)
            true
        } catch (_: SecurityException) { false }
    }
}

internal object DxRadarRuntime {
    private val lock = Mutex()

    suspend fun check(context: Context, manual: Boolean = false) = lock.withLock {
        val prefs = DxRadarScheduler.settings(context)
        val state = context.getSharedPreferences("dx_radar_state", Context.MODE_PRIVATE)
        val config = RadarSettings.read(prefs)
        if (config.offline || (!manual && (!config.enabled || !DxRadarScheduler.permissionGranted(context)))) return@withLock
        val repo = VhfDxRepository(context)
        val region = repo.region()
        fun status(message: String, tropoDetail: String = "", esDetail: String = "") {
            state.edit().putString("last_status", message).putString("last_check", Instant.now().toString())
                .putString("last_tropo_detail",tropoDetail).putString("last_es_detail",esDetail).apply()
        }
        if (region == null) { status("Kein QTH gespeichert · keine regionale Prüfung."); return@withLock }
        if (config.bands.isEmpty()) { status("Keine Bänder ausgewählt."); return@withLock }
        val weatherEnabled = repo.enabled()
        if (!weatherEnabled && config.bands == setOf(432)) {
            status("Für 70 cm zuerst die regionale Tropo-Prognose aktivieren.","Tropo: ausgeschaltet","Sporadic-E: nicht für 70 cm ausgewertet")
            return@withLock
        }
        val snapshot = repo.refresh(false, region, weatherEnabled, force = manual, includeWspr = false)
        currentCoroutineContext().ensureActive()
        val current = RadarSettings.read(prefs)
        if (current != config || repo.region() != region || weatherEnabled != repo.enabled()) return@withLock
        val now = Instant.now()
        val quiet = DxRadarPolicy.quiet(ZonedDateTime.now().hour,config.quiet,config.quietStart,config.quietEnd)
        val threshold = if(config.elevated) DxPotential.ELEVATED else DxPotential.HIGH
        val indicators = DxRadarPolicy.indicators(snapshot, now, config.bands, weatherEnabled)
        val available = indicators.filter { it.level != DxPotential.UNKNOWN }
        val positive = available.filter { it.level.ordinal >= threshold.ordinal }
        val info = when {
            available.isEmpty() -> "Keine frischen regionalen Indikatoren."
            positive.isEmpty() -> "Keine Hinweise oberhalb deiner Meldeschwelle."
            else -> positive.joinToString(" · ") { "${it.band.title} ${it.mechanism}: ${if(it.level == DxPotential.HIGH) "stark" else "erhöht"}" }
        }
        fun stamp(source: DxSource<*>): String = source.time?.let { " · Abruf $it" }.orEmpty()
        val tropoDetail = if (!weatherEnabled) "Tropo: ausgeschaltet"
            else {
                val t = snapshot.tropo.data?.now
                val label = when(t?.potential) {
                    DxPotential.HIGH -> "stark"
                    DxPotential.ELEVATED -> "erhöht"
                    DxPotential.NORMAL -> "normal"
                    else -> "kein aktuelles Höhenmodell"
                }
                "Tropo: $label" + t?.let { " · %.0f N/km".format(java.util.Locale.GERMANY,it.gradient) }.orEmpty() +
                    snapshot.tropo.note.takeIf{it.isNotBlank()}?.let { " · $it" }.orEmpty() + stamp(snapshot.tropo)
            }
        val es = snapshot.es.data
        val esDetail = if (432 in config.bands && config.bands.size == 1) "Sporadic-E: nicht für 70 cm ausgewertet"
            else "Sporadic-E: " + (es?.maxMufMHz?.let { "%.1f MHz Referenz-MUF · ${es?.stationCount ?: 0} Ionosonden".format(java.util.Locale.GERMANY,it) }
                ?: "keine frischen gültigen regionalen foEs-Werte") +
                snapshot.es.note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty() + stamp(snapshot.es)
        status(info + if (quiet) " · Ruhezeit" else "",tropoDetail,esDetail)
        if (!config.enabled || !DxRadarScheduler.permissionGranted(context)) return@withLock

        // Region changes must not inherit another QTH's positive latches.
        if (state.getString("region", null) != region.key) {
            val clear = state.edit().putString("region", region.key)
            DxRadarPolicy.bands.forEach { band -> listOf("tropo","es").forEach { kind ->
                clear.remove("${band.id}_${kind}_active").remove("${band.id}_${kind}_sent")
            } }
            clear.apply()
        }
        val transitions = indicators.associateWith { indicator ->
            val previous = RadarLatch(state.getBoolean("${indicator.key}_active", false),
                state.getLong("${indicator.key}_sent", 0))
            DxRadarPolicy.transition(previous,indicator.level,threshold,now.epochSecond,quiet)
        }
        val alerts = transitions.filterValues { it.alert }.keys.toList()
        val delivered = if (alerts.isNotEmpty()) DxRadarScheduler.notify(context,alerts) else false
        val edit = state.edit()
        transitions.forEach { (indicator, transition) ->
            // Never consume an event if Android did not accept the notification.
            if (!transition.alert || delivered) edit.putBoolean("${indicator.key}_active",transition.state.active)
                .putLong("${indicator.key}_sent",transition.state.lastAlertAt)
        }
        if (delivered) edit.putString("last_alert",now.toString())
        edit.apply()
    }
}

/** Public Worker constructor is required by WorkManager's default factory. */
class DxRadarWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context,parameters) {
    override suspend fun doWork(): Result = try {
        DxRadarRuntime.check(applicationContext)
        Result.success()
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) {
        applicationContext.getSharedPreferences("dx_radar_state",Context.MODE_PRIVATE).edit()
            .putString("last_status","Regionale Prüfung fehlgeschlagen.").putString("last_check",Instant.now().toString()).apply()
        Result.success() // The next regular period retries; never start a tight retry loop.
    }
}
