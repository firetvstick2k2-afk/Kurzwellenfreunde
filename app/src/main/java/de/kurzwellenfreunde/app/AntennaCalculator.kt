package de.kurzwellenfreunde.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
internal fun AntennaCalculatorCard(initiallyExpanded: Boolean = false) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    var byWire by rememberSaveable { mutableStateOf(false) }
    var khz by rememberSaveable { mutableStateOf(true) }
    var frequency by rememberSaveable { mutableStateOf("6000") }
    var wire by rememberSaveable { mutableStateOf("10") }
    var factorText by rememberSaveable { mutableStateOf("95") }
    val factor = AntennaMath.shorteningFactor(factorText)
    val mhz = AntennaMath.frequencyMHz(frequency, khz)
    val meters = AntennaMath.wireMeters(wire)

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Antennenlängenrechner", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("Drahtlänge und Frequenz · offline", style = MaterialTheme.typography.bodySmall)
                }
                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Zuklappen" else "Aufklappen")
            }
            if (expanded) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !byWire, onClick = { byWire = false }, label = { Text("Frequenz → Länge") })
                    FilterChip(selected = byWire, onClick = { byWire = true }, label = { Text("Draht → Frequenz") })
                }
                if (!byWire) {
                    OutlinedTextField(
                        value = frequency, onValueChange = { frequency = it.take(24) },
                        label = { Text(if (khz) "Frequenz (kHz)" else "Frequenz (MHz)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, isError = mhz == null, modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = khz, onClick = {
                            if (!khz) {
                                AntennaMath.frequencyMHz(frequency, false)?.let { frequency = compact(it * 1000.0) }
                                khz = true
                            }
                        }, label = { Text("kHz") })
                        FilterChip(selected = !khz, onClick = {
                            if (khz) {
                                AntennaMath.frequencyMHz(frequency, true)?.let { frequency = compact(it) }
                                khz = false
                            }
                        }, label = { Text("MHz") })
                    }
                    Text("Beispiel-Frequenzen", style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("49 m" to 6000.0, "40 m" to 7100.0, "20 m" to 14200.0,
                            "CB" to 27200.0, "UKW" to 98000.0, "2 m" to 145000.0, "70 cm" to 433000.0).forEach { (label, value) ->
                            OutlinedButton(onClick = { frequency = compact(if (khz) value else value / 1000.0) }) { Text(label) }
                        }
                    }
                    if (mhz == null) Text("Frequenz zwischen 1 kHz und 3.000 MHz eingeben.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                } else {
                    OutlinedTextField(value = wire, onValueChange = { wire = it.take(24) },
                        label = { Text("Vorhandener Draht (m)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, isError = meters == null, modifier = Modifier.fillMaxWidth())
                    if (meters == null) Text("Länge zwischen 0,01 und 1.000 m eingeben.", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(value = factorText, onValueChange = { factorText = it.take(24) },
                    label = { Text("Verkürzungsfaktor (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, isError = factor == null, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { factorText = "95" }) { Text("Draht 95 %") }
                    OutlinedButton(onClick = { factorText = "100" }) { Text("Ideal 100 %") }
                }
                Text("95 % ist nur ein üblicher Startwert. Material, Aufhängehöhe, Umgebung und Speisung ändern die Resonanz.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (factor == null) Text("Faktor zwischen 80 und 100 % eingeben.", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
                if (factor != null && !byWire && mhz != null) {
                    AntennaMath.lengths(mhz, factor)?.let { result ->
                        HorizontalDivider()
                        AntennaResult("Wellenlänge λ (Freiraum)", formatLength(result.freeWaveMeters))
                        AntennaResult("Viertelwelle λ/4", formatLength(result.quarterMeters))
                        AntennaResult("Halbwelle λ/2", formatLength(result.halfMeters))
                        AntennaResult("Dipol · Gesamtdraht", formatLength(result.halfMeters))
                        AntennaResult("Dipol · je Schenkel (2×)", formatLength(result.quarterMeters))
                        AntennaResult("5/8-Wellenlänge", formatLength(result.fiveEighthMeters))
                    }
                }
                if (factor != null && byWire && meters != null) {
                    AntennaMath.frequencies(meters, factor)?.let { result ->
                        HorizontalDivider()
                        AntennaResult("Als Viertelwellen-Draht", formatFrequency(result.quarterMHz))
                        AntennaResult("Als Halbwellen-Draht", formatFrequency(result.halfMHz))
                        Text("Bei einem Dipol wäre die eingegebene Gesamtlänge auf zwei gleich lange Schenkel aufzuteilen.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Empfangshinweis: Auch nicht resonanter Draht kann empfangen. Eine Viertelwelle braucht einen geeigneten Gegenpol; der Rechner bestimmt keine Anpassung, Empfangsstärke oder Sende-SWR.",
                    style = MaterialTheme.typography.bodySmall)
                Text("Sicherheit: Draht sicher befestigen, Abstand zu Stromleitungen und Verkehrswegen halten; vor Gewitter rechtzeitig abklemmen oder einholen. Bei dauerhafter Außenantenne Blitzschutz fachgerecht klären.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AntennaResult(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}

private fun compact(value: Double): String =
    String.format(Locale.GERMANY, "%.6f", value).trimEnd('0').trimEnd(',')

private fun formatLength(meters: Double): String = when {
    meters >= 1.0 -> String.format(Locale.GERMANY, "%.2f m", meters)
    meters >= 0.01 -> String.format(Locale.GERMANY, "%.1f cm", meters * 100.0)
    else -> String.format(Locale.GERMANY, "%.1f mm", meters * 1000.0)
}

private fun formatFrequency(mhz: Double): String =
    if (mhz < 1.0) String.format(Locale.GERMANY, "≈ %.1f kHz", mhz * 1000.0) else String.format(Locale.GERMANY, "≈ %.3f MHz", mhz)
