package de.kurzwellenfreunde.app

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class QslTheme(val title: String) {
    BLUE("Rocky Blau"), RETRO("Retro Amber")
}

internal data class QslCardData(
    val kind: String, val ownCall: String, val ownQth: String, val other: String,
    val otherQth: String, val date: String, val time: String, val frequency: String,
    val mode: String, val report: String, val greeting: String
) {
    companion object {
        fun defaultGreeting(entry: RadioLogEntry): String =
            if(entry.type in listOf("SWL","UKW-DX")) "Vielen Dank für die Sendung. Über eine QSL-Bestätigung würde ich mich freuen!"
            else "Vielen Dank für das QSO. 73!"
        fun from(entry: RadioLogEntry, greeting: String): QslCardData {
            val utc = Instant.ofEpochSecond(entry.utcSeconds).atOffset(ZoneOffset.UTC)
            val freq = if(entry.frequencyKHz >= 1000)
                String.format(Locale.GERMANY,"%.6f",entry.frequencyKHz/1000.0).trimEnd('0').trimEnd(',')+" MHz"
                else String.format(Locale.GERMANY,"%.3f",entry.frequencyKHz).trimEnd('0').trimEnd(',')+" kHz"
            val kind = when(entry.type){
                "SWL" -> "SWL · EMPFANGSBERICHT"
                "UKW-DX" -> "UKW-DX · EMPFANGSBERICHT"
                "CB" -> "CB · QSO-BESTÄTIGUNG"
                else -> "AFU · QSO-BESTÄTIGUNG"
            }
            val report = if(entry.type in listOf("SWL","UKW-DX")) "SINPO/Rapport: ${entry.report.ifBlank { "–" }}"
                else "Gegeben: ${entry.report.ifBlank { "–" }}  ·  Erhalten: ${entry.receivedReport.ifBlank { "–" }}"
            return QslCardData(kind,entry.ownCall.ifBlank { if(entry.type in listOf("SWL","UKW-DX"))"SWL" else "OHNE RUFZEICHEN" },
                entry.ownQth.ifBlank { "–" },entry.station,
                listOf(entry.otherQth,entry.country,entry.site).filter{it.isNotBlank()}.joinToString(" · ").ifBlank{"–"},
                utc.toLocalDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),utc.format(DateTimeFormatter.ofPattern("HH:mm")),
                freq,entry.mode,report,greeting.take(180))
        }
    }
}
