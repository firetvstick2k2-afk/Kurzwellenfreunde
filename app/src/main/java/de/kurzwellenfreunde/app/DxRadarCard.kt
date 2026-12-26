package de.kurzwellenfreunde.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun DxRadarCard(offlineMode: Boolean) {
    val context = LocalContext.current
    val prefs = remember { DxRadarScheduler.settings(context) }
    val state = remember { context.getSharedPreferences("dx_radar_state", android.content.Context.MODE_PRIVATE) }
    val revision = rememberPreferenceRevision(prefs)
    val stateRevision = rememberPreferenceRevision(state)
    val config = remember(revision) { RadarSettings.read(prefs) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val notificationRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val allowed = granted && DxRadarScheduler.permissionGranted(context)
        prefs.edit().putBoolean("radar_enabled", allowed).apply()
        if (!allowed) error = "Benachrichtigungen nicht erlaubt. Du kannst weiterhin manuell prüfen."
    }
    val lastStatus = remember(stateRevision) { state.getString("last_status", "Noch keine regionale Prüfung.").orEmpty() }
    val lastTropo = remember(stateRevision){state.getString("last_tropo_detail","").orEmpty()}
    val lastEs = remember(stateRevision){state.getString("last_es_detail","").orEmpty()}
    val tropoEnabled = remember(revision){prefs.getBoolean("vhf_tropo_enabled",false)}
    val checkedAt = remember(stateRevision) {
        state.getString("last_check", null)?.let { time ->
            runCatching { Instant.parse(time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM. HH:mm")) }.getOrNull()
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("DX-Radar",fontSize=17.sp,fontWeight=FontWeight.Bold)
                    Text(if(offlineMode) "Offline · pausiert" else if(config.enabled && !DxRadarScheduler.permissionGranted(context)) "Android-Berechtigung fehlt" else if(config.enabled) "Bandöffnungs-Hinweise aktiv" else "Freiwillige Benachrichtigungen",
                        style=MaterialTheme.typography.bodySmall)
                }
                Icon(if(expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription=if(expanded)"Zuklappen" else "Aufklappen")
            }
            if (expanded) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("DX-Hinweise empfangen", fontWeight = FontWeight.Bold)
                        Text("Prüft auch bei geschlossener App, wenn Android es zulässt.",style=MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked=config.enabled,onCheckedChange = { enabled ->
                        error = ""
                        if (!enabled) prefs.edit().putBoolean("radar_enabled",false).apply()
                        else {
                            DxRadarScheduler.createChannel(context)
                            if (DxRadarScheduler.permissionGranted(context)) prefs.edit().putBoolean("radar_enabled",true).apply()
                            else if (Build.VERSION.SDK_INT >= 33) notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else error = "Benachrichtigungen bitte in den Android-App-Einstellungen erlauben."
                        }
                    })
                }
                if (!DxRadarScheduler.permissionGranted(context)) {
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))
                    }) { Text("Android-Benachrichtigungen einstellen") }
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Regionale Tropo-Prognose",fontWeight=FontWeight.Bold)
                        Text("Open-Meteo: nur grob gerundeter gespeicherter QTH.",style=MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked=tropoEnabled,onCheckedChange={VhfDxRepository(context.applicationContext).setEnabled(it)})
                }
                Text("Bänder",fontWeight=FontWeight.Bold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    DxRadarPolicy.bands.forEach { band ->
                        FilterChip(selected=band.id in config.bands,onClick={
                            prefs.edit().putBoolean("radar_band_${band.id}", band.id !in config.bands).apply()
                        },label={Text(band.title)})
                    }
                }
                if(config.bands.isEmpty()) Text("Mindestens ein Band auswählen.",style=MaterialTheme.typography.bodySmall)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Auch erhöhte Hinweise")
                        Text(if(config.elevated)"Erhöhte und starke Indikatoren" else "Nur starke Indikatoren",style=MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked=config.elevated,onCheckedChange={prefs.edit().putBoolean("radar_elevated",it).apply()})
                }
                Text("Prüfintervall",fontWeight=FontWeight.Bold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf(15,30,60).forEach { minutes ->
                        FilterChip(selected=config.interval == minutes.toLong(),onClick={prefs.edit().putInt("radar_interval",minutes).apply()},
                            label={Text("$minutes min")})
                    }
                }
                Text("Android kann Prüfungen durch Energiesparregeln verzögern. Keine exakte Echtzeit-Garantie.",
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Ruhezeit (Ortszeit)",modifier=Modifier.weight(1f))
                    Switch(checked=config.quiet,onCheckedChange={prefs.edit().putBoolean("radar_quiet",it).apply()})
                }
                if(config.quiet) {
                    var start by rememberSaveable { mutableStateOf(config.quietStart.toString()) }
                    var end by rememberSaveable { mutableStateOf(config.quietEnd.toString()) }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(start,{value->
                            start=value.take(2).filter(Char::isDigit)
                            start.toIntOrNull()?.takeIf{it in 0..23}?.let{prefs.edit().putInt("radar_quiet_start",it).apply()}
                        },label={Text("Von (Stunde)")},singleLine=true,modifier=Modifier.weight(1f),
                            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=start.toIntOrNull()?.let{it in 0..23} != true)
                        OutlinedTextField(end,{value->
                            end=value.take(2).filter(Char::isDigit)
                            end.toIntOrNull()?.takeIf{it in 0..23}?.let{prefs.edit().putInt("radar_quiet_end",it).apply()}
                        },label={Text("Bis (Stunde)")},singleLine=true,modifier=Modifier.weight(1f),
                            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=end.toIntOrNull()?.let{it in 0..23} != true)
                    }
                    Text("Gleiche Stunden bedeuten keine Ruhezeit. Über Mitternacht möglich.",style=MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                Text(checkedAt?.let { "Letzte Prüfung: $it" } ?: "Noch nicht geprüft",style=MaterialTheme.typography.labelSmall,
                    color=MaterialTheme.colorScheme.primary)
                Text(lastStatus,style=MaterialTheme.typography.bodyMedium)
                if(lastTropo.isNotBlank()) Text(lastTropo,style=MaterialTheme.typography.bodySmall)
                if(lastEs.isNotBlank()) Text(lastEs,style=MaterialTheme.typography.bodySmall)
                if(!tropoEnabled) Text("Tropo ist aktuell ausgeschaltet. Für UKW-DX und 70 cm bei Bedarf oben aktivieren.",
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
                OutlinedButton(enabled=!offlineMode && !busy,onClick={
                    busy=true;error=""
                    scope.launch {
                        try { DxRadarRuntime.check(context.applicationContext,manual=true) }
                        catch(cancelled:CancellationException){throw cancelled}
                        catch(_:Exception){error="Prüfung fehlgeschlagen."}
                        finally{busy=false}
                    }
                },modifier=Modifier.fillMaxWidth()){Text(if(busy)"Prüfe …" else "Jetzt prüfen")}
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Text("Nur gespeicherter QTH; Tropo nur mit bereits aktivierter Wetteroption im Bandmonitor. Sporadic-E aus regionalen Ionosonden. Kein GPS im Hintergrund, keine garantierte eigene Empfangsmeldung.",
                    style=MaterialTheme.typography.bodySmall)
                Text("Meldet neue Hinweise einmalig. Erst nach einem bestätigten Rückgang und mindestens zwei Stunden erneut. WSPR-Meldungen sind separat auf Seite 14 sichtbar.",
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
