package de.kurzwellenfreunde.app

import java.time.Instant

internal data class RadarBand(val id: Int, val title: String)
internal data class RadarIndicator(val key: String, val band: RadarBand, val mechanism: String, val level: DxPotential, val detail: String)
internal data class RadarLatch(val active: Boolean = false, val lastAlertAt: Long = 0)
internal data class RadarTransition(val state: RadarLatch, val alert: Boolean)

internal object DxRadarPolicy {
    val bands = listOf(RadarBand(88,"UKW"), RadarBand(144,"2 m"), RadarBand(432,"70 cm"))
    private const val COOLDOWN = 7200L

    fun quiet(hour: Int, enabled: Boolean, start: Int, end: Int): Boolean {
        if (!enabled || hour !in 0..23 || start !in 0..23 || end !in 0..23 || start == end) return false
        return if (start < end) hour in start until end else hour >= start || hour < end
    }

    /** Unknown leaves the latch intact; only a known below-threshold result rearms it. */
    fun transition(previous: RadarLatch, level: DxPotential, threshold: DxPotential, nowSeconds: Long, quiet: Boolean): RadarTransition {
        if (level == DxPotential.UNKNOWN) return RadarTransition(previous, false)
        if (level.ordinal < threshold.ordinal) return RadarTransition(previous.copy(active = false), false)
        if (previous.active || quiet) return RadarTransition(previous, false)
        val age = nowSeconds - previous.lastAlertAt
        if (previous.lastAlertAt > 0 && age < COOLDOWN) return RadarTransition(previous, false)
        return RadarTransition(RadarLatch(true, nowSeconds), true)
    }

    fun indicators(snapshot: DxSnapshot, now: Instant, selected: Set<Int>, tropoEnabled: Boolean): List<RadarIndicator> {
        val tropo = snapshot.tropo.data?.now?.takeIf {
            tropoEnabled && RefreshAge.isFresh(snapshot.tropo.time, now, 7200) &&
                !snapshot.tropo.note.contains("fehlgeschlagen", ignoreCase = true)
        }
        val es = snapshot.es.data?.takeIf {
            it.local && it.stationCount > 0 && RefreshAge.isFresh(snapshot.es.time, now, 1800) &&
                !snapshot.es.note.contains("fehlgeschlagen", ignoreCase = true)
        }
        return bands.filter { it.id in selected }.flatMap { band ->
            val t = RadarIndicator("${band.id}_tropo", band, "Tropo", tropo?.potential ?: DxPotential.UNKNOWN,
                tropo?.let { "Regionales Wettermodell, Gradient %.0f N/km".format(java.util.Locale.GERMANY,it.gradient) }.orEmpty())
            if (band.id == 432) listOf(t) else listOf(t,
                RadarIndicator("${band.id}_es", band, "Sporadic-E", VhfDxMath.esPotential(es?.maxMufMHz, band.id),
                    es?.maxMufMHz?.let { "Regionale Ionosonden, Referenz-MUF %.1f MHz".format(java.util.Locale.GERMANY,it) }.orEmpty()))
        }
    }
}
