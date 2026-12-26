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
    val report: String, val receivedReport: String, val notes: String
) {
    val utcLabel: String get() = Instant.ofEpochSecond(utcSeconds).atOffset(ZoneOffset.UTC)
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) + " UTC"
}
internal data class RadioLogDraft(
    val id: Long = 0, val type: String = "SWL", val date: String, val time: String,
    val frequency: String = "", val station: String = "", val contactName: String = "", val mode: String = "AM",
    val ownCall: String = "", val ownQth: String = "", val otherQth: String = "", val country: String = "",
    val site: String = "", val language: String = "", val report: String = "", val receivedReport: String = "", val notes: String = ""
) {
    fun validate(): String? {
        if (type !in listOf("SWL","CB","AFU")) return "Eintragsart auswählen."
        if (station.isBlank()) return "Sender oder Gegenstation eingeben."
        if (AntennaMath.frequencyMHz(frequency,true) == null) return "Gültige Frequenz in kHz eingeben (1–3.000.000)."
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
        return RadioLogEntry(id,type,epoch()!!,AntennaMath.frequencyMHz(frequency,true)!! * 1000.0,
            station.trim(),contactName.trim(),mode.trim().uppercase(Locale.ROOT),ownCall.trim(),ownQth.trim(),
            otherQth.trim(),country.trim(),site.trim(),language.trim(),report.trim(),
            if (type == "SWL") "" else receivedReport.trim(),notes.trim())
    }
    companion object {
        fun create(ownCall: String, ownQth: String, type: String = "SWL", schedule: SenderScheduleEntry? = null): RadioLogDraft {
            val now = LocalDateTime.now(ZoneOffset.UTC)
            return RadioLogDraft(type=type,date=now.toLocalDate().toString(),
                time=now.format(DateTimeFormatter.ofPattern("HH:mm")),
                frequency=schedule?.frequencyKHz?.let { String.format(Locale.US,"%.3f",it).trimEnd('0').trimEnd('.') }.orEmpty(),
                station=schedule?.station.orEmpty(),mode=if(type=="CB")"FM" else if(type=="AFU")"SSB" else "AM",
                ownCall=ownCall,ownQth=ownQth,otherQth=schedule?.let{WorldMapMath.point(it)}?.let{Maidenhead.fromCoordinates(it.latitude,it.longitude)}.orEmpty(),
                country=schedule?.country.orEmpty(),site=schedule?.transmitter.orEmpty(),
                language=schedule?.language.orEmpty())
        }
        fun from(entry: RadioLogEntry): RadioLogDraft {
            val date = Instant.ofEpochSecond(entry.utcSeconds).atOffset(ZoneOffset.UTC)
            return RadioLogDraft(entry.id,entry.type,date.toLocalDate().toString(),date.format(DateTimeFormatter.ofPattern("HH:mm")),
                String.format(Locale.US,"%.3f",entry.frequencyKHz).trimEnd('0').trimEnd('.'),entry.station,entry.contactName,
                entry.mode,entry.ownCall,entry.ownQth,entry.otherQth,entry.country,entry.site,entry.language,
                entry.report,entry.receivedReport,entry.notes)
        }
    }
}

internal object LogbookCsv {
    val header = listOf("Typ","Datum UTC","Zeit UTC","Frequenz kHz","Sender/Gegenstation","Name","Betriebsart",
        "Eigenes Rufzeichen","Eigener QTH","Gegen-QTH","Land","Senderstandort","Sprache","Rapport/SINPO","Rapport erhalten","Notizen")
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
            entry.ownCall,entry.ownQth,entry.otherQth,entry.country,entry.site,entry.language,entry.report,entry.receivedReport,entry.notes))
    }
}
