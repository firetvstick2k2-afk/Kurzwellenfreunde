package de.kurzwellenfreunde.app

import android.os.Bundle
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import android.content.SharedPreferences
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { KurzwellenfreundeTheme { KurzwellenfreundeApp() } }
    }
    override fun onResume() {
        super.onResume()
        DxRadarScheduler.synchronize(applicationContext)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) { SenderReminderAlarm.reschedule(applicationContext) }
    }
}

private val RadioColors = darkColorScheme(
    primary = Color(0xFF087BFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF102B4C),
    onPrimaryContainer = Color(0xFFB8DCFF),
    secondary = Color(0xFF35A1FF),
    onSecondary = Color(0xFF04101F),
    secondaryContainer = Color(0xFF142B46),
    onSecondaryContainer = Color(0xFFD4E9FF),
    tertiary = Color(0xFF80C5FF),
    background = Color(0xFF05070D),
    surface = Color(0xFF101C30),
    surfaceVariant = Color(0xFF17263B),
    onBackground = Color(0xFFF2F7FF),
    onSurface = Color(0xFFF2F7FF),
    onSurfaceVariant = Color(0xFFB9C9DC),
    outline = Color(0xFF45617F)
)

@Composable
private fun KurzwellenfreundeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RadioColors, content = content)
}

private enum class AppTab(val label: String) {
    HOME("Start"), BAND_MONITOR("HF"), LIVE("LIVE"), SEARCH("Sender"),
    LOGBOOK("Logbuch"), ANTENNA("Antenne"), TEF("TEF6686"), GALAXY("Galaxy OS"), MORE("Mehr")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KurzwellenfreundeApp() {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    if (showSplash) {
        SplashScreen(onContinue = { showSplash = false })
        return
    }
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var logPrefill by remember { mutableStateOf<SenderScheduleEntry?>(null) }
    var tefPrefill by remember { mutableStateOf<TefLogSelection?>(null) }
    var galaxyPrefill by remember { mutableStateOf<GalaxyRadioState?>(null) }
    val openLog: (SenderScheduleEntry) -> Unit = { entry -> tefPrefill=null; galaxyPrefill=null; logPrefill = entry; selectedTab = AppTab.LOGBOOK }
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("kurzwellenfreunde_settings", Context.MODE_PRIVATE)
    }
    var offlineMode by remember {
        mutableStateOf(preferences.getBoolean("offline_mode", false))
    }

    val revision = rememberPreferenceRevision(preferences)
    val autoRefresh = remember(revision) { preferences.getBoolean("startup_refresh_enabled", true) }
    val radarSettings = remember(revision) { RadarSettings.read(preferences) }
    LaunchedEffect(offlineMode, radarSettings.enabled, radarSettings.interval, radarSettings.bands) {
        DxRadarScheduler.synchronize(context.applicationContext)
    }
    val gpsEnabled = remember(revision) { preferences.getBoolean("live_gps_auto_enabled", false) }
    val tropoEnabled = remember(revision) { preferences.getBoolean("vhf_tropo_enabled", false) }
    val appContext = context.applicationContext
    val bandRepo = remember { BandOpeningRepository(appContext) }
    val vhfRepo = remember { VhfDxRepository(appContext) }
    val region = remember(revision) { vhfRepo.region() }
    var startupMessage by remember { mutableStateOf("Sendeplandaten noch nicht geprüft.") }
    var manualStartupRevision by remember { mutableStateOf(0) }
    var handledStartupRevision by remember { mutableStateOf(0) }
    var handledVhfRevision by remember { mutableStateOf(0) }
    var gpsPending by remember { mutableStateOf(gpsEnabled) }
    var gpsMessage by remember { mutableStateOf("Gespeicherter Standort wird verwendet.") }
    var showCallsign by rememberSaveable { mutableStateOf(!preferences.getBoolean("callsign_setup_seen", false)) }
    DisposableEffect(bandRepo) { onDispose { bandRepo.close() } }

    // One foreground location fix per app start (or newly enabled consent).
    LaunchedEffect(gpsEnabled) {
        gpsPending = gpsEnabled
        if (!gpsEnabled) {
            gpsMessage = "GPS-Automatik aus · gespeicherter Standort."
            return@LaunchedEffect
        }
        try {
            val granted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                gpsMessage = "Keine GPS-Freigabe · gespeicherter Standort."
                return@LaunchedEffect
            }
            gpsMessage = "GPS-Standort wird einmalig ermittelt …"
            fun locationState() = listOf("location_type", "location_value", "location_latitude", "location_longitude")
                .map { preferences.getString(it, null) }
            val before = locationState()
            val location = withTimeoutOrNull(15000L) {
                suspendCancellableCoroutine<android.location.Location?> { continuation ->
                    val cancellation = android.os.CancellationSignal()
                    continuation.invokeOnCancellation { cancellation.cancel() }
                    readCurrentLocation(context, cancellation) { fix -> if (continuation.isActive) continuation.resume(fix) }
                }
            }
            if (location != null && preferences.getBoolean("live_gps_auto_enabled", false) && locationState() == before) {
                val grid = Maidenhead.fromCoordinates(location.latitude, location.longitude)
                preferences.edit().putString("live_gps_locator", grid)
                    .putString("location_type", "gps").putString("location_value", grid)
                    .putString("location_locator_input", grid)
                    .putString("location_latitude", location.latitude.toString())
                    .putString("location_longitude", location.longitude.toString()).apply()
                gpsMessage = "GPS-QTH beim Start aktualisiert. Keine Hintergrund-Ortung."
            } else gpsMessage = "Gespeicherter oder manuell gewählter Standort bleibt erhalten."
        } finally { gpsPending = false }
    }

    // Kick off existing data sources independently; no screen has to be opened first.
    LaunchedEffect(offlineMode, autoRefresh, manualStartupRevision) {
        if (offlineMode) { startupMessage = "Offline · lokale Daten"; bandRepo.refresh(true, force = false); return@LaunchedEffect }
        val force = manualStartupRevision != handledStartupRevision
        if (!autoRefresh && !force) { startupMessage = "Startautomatik ausgeschaltet."; return@LaunchedEffect }
        startupMessage = "Sendepläne werden geprüft …"
        handledStartupRevision = manualStartupRevision
        bandRepo.refresh(false, force = force)
        supervisorScope {
            launch {
                try {
                    val aoki = SenderScheduleRepository.refreshAoki(appContext, force = force)
                    val hfcc = SenderScheduleRepository.refreshHfcc(appContext, force = force)
                    val eibi = SenderScheduleRepository.downloadEiBi(appContext, force = force)
                    val ok = listOf(aoki, hfcc, eibi).count { it.success }
                    startupMessage = "$ok von 3 Sendeplänen erfolgreich geprüft." +
                        if (ok < 3) " Fehlgeschlagene Abrufe behalten ihren lokalen Stand." else ""
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { startupMessage = "Sendeplanprüfung nicht vollständig · lokale Daten bleiben erhalten." }
            }
            launch { SpaceWeatherRepository.refresh(appContext, force = force) }
        }
    }
    LaunchedEffect(offlineMode, autoRefresh, region, tropoEnabled, gpsPending, manualStartupRevision) {
        val force = manualStartupRevision != handledVhfRevision
        if (!offlineMode && (autoRefresh || force) && !gpsPending) {
            handledVhfRevision = manualStartupRevision
            vhfRepo.refresh(false, region, tropoEnabled, force)
        }
    }

    val startupGpsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        preferences.edit().putBoolean("live_gps_auto_enabled", granted).apply()
    }
    var initialTropo by rememberSaveable { mutableStateOf(preferences.getBoolean("vhf_tropo_enabled", true)) }
    if (showCallsign) CallsignDialog(preferences, onClose = { showCallsign = false })
    else if (!remember(revision) { preferences.getBoolean("location_explanation_shown", false) }) {
        fun declineGps(keepWeather: Boolean) {
            preferences.edit().putBoolean("location_explanation_shown", true)
                .putBoolean("live_gps_auto_enabled", false).putBoolean("vhf_tropo_enabled",keepWeather).apply()
        }
        AlertDialog(onDismissRequest = { declineGps(false) }, title = { Text("Standort und regionale Prognose") },
            text = {
                Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text("Beim Appstart einmal den GPS-Standort und Maidenhead-QTH bestimmen? Keine dauerhafte Ortung. Du kannst einen Locator oder eine PLZ auch manuell eintragen.")
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Regionale Tropo-Prognose",fontWeight=FontWeight.Bold)
                            Text("Bei aktivierter Wetterprognose geht der gespeicherte QTH auf ganze Grad gerundet an Open-Meteo. Du kannst dies jederzeit im DX-Radar abschalten.",
                                style=MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked=initialTropo,onCheckedChange={initialTropo=it})
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    preferences.edit().putBoolean("location_explanation_shown", true).putBoolean("vhf_tropo_enabled",initialTropo).apply()
                    val granted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (granted) preferences.edit().putBoolean("live_gps_auto_enabled", true).apply()
                    else startupGpsPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }) { Text("GPS erlauben") }
            },
            dismissButton = { TextButton(onClick = { declineGps(initialTropo) }) { Text("Ohne GPS") } })
    }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("Kurzwellenfreunde", fontWeight = FontWeight.Bold)
                    Text(
                        if (offlineMode) "Offline-Datenmodus" else "Online-Live-Suche",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            })
        },
        bottomBar = {
            NavigationBar {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val navScroll = rememberScrollState()
                    val density = LocalDensity.current
                    val measurer = rememberTextMeasurer()
                    val labelStyle = MaterialTheme.typography.labelMedium
                    val widestLabel = AppTab.entries.maxOf { measurer.measure(AnnotatedString(it.label), style=labelStyle, maxLines=1).size.width }
                    val labelWidth = with(density) { widestLabel.toDp() }
                    val itemWidth = maxOf(72.dp, labelWidth + 18.dp, maxWidth / AppTab.entries.size.toFloat())
                    val itemPx = with(density) { itemWidth.roundToPx() }
                    val viewportPx = with(density) { maxWidth.roundToPx() }
                    LaunchedEffect(selectedTab,itemPx,viewportPx) {
                        val left = selectedTab.ordinal * itemPx
                        val right = left + itemPx
                        val target = when {
                            left < navScroll.value -> left
                            right > navScroll.value + viewportPx -> right - viewportPx
                            else -> navScroll.value
                        }
                        if (target != navScroll.value) navScroll.animateScrollTo(target.coerceIn(0,navScroll.maxValue))
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(navScroll)) {
                        AppTab.entries.forEach { tab ->
                            val icon = when (tab) {
                                AppTab.HOME -> Icons.Filled.Home
                                AppTab.SEARCH -> Icons.Filled.Search
                                AppTab.BAND_MONITOR -> Icons.Filled.Public
                                AppTab.LIVE -> Icons.Filled.RssFeed
                                AppTab.LOGBOOK -> Icons.Filled.MenuBook
                                AppTab.ANTENNA -> Icons.Filled.Build
                                AppTab.TEF -> Icons.Filled.Radio
                                AppTab.GALAXY -> Icons.Filled.SmartToy
                                AppTab.MORE -> Icons.Filled.Settings
                            }
                            val selected=selectedTab==tab
                            val tint=if(selected)MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                Modifier.width(itemWidth).selectable(selected=selected, role=Role.Tab, onClick={selectedTab=tab})
                                    .padding(vertical=10.dp),
                                horizontalAlignment=Alignment.CenterHorizontally,
                                verticalArrangement=Arrangement.spacedBy(4.dp)
                            ) {
                                Box(Modifier.width(56.dp).height(32.dp)
                                    .background(if(selected)MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,RoundedCornerShape(18.dp)),
                                    contentAlignment=Alignment.Center) {
                                    Icon(icon,contentDescription=null,modifier=Modifier.size(24.dp),tint=tint)
                                }
                                Text(tab.label,style=labelStyle,color=tint,maxLines=1,softWrap=false,textAlign=TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            when (selectedTab) {
                AppTab.HOME -> HomeScreen(
                    offlineMode,
                    onOpenSearch = { selectedTab = AppTab.SEARCH },
                    onOpenLogbook = { selectedTab = AppTab.LOGBOOK }
                )
                AppTab.SEARCH -> SenderSearchScreen(offlineMode, openLog)
                AppTab.LIVE -> LiveOnAirScreen(offlineMode, gpsPending, gpsMessage, revision, openLog)
                AppTab.BAND_MONITOR -> BandOpeningMonitorScreen(offlineMode, bandRepo)
                AppTab.LOGBOOK -> RadioLogbookScreen(logPrefill,tefPrefill,galaxyPrefill) { logPrefill = null;tefPrefill=null;galaxyPrefill=null }
                AppTab.TEF -> TefDxScreen(preferences.getString("location_value","").orEmpty().takeIf{
                    preferences.getString("location_type","") in listOf("gps","locator")
                }.orEmpty(),offlineMode=offlineMode,onLog={selection->logPrefill=null;galaxyPrefill=null;tefPrefill=selection;selectedTab=AppTab.LOGBOOK})
                AppTab.GALAXY -> GalaxyOsScreen(onLog={observation->logPrefill=null;tefPrefill=null;galaxyPrefill=observation;selectedTab=AppTab.LOGBOOK})
                AppTab.ANTENNA -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Antenne",fontSize=26.sp,fontWeight=FontWeight.Bold)
                    AntennaCalculatorCard(initiallyExpanded = true)
                    LocatorCalculatorCard()
                }
                AppTab.MORE -> MoreScreen(offlineMode, startupMessage, onRefreshAll = { manualStartupRevision++ }, onOpenLogbook = { selectedTab = AppTab.LOGBOOK }) {
                    offlineMode = it
                    preferences.edit().putBoolean("offline_mode", it).apply()
                }
            }
        }
    }
}

@Composable
private fun SplashScreen(onContinue: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(5000)
        onContinue()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(onClick = onContinue),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.kurzwellenfreunde_splash),
            contentDescription = "Kurzwellenfreunde – Weltraum und Radioteleskope",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
        ShootingStarOverlay()
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "TIPPE ZUM STARTEN",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
            Text(
                "Automatischer Start nach 5 Sekunden",
                color = Color(0xFF80C5FF),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ShootingStarOverlay() {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(900)
        progress.animateTo(1f, animationSpec = tween(durationMillis = 520))
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        if (progress.value < 1f) {
            val p = progress.value
            val start = Offset(size.width * 0.78f, size.height * 0.17f)
            val end = Offset(size.width * 0.53f, size.height * 0.09f)
            val current = Offset(
                start.x + (end.x - start.x) * p,
                start.y + (end.y - start.y) * p
            )
            val tail = Offset(current.x + size.width * 0.075f, current.y + size.height * 0.025f)
            drawLine(
                color = Color(0x66087BFF),
                start = tail,
                end = current,
                strokeWidth = 12.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFECFAFF),
                start = tail,
                end = current,
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun HomeScreen(
    offlineMode: Boolean,
    onOpenSearch: () -> Unit,
    onOpenLogbook: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Guten Empfang!", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Dein Begleiter für Kurzwelle, SWL, Amateurfunk und CB-Funk.")
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Wer sendet gerade?", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text(if (offlineMode) "Lokale Datenbank ausgewählt." else "Online-Live-Suche ist aktiviert.")
                Button(onClick = onOpenSearch, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Search, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Frequenz suchen")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoTile("Ausbreitung", "Bandbedingungen", Modifier.weight(1f))
            InfoTile("Logbuch", "Empfang & QSOs", Modifier.weight(1f))
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Dein Funk-Tagebuch", fontWeight = FontWeight.Bold)
                Text("Halte gehörte Sender und Gespräche im CB- oder Amateurfunk fest.")
                Button(onClick = onOpenLogbook) { Text("Zum Logbuch") }
            }
        }
        Text("Weitere Funktionen kommen Schritt für Schritt dazu.", color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun InfoTile(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SenderSearchScreen(offlineMode: Boolean, onLog: (SenderScheduleEntry)->Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var showSearchMap by rememberSaveable { mutableStateOf(false) }
    var searchMapInitial by remember { mutableStateOf<SenderScheduleEntry?>(null) }
    var searchReminder by remember { mutableStateOf<SenderScheduleEntry?>(null) }
    var selectedBand by rememberSaveable { mutableStateOf("Alle") }
    var languageFilter by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SenderScheduleEntry>>(emptyList()) }
    var message by rememberSaveable { mutableStateOf("Sendeplan wird beim Öffnen geladen. Suche nach Frequenz, Sender, Land, Sprache oder Zielgebiet.") }
    var source by rememberSaveable { mutableStateOf("EiBi · noch nicht geladen") }
    var loading by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bands = listOf("Alle", "120m", "90m", "75m", "60m", "49m", "41m", "31m", "25m", "22m", "19m", "16m", "15m", "13m", "11m")

    fun runSearch(searchText: String) {
        if (loading) return
        loading = true
        scope.launch {
            try {
                val result = SenderScheduleRepository.search(context, searchText, offlineMode, selectedBand, languageFilter.trim())
                results = result.entries
                message = result.message
                source = result.source
            } catch (error: Exception) {
                message = "Suche fehlgeschlagen: ${error.message ?: "unbekannter Fehler"}"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(offlineMode) {
        runSearch("")
    }
    searchReminder?.let{SenderReminderDialog(it){searchReminder=null}}
    if(showSearchMap) {
        StationMapScreen(results,searchMapInitial,onBack={showSearchMap=false},onLog=onLog)
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Kurzwellen-Suche", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Weltweiter Sendeplan mit Live-Aktualisierung und Offline-Datenbestand.")
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Frequenz (kHz) oder Sender") },
            placeholder = { Text("z. B. 6070 · BBC · Deutschland") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
        )
        OutlinedTextField(
            value = languageFilter,
            onValueChange = { languageFilter = it.take(3).uppercase() },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Sprachcode (optional, z. B. D oder E)") },
            singleLine = true
        )
        Text("Kurzwellenband", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            bands.forEach { band ->
                FilterChip(
                    selected = selectedBand == band,
                    onClick = { selectedBand = band },
                    label = { Text(band) }
                )
            }
        }
        Button(
            enabled = !loading,
            onClick = { runSearch(query) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(if (loading) "Sendeplan wird geladen …" else "Suchen")
        }
        OutlinedButton(
            enabled = !loading,
            onClick = { query = ""; runSearch("") },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(if (offlineMode) "Jetzt auf Sendung (Offline-Daten)" else "Live aktualisieren · Jetzt auf Sendung")
        }
        OutlinedButton(onClick={searchMapInitial=null;showSearchMap=true},enabled=results.any{WorldMapMath.point(it)!=null},modifier=Modifier.fillMaxWidth()){Text("Weltkarte · Senderstandorte")}
        Text(source, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Text(message, modifier = Modifier.padding(16.dp))
        }
        results.forEach { entry ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(entry.station, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("%.1f kHz · %s UTC · %s".format(entry.frequencyKHz, entry.timeUtc, entry.days.ifBlank { "täglich/ohne Angabe" }))
                    if (entry.source == "HFCC") {
                        Text("Verwaltungscode: ${entry.country} · Sprache: ${entry.language} · Ziel: ${entry.target}")
                        Text("Veranstaltercode: ${entry.station} · Standortcode: ${entry.transmitter}", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Land: ${entry.country} · Sprache: ${entry.language} · Ziel: ${entry.target}")
                        Text("Senderstandort: ${entry.transmitter}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Datenquelle: ${entry.source}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    if (entry.remarks.isNotBlank()) Text("Hinweis: ${entry.remarks}", style = MaterialTheme.typography.bodySmall)
                    Text(if (entry.timeUtc.isNotBlank()) "Laut Sendeplan aktiv/geplant – tatsächlicher Empfang nicht garantiert." else "Sendeplan-Eintrag", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onLog(entry) }) { Text("＋ Ins Logbuch") }
                        if(WorldMapMath.point(entry)!=null) TextButton(onClick={searchMapInitial=entry;showSearchMap=true}){Text("Karte")}
                        TextButton(onClick={searchReminder=entry}){Text("Wecker")}
                    }
                }
            }
        }
        Text(
            if (offlineMode) "Offline-Modus: Es werden gespeicherte EiBi-Daten verwendet."
            else "Online-Modus: Der aktuell integrierte EiBi-Datenbestand wird abgerufen und lokal gespeichert. Weitere Quellen folgen nach geprüfter Integration.",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall
        )
        Text("Die Live-Anzeige basiert auf veröffentlichten Sendezeiten (UTC), nicht auf einer Messung des tatsächlichen Funksignals.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LiveOnAirScreen(offlineMode: Boolean, gpsPending: Boolean, gpsMessage: String, preferenceRevision: Int, onLog: (SenderScheduleEntry)->Unit) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("kurzwellenfreunde_settings", Context.MODE_PRIVATE)
    }
    val locationLabel = remember(preferenceRevision) {
        when (prefs.getString("location_type", "")) {
            "locator", "gps" -> "QTH: ${prefs.getString("location_value", "")}"
            "postal" -> "PLZ: ${prefs.getString("location_value", "")}"
            else -> "QTH: —"
        }
    }
    val locationKey = remember(preferenceRevision) {
        listOf("location_type", "location_value", "location_latitude", "location_longitude", "aoki_last_success", "eibi_last_success").map { prefs.getString(it, null) }
    }
    var refreshRevision by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var lastUpdate by rememberSaveable { mutableStateOf("Wird beim Öffnen geladen") }
    var scheduledCount by remember { mutableStateOf<Int?>(null) }
    var liveEntries by remember { mutableStateOf<List<SenderScheduleEntry>>(emptyList()) }
    var sourceLabel by rememberSaveable { mutableStateOf("Sendeplandaten werden geladen") }
    var status by remember { mutableStateOf("") }
    var spaceWeather by remember { mutableStateOf<SpaceWeatherSnapshot?>(null) }
    var hfcastForecasts by remember { mutableStateOf<List<HfcastPathForecast>>(emptyList()) }
    var hfcastForecastStatus by remember { mutableStateOf("Persönliche HFcast-Prognose wird vorbereitet.") }
    var selectedBandId by rememberSaveable { mutableStateOf<String?>(null) }
    var showLiveMap by rememberSaveable { mutableStateOf(false) }
    var liveMapInitial by remember { mutableStateOf<SenderScheduleEntry?>(null) }
    var liveReminder by remember { mutableStateOf<SenderScheduleEntry?>(null) }
    var bandsExpanded by rememberSaveable { mutableStateOf(false) }
    var forecastExpanded by rememberSaveable { mutableStateOf(false) }
    var dataDetailsExpanded by rememberSaveable { mutableStateOf(false) }
    var weatherExpanded by rememberSaveable { mutableStateOf(false) }
    val groupedEntries = remember(liveEntries) { ScheduleFrequencyBands.groupLive(liveEntries) }
    val selectedBand = groupedEntries.firstOrNull { it.band.id == selectedBandId }

    suspend fun refreshSchedule(force: Boolean) {
        if (loading) return
        loading = true
        try {
            // Retain every active schedule row. Band selection only affects the lazy UI.
            val cached = SenderScheduleRepository.search(context, "", true, limitResults = false, preferLiveCache = true)
            liveEntries = cached.entries
            scheduledCount = cached.entries.size
            sourceLabel = cached.source
            spaceWeather = SpaceWeatherRepository.refresh(context, offline = true)
            val result = if (offlineMode) cached else SenderScheduleRepository.search(context, "", false,
                limitResults = false, forceRefresh = force)
            liveEntries = result.entries
            scheduledCount = result.entries.size
            sourceLabel = result.source
            status = if (result.entries.isEmpty()) result.message else ""
            if (!offlineMode) spaceWeather = SpaceWeatherRepository.refresh(context, force = force)
            hfcastForecasts = emptyList()
            hfcastForecastStatus = "Persönliche HFcast-Prognose wird berechnet …"
            val receiverLatitude = prefs.getString("location_latitude", null)?.toDoubleOrNull()
            val receiverLongitude = prefs.getString("location_longitude", null)?.toDoubleOrNull()
            val forecast = HfcastForecastRepository.predictActiveEntries(
                result.entries,
                receiverLatitude,
                receiverLongitude,
                onProgress = { processed, total ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        hfcastForecastStatus = "Truecast berechnet die Empfangswege: $processed von $total. Bitte kurz warten …"
                    }
                }
            )
            hfcastForecasts = forecast.forecasts
            hfcastForecastStatus = forecast.message
            lastUpdate = java.time.LocalTime.now(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            status = "Aktualisierung nicht möglich: ${error.message ?: "Verbindung prüfen"}"
            hfcastForecastStatus = "Prognose konnte nicht aktualisiert werden."
        } finally {
            loading = false
        }
    }

    val refreshInputs by rememberUpdatedState(Triple(gpsPending, locationKey, refreshRevision))
    LaunchedEffect(offlineMode) {
        var handledManualRevision = refreshRevision
        snapshotFlow { refreshInputs }.collectLatest { (pending, _, manualRevision) ->
            if (pending) {
                hfcastForecasts = emptyList()
                hfcastForecastStatus = "Warte auf den GPS-Standort …"
            } else {
                val force = manualRevision != handledManualRevision
                handledManualRevision = manualRevision
                refreshSchedule(force)
                while (true) {
                    delay(15 * 60 * 1000L)
                    refreshSchedule(false)
                }
            }
        }
    }

    liveReminder?.let{SenderReminderDialog(it){liveReminder=null}}
    if(showLiveMap) {
        StationMapScreen(liveEntries,liveMapInitial,onBack={showLiveMap=false},onLog=onLog)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item("live-header") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF102B4C))
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(9.dp).background(Color(0xFF36D17C), androidx.compose.foundation.shape.CircleShape))
                        Text("LIVE ON AIR", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
                            color = Color.White, modifier = Modifier.weight(1f))
                        Text(locationLabel, color = Color(0xFFB8DCFF),
                            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(scheduledCount?.let { "$it Sendungen aktuell laut Sendeplan aktiv" }
                        ?: "Aktive Sendungen werden geladen …", fontWeight = FontWeight.SemiBold)
                    if (status.isNotBlank()) {
                        Text(status, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (gpsPending) "GPS wird ermittelt …" else if (loading) "Aktualisiere …" else "Stand: $lastUpdate · AUTO",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD4E9FF), modifier = Modifier.weight(1f))
                        TextButton(onClick = { dataDetailsExpanded = !dataDetailsExpanded }) {
                            Text(if (dataDetailsExpanded) "Details −" else "Details +")
                        }
                    }
                    if (dataDetailsExpanded) {
                        Text("Quelle: $sourceLabel", style = MaterialTheme.typography.bodySmall)
                        Text(gpsMessage, style = MaterialTheme.typography.bodySmall)
                        if (!prefs.getBoolean("live_gps_auto_enabled", false)) {
                            Text("GPS-Automatik aus · Mehr → Standort", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Sendeplan-Treffer sind keine gemessenen Live-Signale. Automatische Prüfung alle 15 Minuten.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item("live-top-five") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Top 5 stärkste Sender", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text("Empfangsprognose · Truecast", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (hfcastForecasts.isEmpty()) {
                        Text(hfcastForecastStatus, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val currentHour = java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).hour
                    hfcastForecasts.forEachIndexed { index, forecast ->
                        androidx.compose.material3.HorizontalDivider()
                        val current = forecast.valueAt(currentHour)
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}. ${forecast.entry.station}", fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f))
                            Text(String.format(java.util.Locale.US, "%.1f kHz", forecast.entry.frequencyKHz),
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(current?.let {
                            "${String.format(java.util.Locale.US, "%.0f", it.reliability * 100.0)} % Zuverlässigkeit · " +
                                "${String.format(java.util.Locale.US, "%.1f", it.snrDb)} dB SNR (6 kHz)"
                        } ?: "Kein gültiger Modellwert für diese UTC-Stunde.",
                            style = MaterialTheme.typography.bodySmall)
                        if (forecastExpanded) {
                            Text(forecast.hourlyValues.joinToString("   ") {
                                "${it.hourUtc.toString().padStart(2, '0')}h " +
                                    "${String.format(java.util.Locale.US, "%.0f", it.reliability * 100.0)}%"
                            }, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (hfcastForecasts.isNotEmpty()) {
                        TextButton(onClick = { forecastExpanded = !forecastExpanded }) {
                            Text(if (forecastExpanded) "24h-Prognose zuklappen" else "24h-Prognose aufklappen")
                        }
                    }
                    if (forecastExpanded) {
                        Text(hfcastForecastStatus, style = MaterialTheme.typography.labelSmall)
                        Text("Modellwerte, keine bestätigten Live-Signale. AOKI-Senderkoordinaten und -Leistung; gespeicherter QTH; 6 kHz AM-Bandbreite, 10 dB erforderliches SNR darin; man-made Rauschmodell −150 dBW bei 3 MHz.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item("live-band-selector") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${scheduledCount ?: 0} aktive Sendungen", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                OutlinedButton(onClick={liveMapInitial=null;showLiveMap=true},enabled=liveEntries.any{WorldMapMath.point(it)!=null},
                    modifier=Modifier.fillMaxWidth()){Text("Weltkarte · Senderstandorte")}
                OutlinedButton(
                    onClick = { bandsExpanded = !bandsExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (bandsExpanded) "Band auswählen" else selectedBand?.band?.title ?: "Frequenzband auswählen",
                            fontWeight = FontWeight.Bold)
                        selectedBand?.let {
                            Text("${it.band.rangeLabel} · ${it.entries.size} Sendungen", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Icon(if (bandsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (bandsExpanded) "Bandauswahl zuklappen" else "Bandauswahl aufklappen")
                }
                OutlinedButton(
                    onClick = { refreshRevision += 1 },
                    enabled = !loading && !gpsPending,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (loading) "Aktualisiere …" else "Aktualisieren")
                }
            }
        }
        if (bandsExpanded) {
            items(groupedEntries, key = { "band-${it.band.id}" }) { group ->
                OutlinedButton(
                    onClick = {
                        selectedBandId = group.band.id
                        bandsExpanded = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(group.band.title, fontWeight = FontWeight.Bold)
                        Text(group.band.rangeLabel, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(group.entries.size.toString())
                }
            }
        } else if (selectedBand != null) {
            item("live-band-heading") {
                Text("${selectedBand.band.title} · ${selectedBand.entries.size} Sendungen",
                    fontWeight = FontWeight.Bold)
                if (selectedBand.entries.isEmpty()) {
                    Text("In diesem Band ist momentan keine Sendung geplant.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            // No display limit: Compose creates only the visible rows.
            items(selectedBand.entries) { entry -> LiveScheduleCard(entry, onLog, { chosen -> liveMapInitial=chosen;showLiveMap=true }, { liveReminder=it }) }
        } else {
            item("live-select-hint") {
                Text("Band wählen, um alle aktuellen Sendungen darin anzuzeigen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item("live-space-weather") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { weatherExpanded = !weatherExpanded }, modifier = Modifier.fillMaxWidth()) {
                        Text("Weltraumwetter · NOAA SWPC", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Icon(if (weatherExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (weatherExpanded) "Weltraumwetter zuklappen" else "Weltraumwetter aufklappen")
                    }
                    if (weatherExpanded) {
                        val weather = spaceWeather
                        if (weather == null) {
                            Text("Noch keine Weltraumwetterdaten verfügbar.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("Solarflux (10,7 cm)", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(weather.solarFlux?.toString() ?: "—", fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Planetarer Kp-Index", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(weather.kp?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "—",
                                        fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(listOfNotNull(weather.solarFluxTime?.let { "Flux: $it" }, weather.kpTime?.let { "Kp: $it" }).joinToString(" · "), style = MaterialTheme.typography.labelSmall)
                            Text(weather.message, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Globale Indizes – keine individuelle Empfangs- oder Senderprognose.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveScheduleCard(entry: SenderScheduleEntry, onLog: (SenderScheduleEntry)->Unit, onMap:(SenderScheduleEntry)->Unit, onReminder:(SenderScheduleEntry)->Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(entry.station.ifBlank { "Unbekannter Sender" },
                    fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    modifier = Modifier.weight(1f))
                Text(String.format(java.util.Locale.US, "%.1f kHz", entry.frequencyKHz),
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Text("UTC: ${entry.timeUtc}" +
                (if (entry.days.isNotBlank()) " · Tage: ${entry.days}" else ""),
                style = MaterialTheme.typography.bodySmall)
            val details = listOf(
                entry.country.takeIf { it.isNotBlank() }?.let { "Land: $it" },
                entry.language.takeIf { it.isNotBlank() }?.let { "Sprache: $it" },
                entry.target.takeIf { it.isNotBlank() }?.let { "Zielgebiet: $it" },
                entry.transmitter.takeIf { it.isNotBlank() }?.let { "Senderstandort: $it" }
            ).filterNotNull()
            if (details.isNotEmpty()) {
                Text(details.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Empfang noch nicht bewertet", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onLog(entry) }) { Text("＋ Ins Logbuch") }
                if(WorldMapMath.point(entry)!=null) TextButton(onClick={onMap(entry)}){Text("Karte")}
                TextButton(onClick={onReminder(entry)}){Text("Wecker")}
            }
        }
    }
}

@Composable
private fun PropagationScreen() {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Ausbreitung", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Die wichtigsten HF-Informationen an einem Ort.")
        listOf(
            "Sonnenaktivität" to "SFI, Sonnenflecken und solare Daten",
            "Geomagnetik" to "Kp- und A-Index",
            "Ausbreitung" to "MUF, FOT und Bandbedingungen",
            "Bandübersicht" to "160 m bis 10 m"
        ).forEach { item ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.first, fontWeight = FontWeight.Bold)
                    Text(item.second)
                    Text("Datenquelle wird noch angebunden", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun MoreScreen(offlineMode: Boolean, startupMessage: String, onRefreshAll: () -> Unit, onOpenLogbook: () -> Unit, onOfflineModeChanged: (Boolean) -> Unit) {
    var downloadStatus by rememberSaveable { mutableStateOf("") }
    var isDownloading by rememberSaveable { mutableStateOf(false) }
    var hfccDownloadStatus by rememberSaveable { mutableStateOf("") }
    var isHfccDownloading by rememberSaveable { mutableStateOf(false) }
    var aokiDownloadStatus by rememberSaveable { mutableStateOf("") }
    var isAokiDownloading by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("kurzwellenfreunde_settings", Context.MODE_PRIVATE) }
    val revision = rememberPreferenceRevision(prefs)
    val savedStatus = remember(revision) { SenderScheduleRepository.eiBiDownloadStatus(context) }
    val savedHfccStatus = remember(revision) { SenderScheduleRepository.hfccDownloadStatus(context) }
    val savedAokiStatus = remember(revision) { SenderScheduleRepository.aokiDownloadStatus(context) }
    var editCallsign by rememberSaveable { mutableStateOf(false) }
    if (editCallsign) CallsignDialog(prefs, onClose = { editCallsign = false })

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Mehr", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Einstellungen und weitere Funkwerkzeuge.")
        DxRadarCard(offlineMode)
        SenderReminderCard()
        var hfcastStatus by rememberSaveable { mutableStateOf("Native HFcast wird geprüft …") }
        var hfcastProbeStatus by rememberSaveable { mutableStateOf("JNI-Aufruf noch nicht getestet.") }
        LaunchedEffect(Unit) {
            hfcastStatus = if (!NativePropagationEngine.isAvailable) {
                "Nicht verfügbar – die App läuft ohne HFcast weiter."
            } else {
                NativePropagationEngine.engineVersion()?.let { "Geladen · $it" }
                    ?: "Bibliothek geladen, Versionsabfrage fehlgeschlagen."
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("HFcast · Native Engine", fontWeight = FontWeight.Bold)
                Text(
                    hfcastStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Deterministischer Schnittstellentest mit zwei Kurzwellenfrequenzen. Die Testdaten sind keine persönliche Empfangsprognose.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    hfcastProbeStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    enabled = NativePropagationEngine.isAvailable,
                    onClick = {
                        val utc = java.util.Calendar.getInstance(
                            java.util.TimeZone.getTimeZone("UTC")
                        )
                        val request = JSONObject()
                            .put("itshfbc", "<embedded>")
                            .put("fromLabel", "London · HFcast-Test")
                            .put("fromLat", 51.5074)
                            .put("fromLon", -0.1278)
                            .put("toLabel", "New York · HFcast-Test")
                            .put("toLat", 40.7128)
                            .put("toLon", -74.0060)
                            .put("year", utc.get(java.util.Calendar.YEAR))
                            .put("month", utc.get(java.util.Calendar.MONTH) + 1)
                            .put("ssn", 100.0)
                            .put("watts", 100.0)
                            .put("bands", JSONArray().put(7.1).put(14.2))
                            .put("requiredSnrDb", 10.0)
                            .put("noiseDbw", 150.0)

                        hfcastProbeStatus = NativePropagationEngine.predict(request)?.let { result ->
                            when {
                                result.has("error") ->
                                    "JNI-Rundlauf erfolgreich · HFcast-Eingabefehler: ${result.optString("error")}"
                                result.optJSONArray("cells") == null ||
                                    result.optJSONArray("mufByHour")?.length() != 24 ->
                                    "JNI-Rundlauf erfolgreich · Antwort unvollständig: Prognosedaten fehlen."
                                else -> {
                                    val cells = result.optJSONArray("cells")!!.length()
                                    "HFcast-Testprognose erfolgreich · $cells Frequenz-/Stundenwerte · 24 MUF-Stunden."
                                }
                            }
                        } ?: "JNI-Aufruf fehlgeschlagen oder native Bibliothek nicht verfügbar."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("HFcast-Testprognose berechnen")
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Offline-Modus", fontWeight = FontWeight.Bold)
                    Text(
                        if (offlineMode) "Nur heruntergeladene lokale Daten verwenden."
                        else "Online-Live-Suche verwenden (Standard).",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(checked = offlineMode, onCheckedChange = onOfflineModeChanged)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Daten beim Appstart aktualisieren", fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Automatisch nachladen, wenn Daten abgelaufen sind", modifier = Modifier.weight(1f))
                    Switch(checked = remember(revision) { prefs.getBoolean("startup_refresh_enabled", true) },
                        onCheckedChange = { prefs.edit().putBoolean("startup_refresh_enabled", it).apply() })
                }
                Text("EiBi/AOKI: 24 h · HFCC: 6 h · HF/NOAA: 15 min · WSPR/Es: 5 min · Tropo: 1 h. Offline keine Internetabrufe.",
                    style = MaterialTheme.typography.bodySmall)
                Text(startupMessage, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onRefreshAll, enabled = !offlineMode, modifier = Modifier.fillMaxWidth()) { Text("Alle Daten jetzt aktualisieren") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Eigenes Rufzeichen", fontWeight = FontWeight.Bold)
                Text(remember(revision) { prefs.getString("own_callsign", "").orEmpty().ifBlank { "Nicht angegeben" } })
                OutlinedButton(onClick = { editCallsign = true }, modifier = Modifier.fillMaxWidth()) { Text("Rufzeichen ändern") }
            }
        }
        LocationSettingsScreen()
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Sendeplandaten", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text("EiBi-Sendeplan für die aktuelle Saison herunterladen und dauerhaft lokal speichern.")
                Text(
                    if (downloadStatus.isNotBlank()) downloadStatus else savedStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Button(
                    enabled = !offlineMode && !isDownloading,
                    onClick = {
                        isDownloading = true
                        downloadStatus = "EiBi-Sendeplan wird heruntergeladen und geprüft …"
                        scope.launch {
                            try {
                                val report = SenderScheduleRepository.downloadEiBi(context)
                                downloadStatus = report.message +
                                    if (report.success) " ${report.entries} Einträge gespeichert." else ""
                            } catch (error: Exception) {
                                downloadStatus = "Download fehlgeschlagen: ${error.message ?: "unbekannter Fehler"}"
                            } finally {
                                isDownloading = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (isDownloading) "Download läuft …" else "EiBi-Sendeplan herunterladen")
                }
                Text(
                    "Der gespeicherte Datenbestand bleibt für die Suche im Offline-Modus verfügbar.",
                    style = MaterialTheme.typography.bodySmall
                )
                androidx.compose.material3.HorizontalDivider()
                Text("HFCC-Livequelle", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Weltweiter internationaler Kurzwellensendeplan (B26). Wird in der Online-Suche als Hauptquelle verwendet.")
                Text(
                    if (hfccDownloadStatus.isNotBlank()) hfccDownloadStatus else savedHfccStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    enabled = !offlineMode && !isHfccDownloading,
                    onClick = {
                        isHfccDownloading = true
                        hfccDownloadStatus = "HFCC-Daten werden heruntergeladen und geprüft …"
                        scope.launch {
                            try {
                                val report = SenderScheduleRepository.refreshHfcc(context)
                                hfccDownloadStatus = report.message +
                                    if (report.success) " ${report.entries} Sendungen gespeichert." else ""
                            } catch (error: Exception) {
                                hfccDownloadStatus = "HFCC-Download fehlgeschlagen: ${error.message ?: "unbekannter Fehler"}"
                            } finally {
                                isHfccDownloading = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (isHfccDownloading) "HFCC-Download läuft …" else "HFCC-Sendeplan aktualisieren")
                }
                androidx.compose.material3.HorizontalDivider()
                Text("AOKI-Sendeplan (B26)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Vollständige AOKI-Senderliste mit Standortkoordinaten, Sprache, Leistung und Antennenrichtung.")
                Text(
                    if (aokiDownloadStatus.isNotBlank()) aokiDownloadStatus else savedAokiStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(
                    enabled = !offlineMode && !isAokiDownloading,
                    onClick = {
                        isAokiDownloading = true
                        aokiDownloadStatus = "AOKI-B26-Daten werden heruntergeladen und geprüft …"
                        scope.launch {
                            try {
                                val report = SenderScheduleRepository.refreshAoki(context)
                                aokiDownloadStatus = report.message +
                                    if (report.success) " ${report.entries} Einträge gespeichert." else ""
                            } catch (error: Exception) {
                                aokiDownloadStatus = "AOKI-Download fehlgeschlagen: ${error.message ?: "unbekannter Fehler"}"
                            } finally {
                                isAokiDownloading = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (isAokiDownloading) "AOKI-Download läuft …" else "AOKI-Sendeplan herunterladen")
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("QSL-Karten", fontWeight = FontWeight.Bold)
                Text("Digitale Empfangs- und Funkbestätigungskarten aus deinem Logbuch.")
                OutlinedButton(onClick=onOpenLogbook,modifier=Modifier.fillMaxWidth()){Text("Logbuch öffnen")}
            }
        }
        listOf(
            "Bandplan" to "Frequenzbereiche und Funkdienste",
            "Kontakte" to "CB- und Amateurfunk-Kontakte verwalten"
        ).forEach { item ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.first, fontWeight = FontWeight.Bold)
                    Text(item.second)
                    Text("Geplant", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher),
                    contentDescription = "Parabolspiegel-Logo",
                    modifier = Modifier.size(76.dp),
                    contentScale = ContentScale.Fit
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Über Kurzwellenfreunde", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Die App für Kurzwelle, Amateurfunk und CB-Funk.")
                    Text("Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Text("Kurzwellenfreunde · Android", style = MaterialTheme.typography.labelSmall)
    }
}
