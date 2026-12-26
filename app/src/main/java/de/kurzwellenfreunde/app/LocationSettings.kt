package de.kurzwellenfreunde.app

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private const val LOCATION_PREFS = "kurzwellenfreunde_settings"

@Composable
internal fun LocationSettingsScreen() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(LOCATION_PREFS, Context.MODE_PRIVATE)
    }
    var locator by rememberSaveable { mutableStateOf(prefs.getString("location_locator_input", "").orEmpty().uppercase()) }
    var postalCode by rememberSaveable { mutableStateOf(prefs.getString("location_postal_input", "") ?: "") }
    var activeLabel by rememberSaveable {
        mutableStateOf(
            when (prefs.getString("location_type", "")) {
                "locator" -> "Maidenhead: ${prefs.getString("location_value", "")}"
                "postal" -> "Postleitzahl: ${prefs.getString("location_value", "")}"
                "gps" -> "GPS: ${prefs.getString("location_value", "")}"
                else -> "Noch kein Standort festgelegt"
            }
        )
    }
    var message by rememberSaveable { mutableStateOf("Wähle Locator, PLZ oder GPS. Jede neue Auswahl ersetzt den bisherigen aktiven Standort.") }
    var autoGpsEnabled by rememberSaveable { mutableStateOf(prefs.getBoolean("live_gps_auto_enabled", false)) }
    val revision = rememberPreferenceRevision(prefs)
    LaunchedEffect(revision) {
        activeLabel = when (prefs.getString("location_type", "")) {
            "locator" -> "Maidenhead: ${prefs.getString("location_value", "")}"
            "postal" -> "Postleitzahl: ${prefs.getString("location_value", "")}"
            "gps" -> "GPS: ${prefs.getString("location_value", "")}"
            else -> "Noch kein Standort festgelegt"
        }
    }

    fun saveLocator(value: String, lat: Double, lon: Double, label: String) {
        prefs.edit()
            .putString("location_type", "locator")
            .putString("location_value", value)
            .putString("location_locator_input", value)
            .putString("location_latitude", lat.toString())
            .putString("location_longitude", lon.toString())
            .apply()
        locator = value
        activeLabel = label
        message = "Standort gespeichert. Die Empfangsprognose kann diesen Standort jetzt verwenden."
    }

    val gpsPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            readCurrentLocation(context) { location ->
                if (location == null) {
                    message = "Kein aktueller GPS-Fix verfügbar. Bitte im Freien erneut versuchen."
                } else {
                    val grid = Maidenhead.fromCoordinates(location.latitude, location.longitude)
                    prefs.edit()
                        .putString("location_type", "gps")
                        .putString("location_value", grid)
                        .putString("location_latitude", location.latitude.toString())
                        .putString("location_longitude", location.longitude.toString())
                        .putString("location_locator_input", grid)
                        .apply()
                    locator = grid
                    activeLabel = "GPS: $grid"
                    message = "GPS-Standort übernommen. Der Standort wird nicht im Hintergrund verfolgt."
                }
            }
        } else {
            message = "Standortfreigabe wurde nicht erteilt. Du kannst weiterhin Locator oder PLZ verwenden."
        }
    }

    val autoGpsPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        autoGpsEnabled = granted
        prefs.edit().putBoolean("live_gps_auto_enabled", granted).apply()
        message = if (granted) {
            "GPS-Automatik aktiviert. Beim Appstart wird der Standort einmalig aktualisiert."
        } else {
            "GPS-Freigabe nicht erteilt. LIVE ON AIR verwendet deinen manuellen Standort, soweit verfügbar."
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Standort", style = MaterialTheme.typography.headlineMedium)
        Text("Dein Standort wird für die spätere Empfangsprognose verwendet. Du kannst ihn jederzeit ändern – der neue Eintrag ersetzt den bisherigen.")
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Aktiver Standort", style = MaterialTheme.typography.titleMedium)
                Text(activeLabel, color = MaterialTheme.colorScheme.primary)
                Text("Gespeichert wird immer nur ein aktiver Standort.", style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Maidenhead Locator", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = locator,
                    onValueChange = { locator = it.filter { c -> c.isLetterOrDigit() }.take(6).uppercase() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("4 oder 6 Zeichen") },
                    placeholder = { Text("z. B. JO32 oder JO32AB") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        val normalized = locator.trim().uppercase()
                        val coordinates = Maidenhead.toCoordinates(normalized)
                        if (coordinates == null) {
                            message = "Bitte einen gültigen 4- oder 6-stelligen Maidenhead Locator eingeben."
                        } else if (prefs.getString("location_type", "") == "gps" &&
                            prefs.getString("location_value", "").orEmpty().uppercase() == normalized &&
                            prefs.getString("location_latitude", null)?.toDoubleOrNull()?.let { it in -90.0..90.0 } == true &&
                            prefs.getString("location_longitude", null)?.toDoubleOrNull()?.let { it in -180.0..180.0 } == true
                        ) {
                            locator = normalized
                            activeLabel = "GPS: $normalized"
                            message = "GPS-Standort bereits gespeichert. Die genaueren GPS-Koordinaten bleiben erhalten."
                        } else {
                            saveLocator(normalized, coordinates.first, coordinates.second, "Maidenhead: $normalized")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Locator übernehmen") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Postleitzahl", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = postalCode,
                    onValueChange = { postalCode = it.filter(Char::isDigit).take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("PLZ") },
                    placeholder = { Text("Neue PLZ eingeben") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        val value = postalCode.trim()
                        if (value.length < 4) {
                            message = "Bitte eine gültige Postleitzahl eingeben."
                        } else {
                            prefs.edit()
                                .putString("location_type", "postal")
                                .putString("location_value", value)
                                .putString("location_postal_input", value)
                                .remove("location_latitude")
                                .remove("location_longitude")
                                .apply()
                            activeLabel = "Postleitzahl: $value"
                            message = "PLZ gespeichert. Für die genaue Koordinatenauflösung wird sie bei der Empfangsprognose verwendet."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Neue PLZ übernehmen") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Beim Appstart – automatische Standortabfrage", style = MaterialTheme.typography.titleMedium)
                Text("Wenn aktiviert, fragt die App deinen Standort beim Appstart einmalig ab. Es gibt keine Hintergrund-Ortung.")
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("GPS automatisch verwenden", modifier = Modifier.weight(1f))
                    Switch(
                        checked = autoGpsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                autoGpsPermission.launch(arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ))
                            } else {
                                autoGpsEnabled = false
                                prefs.edit().putBoolean("live_gps_auto_enabled", false).apply()
                                message = "GPS-Automatik ausgeschaltet. Dein manueller Locator oder deine PLZ bleiben verfügbar."
                            }
                        }
                    )
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("GPS-Standort", style = MaterialTheme.typography.titleMedium)
                Text("Ermittelt deinen Standort einmalig nach deiner Freigabe. Es gibt keine dauerhafte Hintergrund-Ortung.")
                Button(
                    onClick = {
                        gpsPermission.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Aktuellen Standort übernehmen") }
            }
        }
        Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
    }
}

internal fun readCurrentLocation(context: Context, cancellation: CancellationSignal = CancellationSignal(), onResult: (Location?) -> Unit) {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    fun lastKnown(): Location? =
        runCatching { manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
            ?: runCatching { manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            val provider = if (fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            if (manager.isProviderEnabled(provider)) {
                manager.getCurrentLocation(provider, cancellation, context.mainExecutor) { location ->
                    onResult(location ?: lastKnown())
                }
            } else onResult(lastKnown())
        } else onResult(lastKnown())
    } catch (_: Exception) {
        onResult(lastKnown())
    }
}

internal object Maidenhead {
    fun fromCoordinates(latitude: Double, longitude: Double): String {
        val lon = (longitude + 180.0).coerceIn(0.0, 359.999999)
        val lat = (latitude + 90.0).coerceIn(0.0, 179.999999)
        val fieldLon = (lon / 20.0).toInt()
        val fieldLat = (lat / 10.0).toInt()
        val squareLon = ((lon % 20.0) / 2.0).toInt()
        val squareLat = (lat % 10.0).toInt()
        val subLon = (((lon % 2.0) / 2.0) * 24.0).toInt().coerceIn(0, 23)
        val subLat = ((lat % 1.0) * 24.0).toInt().coerceIn(0, 23)
        return buildString {
            append(('A'.code + fieldLon).toChar())
            append(('A'.code + fieldLat).toChar())
            append(squareLon)
            append(squareLat)
            append(('A'.code + subLon).toChar())
            append(('A'.code + subLat).toChar())
        }
    }

    fun toCoordinates(locator: String): Pair<Double, Double>? {
        val value = locator.trim().uppercase()
        if (value.length != 4 && value.length != 6) return null
        if (value[0] !in 'A'..'R' || value[1] !in 'A'..'R' ||
            value[2] !in '0'..'9' || value[3] !in '0'..'9') return null
        if (value.length == 6 && (value[4] !in 'A'..'X' || value[5] !in 'A'..'X')) return null
        var lon = (value[0] - 'A') * 20.0 - 180.0 + (value[2].digitToInt() * 2.0)
        var lat = (value[1] - 'A') * 10.0 - 90.0 + value[3].digitToInt()
        if (value.length == 6) {
            lon += (value[4] - 'A') * (2.0 / 24.0)
            lat += (value[5] - 'A') * (1.0 / 24.0)
            lon += (2.0 / 24.0) / 2.0
            lat += (1.0 / 24.0) / 2.0
        } else {
            lon += 1.0
            lat += 0.5
        }
        return lat to lon
    }
}
