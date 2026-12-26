package de.kurzwellenfreunde.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
private fun LogoPreview(logo:StoredUkwLogo){
    val context=LocalContext.current
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
        Image(logo.bitmap.asImageBitmap(),contentDescription="Senderlogo",modifier=Modifier.size(64.dp))
        Column(Modifier.weight(1f)){
            Text(logo.author.ifBlank{"Senderlogo"},style=MaterialTheme.typography.bodySmall)
            Text(logo.license,style=MaterialTheme.typography.labelSmall)
            if(UkwLogoStore.allowedUrl(logo.source,"commons.wikimedia.org"))TextButton(onClick={
                runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(logo.source)))}
            }){Text("Bildquelle / Lizenz")}
        }
    }
}

@Composable
internal fun UkwLogoBadge(entry:RadioLogEntry){
    val context=LocalContext.current
    val key=UkwLogoStore.key(entry.station,entry.pi,entry.country)
    var logo by remember(key){mutableStateOf<StoredUkwLogo?>(null)}
    LaunchedEffect(key){logo=UkwLogoStore.load(context,key)}
    logo?.let{LogoPreview(it)}
}

@Composable
internal fun UkwLogoEditor(draft:RadioLogDraft){
    val context=LocalContext.current
    val logoKey=UkwLogoStore.key(draft.station,draft.pi,draft.country)
    key(logoKey){
        val scope=rememberCoroutineScope()
        var logo by remember{mutableStateOf<StoredUkwLogo?>(null)}
        var results by remember{mutableStateOf<List<LogoCandidate>?>(null)}
        var busy by remember{mutableStateOf(false)}
        var message by remember{mutableStateOf("")}
        var remove by remember{mutableStateOf(false)}
        LaunchedEffect(Unit){logo=UkwLogoStore.load(context,logoKey)}
        val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
            if(uri!=null){
                busy=true;message=""
                scope.launch{
                    try{UkwLogoStore.local(context,logoKey,uri);logo=UkwLogoStore.load(context,logoKey)}
                    catch(c:CancellationException){throw c}
                    catch(_:Exception){message="Bild konnte nicht übernommen werden (bis 2 MB)."}
                    finally{busy=false}
                }
            }
        }
        if(remove)AlertDialog(onDismissRequest={remove=false},title={Text("Senderlogo entfernen?")},
            text={Text("Das lokal zugeordnete Logo wird für dieses Programm entfernt. Logbucheinträge bleiben unverändert.")},
            confirmButton={TextButton(onClick={
                remove=false;scope.launch{
                    try{UkwLogoStore.remove(context,logoKey);logo=null}
                    catch(c:CancellationException){throw c}
                    catch(_:Exception){message="Logo konnte nicht entfernt werden."}
                }
            }){Text("Entfernen")}},dismissButton={TextButton(onClick={remove=false}){Text("Abbrechen")}})
        results?.let{items->
            AlertDialog(onDismissRequest={if(!busy)results=null},title={Text("Logo auswählen")},
                text={Column(Modifier.fillMaxWidth().heightIn(max=400.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text("Vorschläge aus Wikimedia Commons. Prüfe, ob das Bild wirklich zu deinem Sender gehört. Logos können trotz freier Bildlizenz Markenrechte haben.")
                    if(items.isEmpty())Text("Keine passenden frei gekennzeichneten Logos gefunden. Eine eigene Bilddatei ist weiterhin möglich.")
                    items.forEach{item->
                        HorizontalDivider()
                        Text(item.title,fontWeight=FontWeight.Bold)
                        Text(listOf(item.author,item.license).filter{it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                        OutlinedButton(enabled=!busy,onClick={
                            busy=true;message=""
                            scope.launch{
                                try{UkwLogoStore.select(context,logoKey,item);logo=UkwLogoStore.load(context,logoKey);results=null}
                                catch(c:CancellationException){throw c}
                                catch(_:Exception){message="Logo konnte nicht geladen werden.";results=null}
                                finally{busy=false}
                            }
                        },modifier=Modifier.fillMaxWidth()){Text("Dieses Logo übernehmen")}
                    }
                    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                }},
                confirmButton={TextButton(enabled=!busy,onClick={results=null}){Text("Schließen")}})
        }
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
            Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text("Senderlogo",fontWeight=FontWeight.Bold)
                logo?.let{LogoPreview(it)}
                Text("Nur der Sendername geht bei der Suche an Wikimedia Commons. Keine GPS-Daten, PI-Codes oder Logbuchübermittlung.",style=MaterialTheme.typography.bodySmall)
                OutlinedButton(enabled=draft.station.isNotBlank()&&!busy,onClick={
                    busy=true;message=""
                    scope.launch{
                        try{results=UkwLogoStore.search(draft.station)}
                        catch(c:CancellationException){throw c}
                        catch(_:Exception){message="Logo-Suche zurzeit nicht verfügbar."}
                        finally{busy=false}
                    }
                },modifier=Modifier.fillMaxWidth()){Text("Senderlogo suchen")}
                OutlinedButton(enabled=draft.station.isNotBlank()&&!busy,onClick={picker.launch(arrayOf("image/png","image/jpeg","image/webp"))},modifier=Modifier.fillMaxWidth()){Text("Eigenes Logo auswählen")}
                if(logo!=null)TextButton(enabled=!busy,onClick={remove=true}){Text("Logo entfernen")}
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(message.isNotBlank())Text(message,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}
