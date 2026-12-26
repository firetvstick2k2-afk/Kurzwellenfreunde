package de.kurzwellenfreunde.app

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun rememberPreferenceRevision(prefs: SharedPreferences): Int {
    var revision by remember(prefs) { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return revision
}

internal object CallsignInput {
    fun normalize(value: String): String = value.trim().uppercase(Locale.ROOT)
    fun valid(value: String): Boolean = value.length in 1..32 &&
        value.all { it.isLetterOrDigit() || it == '/' || it == '-' || it == ' ' } &&
        value.any { it.isLetterOrDigit() }
}

@Composable
internal fun CallsignDialog(prefs: SharedPreferences, onClose: () -> Unit) {
    var callsign by rememberSaveable { mutableStateOf(prefs.getString("own_callsign", "").orEmpty()) }
    var amateur by rememberSaveable { mutableStateOf(prefs.getString("own_callsign_type", "free") == "afu") }
    val normalized = CallsignInput.normalize(callsign)
    fun closeWithoutSaving() {
        prefs.edit().putBoolean("callsign_setup_seen", true).apply()
        onClose()
    }
    AlertDialog(
        onDismissRequest = { closeWithoutSaving() },
        title = { Text("Dein Rufzeichen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Für spätere Logbucheinträge und QSL-Karten. Nur lokal gespeichert; keine Prüfung oder Vergabe eines Amateurfunkrufzeichens.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = amateur, onClick = { amateur = true }, label = { Text("Amateurfunk") })
                    FilterChip(selected = !amateur, onClick = { amateur = false }, label = { Text("CB / SWL") })
                }
                OutlinedTextField(value = callsign, onValueChange = { callsign = it.take(32) },
                    label = { Text(if (amateur) "AFU-Rufzeichen" else "Freies Rufzeichen") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                if (prefs.getString("own_callsign", "").orEmpty().isNotBlank()) {
                    TextButton(onClick = {
                        prefs.edit().remove("own_callsign").remove("own_callsign_type").putBoolean("callsign_setup_seen", true).apply()
                        onClose()
                    }) { Text("Rufzeichen entfernen") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = CallsignInput.valid(normalized), onClick = {
                prefs.edit().putString("own_callsign", normalized)
                    .putString("own_callsign_type", if (amateur) "afu" else "free")
                    .putBoolean("callsign_setup_seen", true).apply()
                onClose()
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = { closeWithoutSaving() }) { Text("Überspringen") } }
    )
}
