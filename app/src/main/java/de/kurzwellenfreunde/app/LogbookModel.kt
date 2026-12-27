package de.kurzwellenfreunde.app

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class RadioLogEntry(
    val id: Long = 0, val type: String, val utcSeconds: Long, val frequencyKHz: Double,
    val station: String, val contactName: String, val mode: String, val ownCall: String,
    val ownQth: String, val otherQth: String, val country: String, val site: String, val language: String,
    val report: String, val receivedReport: String, val notes: String,
    val pi: String = "", val ps: String = "", val signal: String = "",
    val rxLat: String = "", val rxLon: String = "", val txLat: String = "", val txLon: String = ""
) {
    val utcLabel: String get() = Instant.ofEpochSecond(utcSeconds).atOffset(ZoneOffset.UTC)
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) + " UTC"
}
internal data class RadioLogDraft(
    val id: Long = 0, val type: String = "SWL", val date: String, val time: String,
    val frequency: String = "", val station: String = "", val contactName: String = "", val mode: String = "AM",
    val ownCall: String = "", val ownQth: String = "", val otherQth: String = "", val country: String = "",
    val site: String = "", val language: String = "", val report: String = "", val receivedReport: String = "", val notes: String = "",
    val pi: String = "", val ps: String = "", val signal: String = "",
    val rxLat: String = "", val rxLon: String = "", val txLat: String = "", val txLon: String = ""
) {
    fun validate(): String? {
        if (type !in listOf("SWL","CB","AFU","UKW-DX")) return "Eintragsart auswählen."
        if (station.isBlank()) return "Sender oder Gegenstation eingeben."
        if (type=="UKW-DX") {
            if(fmMHz(frequency)==null)return "UKW-Frequenz zwischen 87,5 und 108 MHz eingeben."
            if(pi.isNotBlank()&&!pi.trim().matches(Regex("[0-9A-Fa-f]{4}")))return "PI-Code: vier Hexadezimalzeichen."
            if(ps.length>8||ps.any{it.isISOControl()})return "RDS-PS: maximal acht Zeichen."
            if(signal.isNotBlank()&&signal.trim().replace(',','.').toDoubleOrNull()?.let{it.isFinite()&&it in -40.0..140.0}!=true)return "Signalpegel in dBµV prüfen."
            if(!validPair(rxLat,rxLon)||!validPair(txLat,txLon))return "Breiten- und Längengrad jeweils vollständig und gültig eingeben."
        }else if (AntennaMath.frequencyMHz(frequency,true) == null) return "Gültige Frequenz in kHz eingeben (1–3.000.000)."
        if (epoch() == null) return "Gültiges UTC-Datum und Uhrzeit (JJJJ-MM-TT, HH:mm) eingeben."
        if (mode.isBlank()) return "Betriebsart eingeben."
        if (station.length > 120 || contactName.length > 120 || mode.length > 24 ||
            ownCall.length > 32 || ownQth.length > 80 || otherQth.length > 80 ||
            country.length > 80 || site.length > 120 || language.length > 40 ||
            report.length > 40 || receivedReport.length > 40 || notes.length > 2000) return "Eine Eingabe ist zu lang."
        return null
    }
    private fun epoch(): Long? = runCatching {
        require(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(date))
        require(Regex("[0-9]{2}:[0-9]{2}").matches(time))
        val day = LocalDate.parse(date)
        require(day.year in 1900..2100)
        LocalDateTime.of(day, LocalTime.parse(time)).toEpochSecond(ZoneOffset.UTC)
    }.getOrNull()
    fun toEntry(): RadioLogEntry? {
        if (validate() != null) return null
        val fm=type=="UKW-DX"
        val rx=if(fm)pair(rxLat,rxLon)else null
        val tx=if(fm)pair(txLat,txLon)else null
        return RadioLogEntry(id,type,epoch()!!,if(fm)kotlin.math.round(fmMHz(frequency)!!*1_000_000)/1000.0 else AntennaMath.frequencyMHz(frequency,true)!! * 1000.0,
            station.trim(),contactName.trim(),mode.trim().uppercase(Locale.ROOT),ownCall.trim(),rx?.let{Maidenhead.fromCoordinates(it.latitude,it.longitude)}?:ownQth.trim(),
            tx?.let{Maidenhead.fromCoordinates(it.latitude,it.longitude)}?:otherQth.trim(),country.trim(),site.trim(),language.trim(),report.trim(),
            if (type in listOf("SWL","UKW-DX")) "" else receivedReport.trim(),notes.trim(),
            if(fm)pi.trim().uppercase(Locale.ROOT)else "",if(fm)ps.trim()else "",
            if(fm)signal.trim().replace(',','.').toDoubleOrNull()?.toString().orEmpty()else "",
            rx?.latitude?.toString().orEmpty(),rx?.longitude?.toString().orEmpty(),tx?.latitude?.toString().orEmpty(),tx?.longitude?.toString().orEmpty())
    }
    companion object {
        fun fmMHz(value:String):Double? = value.trim().replace(',','.').toDoubleOrNull()?.takeIf{it.isFinite()&&it in 87.5..108.0}
        fun pair(lat:String,lon:String):QthPoint? {val a=QthMath.coordinate(lat,true)?:return null;val b=QthMath.coordinate(lon,false)?:return null;return QthPoint(a,b)}
        fun validPair(lat:String,lon:String):Boolean = (lat.isBlank()&&lon.isBlank())||pair(lat,lon)!=null
        fun create(ownCall: String, ownQth: String, type: String = "SWL", schedule: SenderScheduleEntry? = null): RadioLogDraft {
            val now = LocalDateTime.now(ZoneOffset.UTC)
            return RadioLogDraft(type=type,date=now.toLocalDate().toString(),
                time=now.format(DateTimeFormatter.ofPattern("HH:mm")),
                frequency=schedule?.frequencyKHz?.let { String.format(Locale.US,"%.3f",it).trimEnd('0').trimEnd('.') }.orEmpty(),
                station=schedule?.station.orEmpty(),mode=if(type=="CB"||type=="UKW-DX")"FM" else if(type=="AFU")"SSB" else "AM",
                ownCall=ownCall,ownQth=ownQth,otherQth=schedule?.let{WorldMapMath.point(it)}?.let{Maidenhead.fromCoordinates(it.latitude,it.longitude)}.orEmpty(),
                country=schedule?.country.orEmpty(),site=schedule?.transmitter.orEmpty(),
                language=schedule?.language.orEmpty())
        }
        fun from(entry: RadioLogEntry): RadioLogDraft {
            val date = Instant.ofEpochSecond(entry.utcSeconds).atOffset(ZoneOffset.UTC)
            return RadioLogDraft(entry.id,entry.type,date.toLocalDate().toString(),date.format(DateTimeFormatter.ofPattern("HH:mm")),
                String.format(Locale.US,if(entry.type=="UKW-DX")"%.6f" else "%.3f",if(entry.type=="UKW-DX")entry.frequencyKHz/1000 else entry.frequencyKHz).trimEnd('0').trimEnd('.'),entry.station,entry.contactName,
                entry.mode,entry.ownCall,entry.ownQth,entry.otherQth,entry.country,entry.site,entry.language,
                entry.report,entry.receivedReport,entry.notes,entry.pi,entry.ps,entry.signal,entry.rxLat,entry.rxLon,entry.txLat,entry.txLon)
        }
    }
}

internal object LogbookCsv {
    val legacyHeader = listOf("Typ","Datum UTC","Zeit UTC","Frequenz kHz","Sender/Gegenstation","Name","Betriebsart",
        "Eigenes Rufzeichen","Eigener QTH","Gegen-QTH","Land","Senderstandort","Sprache","Rapport/SINPO","Rapport erhalten","Notizen")
    val header = legacyHeader + listOf("RDS PI","RDS PS","Pegel dBµV","Empfang Breite","Empfang Länge","Sender Breite","Sender Länge")
    // Spreadsheet formula characters must not execute when a user opens the CSV in Excel.
    fun cell(value: String): String {
        val first = value.trimStart().firstOrNull()
        val safe = if ((first != null && first in listOf('=','+','-','@')) || value.firstOrNull()?.let { it in listOf('\t','\r','\n') } == true) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
    fun row(values: List<String>): String = values.joinToString(";") { cell(it) }
    fun record(entry: RadioLogEntry): String {
        val utc = Instant.ofEpochSecond(entry.utcSeconds).atOffset(ZoneOffset.UTC)
        return row(listOf(entry.type,utc.toLocalDate().toString(),utc.format(DateTimeFormatter.ofPattern("HH:mm")),
            String.format(Locale.GERMANY,"%.3f",entry.frequencyKHz),entry.station,entry.contactName,entry.mode,
            entry.ownCall,entry.ownQth,entry.otherQth,entry.country,entry.site,entry.language,entry.report,entry.receivedReport,entry.notes,entry.pi,entry.ps,entry.signal,entry.rxLat,entry.rxLon,entry.txLat,entry.txLon))
    }
}

/** Transfer only receiver observations; a station identity/mast still needs confirmation. */
internal fun RadioLogDraft.withTefTelemetry(telemetry:TefTelemetry,now:LocalDateTime=LocalDateTime.now(ZoneOffset.UTC)):RadioLogDraft =
    copy(type="UKW-DX",frequency=telemetry.mhz.toString(),pi=telemetry.pi,ps=telemetry.ps,
        station=telemetry.ps,signal=telemetry.dbuv?.toString().orEmpty(),mode="FM",
        date=now.toLocalDate().toString(),time=now.format(DateTimeFormatter.ofPattern("HH:mm")),
        otherQth="",country="",site="",txLat="",txLon="")


/** Galaxy OS web API reports live observation, not verified station/mast identity. */
internal fun GalaxyRadioState.logType()=if(mode==GalaxyMode.FM&&hz in 87_500_000L..108_000_000L)"UKW-DX" else "SWL"
internal fun RadioLogDraft.withGalaxyObservation(observation:GalaxyRadioState,now:LocalDateTime=LocalDateTime.now(ZoneOffset.UTC)):RadioLogDraft{
    val type=observation.logType()
    val frequency=if(type=="UKW-DX")String.format(Locale.US,"%.2f",observation.hz/1_000_000.0)
        else String.format(Locale.US,"%.3f",observation.hz/1000.0).trimEnd('0').trimEnd('.')
    return copy(type=type,date=now.toLocalDate().toString(),time=now.format(DateTimeFormatter.ofPattern("HH:mm")),
        mode=observation.mode.name,frequency=frequency,station=observation.station.take(120),
        pi="",ps="",signal="",otherQth="",country="",site="",language="",txLat="",txLon="",
        notes="Galaxy OS · RSSI ${observation.rssi} · SNR ${observation.snr} dB")
}
