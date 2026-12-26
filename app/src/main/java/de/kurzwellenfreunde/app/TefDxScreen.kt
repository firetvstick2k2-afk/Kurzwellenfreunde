package de.kurzwellenfreunde.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
internal fun TefDxScreen(qth:String,onLog:(TefTelemetry)->Unit){
    var utc by remember{mutableStateOf(LocalDateTime.now(ZoneOffset.UTC))}
    LaunchedEffect(Unit){
        while(true){utc=LocalDateTime.now(ZoneOffset.UTC);delay(5_000)}
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.primaryContainer,RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){
                Icon(Icons.Filled.SmartToy,contentDescription="Robo-Rocky",modifier=Modifier.size(34.dp),tint=MaterialTheme.colorScheme.tertiary)
            }
            Column(Modifier.weight(1f)){
                Text("TEF DX-Logger",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                Text("Robo-Rocky · UKW-DX",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            }
        }
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text("QTH: "+qth.ifBlank{"Nicht eingestellt"},style=MaterialTheme.typography.titleMedium)
                Text(utc.format(DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm"))+" UTC",
                    color=MaterialTheme.colorScheme.tertiary)
            }
        }
        TefLiveCard(hero=true,actionLabel="＋ Ins Logbuch übernehmen",onUse=onLog)
        Text("Frequenz, PI, PS und Pegel kommen direkt vom Radio. Der Sendemast ist noch nicht identifiziert; Karten- und Senderabgleich folgen.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Beim Verlassen des Reiters endet der Live-Empfang.",style=MaterialTheme.typography.bodySmall)
    }
}
