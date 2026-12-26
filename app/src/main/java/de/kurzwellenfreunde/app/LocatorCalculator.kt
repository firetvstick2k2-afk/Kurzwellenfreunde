package de.kurzwellenfreunde.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
internal fun LocatorCalculatorCard() {
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("kurzwellenfreunde_settings",android.content.Context.MODE_PRIVATE)}
    fun ownLocator()=prefs.getString("location_value","").orEmpty().takeIf{QthMath.point(it)!=null}.orEmpty()
    var expanded by rememberSaveable{mutableStateOf(false)}
    var from by rememberSaveable{mutableStateOf(ownLocator())}
    var to by rememberSaveable{mutableStateOf("")}
    var lat by rememberSaveable{mutableStateOf("")}
    var lon by rememberSaveable{mutableStateOf("")}
    val origin=QthMath.point(from)
    val target=QthMath.point(to)
    val path=if(origin!=null&&target!=null)QthMath.path(origin,target)else null
    val latitude=QthMath.coordinate(lat,true)
    val longitude=QthMath.coordinate(lon,false)
    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){
                Column(Modifier.weight(1f)){
                    Text("Locator- und Entfernungsrechner",fontWeight=FontWeight.Bold,fontSize=17.sp)
                    Text("Maidenhead QTH · Richtung · offline",style=MaterialTheme.typography.bodySmall)
                }
                Icon(if(expanded)Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,contentDescription=if(expanded)"Zuklappen" else "Aufklappen")
            }
            if(expanded){
                OutlinedTextField(from,{from=it.take(6).uppercase(Locale.ROOT)},label={Text("Eigener QTH (4/6 Zeichen)")},
                    singleLine=true,isError=from.isNotBlank()&&origin==null,modifier=Modifier.fillMaxWidth())
                TextButton(enabled=ownLocator().isNotBlank(),onClick={from=ownLocator()}){Text("Gespeicherten QTH übernehmen")}
                origin?.let{Text(String.format(Locale.GERMANY,"Rastermitte: %.4f°, %.4f°",it.latitude,it.longitude),style=MaterialTheme.typography.bodySmall)}
                OutlinedTextField(to,{to=it.take(6).uppercase(Locale.ROOT)},label={Text("Ziel-QTH (4/6 Zeichen)")},
                    singleLine=true,isError=to.isNotBlank()&&target==null,modifier=Modifier.fillMaxWidth())
                target?.let{Text(String.format(Locale.GERMANY,"Rastermitte: %.4f°, %.4f°",it.latitude,it.longitude),style=MaterialTheme.typography.bodySmall)}
                if(path!=null){
                    Text(String.format(Locale.GERMANY,"≈ %.1f km",path.distanceKm),fontSize=24.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                    Text(path.bearingDegrees?.let{String.format(Locale.GERMANY,"Richtung: %.1f° (%s)",it,QthMath.compass(it))} ?: "Richtung nicht eindeutig.")
                }
                Text("Großkreis zwischen Rastermitten; Richtung geografisch Nord, nicht magnetisch. Bei vier Zeichen gröbere Schätzung.",style=MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                Text("Koordinaten → Maidenhead",fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedTextField(lat,{lat=it.take(24)},label={Text("Breite °")},singleLine=true,
                        isError=lat.isNotBlank()&&latitude==null,modifier=Modifier.weight(1f),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Text))
                    OutlinedTextField(lon,{lon=it.take(24)},label={Text("Länge °")},singleLine=true,
                        isError=lon.isNotBlank()&&longitude==null,modifier=Modifier.weight(1f),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Text))
                }
                if(latitude!=null&&longitude!=null){
                    val locator=Maidenhead.fromCoordinates(latitude,longitude)
                    Text(locator,fontSize=24.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                    TextButton(onClick={to=locator}){Text("Als Ziel-QTH übernehmen")}
                }
                Text("Negative Werte für Süd/West. Keine GPS-Abfrage und kein Internetabruf.",style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun DxStatisticsCard(entries:List<RadioLogEntry>) {
    var expanded by rememberSaveable{mutableStateOf(false)}
    val stats=remember(entries){DxStatisticsMath.summarize(entries)}
    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){
                Column(Modifier.weight(1f)){
                    Text("DX-Statistik",fontWeight=FontWeight.Bold,fontSize=17.sp)
                    Text("Gesamtes Logbuch · ${stats.total} Einträge",style=MaterialTheme.typography.bodySmall)
                }
                Icon(if(expanded)Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,contentDescription=if(expanded)"Zuklappen" else "Aufklappen")
            }
            if(expanded){
                Text("SWL: ${stats.swl} · CB: ${stats.cb} · AFU: ${stats.afu} · UKW: ${stats.ukw}")
                Text("${stats.differentStations} verschiedene Sender/Gegenstationen · ${stats.countries} unterschiedliche Länderangaben")
                stats.bands.forEach{(band,count)->Text("$band: $count")}
                HorizontalDivider()
                Text("Größte Entfernung",fontWeight=FontWeight.Bold)
                val record=stats.record
                if(record==null)Text("Noch kein Eintrag mit zwei gültigen Standorten.")
                else{
                    Text(String.format(Locale.GERMANY,"≈ %.1f km",record.path.distanceKm),fontSize=23.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                    Text("${record.entry.station} · ${record.entry.ownQth} → ${record.entry.otherQth}")
                    Text(record.entry.utcLabel,style=MaterialTheme.typography.bodySmall)
                }
                Text("${stats.distanceCount} Einträge mit berechenbarer Strecke. Länderangaben stammen aus deinen Einträgen; keine automatisch verifizierten DXCC-Länder. Entfernung zwischen Koordinaten oder, falls nur Locator vorliegen, Rastermitten.",style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}
