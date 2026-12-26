package de.kurzwellenfreunde.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

class QslFileProvider : FileProvider()

private fun writeCard(data:QslCardData,theme:QslTheme,out:OutputStream) {
    val bitmap=QslCardRenderer.render(data,theme)
    try { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,out)){"PNG konnte nicht geschrieben werden."} }
    finally { bitmap.recycle() }
}

@Composable
internal fun QslCardScreen(entry:RadioLogEntry,onBack:()->Unit) {
    val context=LocalContext.current
    var style by rememberSaveable(entry.id){mutableStateOf(QslTheme.BLUE.name)}
    var greeting by rememberSaveable(entry.id){mutableStateOf(QslCardData.defaultGreeting(entry))}
    val theme=QslTheme.valueOf(style)
    val data=remember(entry,greeting){QslCardData.from(entry,greeting)}
    var preview by remember{mutableStateOf<Bitmap?>(null)}
    var previewKey by remember{mutableStateOf<Pair<QslCardData,QslTheme>?>(null)}
    val previewReady=preview!=null && previewKey==(data to theme)
    var busy by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    BackHandler(enabled=!busy){onBack()}
    LaunchedEffect(data,theme){
        delay(120)
        try { preview=withContext(Dispatchers.Default){QslCardRenderer.render(data,theme,900)};previewKey=data to theme }
        catch(cancelled:CancellationException){throw cancelled}
        catch(_:Exception){error="Vorschau konnte nicht erstellt werden."}
    }
    // Preserve the tapped template and greeting while Android's save picker is open.
    var exportGreeting by rememberSaveable(entry.id){mutableStateOf(greeting)}
    var exportStyle by rememberSaveable(entry.id){mutableStateOf(style)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->
        if(uri!=null){
            val chosen=QslCardData.from(entry,exportGreeting)
            val chosenTheme=QslTheme.valueOf(exportStyle)
            busy=true;status="";error=""
            scope.launch {
                try{
                    withContext(Dispatchers.IO){
                        val out=context.contentResolver.openOutputStream(uri,"w") ?: throw IllegalStateException("Datei nicht verfügbar")
                        out.use{writeCard(chosen,chosenTheme,it)}
                    }
                    status="QSL-Karte als PNG gespeichert."
                }catch(cancelled:CancellationException){throw cancelled}
                catch(_:Exception){error="QSL-Datei konnte nicht vollständig gespeichert werden."}
                finally{busy=false}
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedButton(enabled=!busy,onClick=onBack){Text("Zurück")}
            Text("Digitale QSL-Karte",fontSize=22.sp,fontWeight=FontWeight.Bold)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("${entry.station} · ${entry.utcLabel}",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
            Text("Vorlage auswählen",fontWeight=FontWeight.Bold)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                QslTheme.entries.forEach{t->FilterChip(selected=theme==t,onClick={style=t.name},enabled=!busy,label={Text(t.title)})}
            }
            preview?.let { bitmap ->
                Image(bitmap.asImageBitmap(),contentDescription="QSL-Vorschau: ${data.kind}, ${data.ownCall}, ${data.other}",
                    modifier=Modifier.fillMaxWidth().aspectRatio(5f/3f),contentScale=ContentScale.Fit)
            } ?: CircularProgressIndicator()
            OutlinedTextField(greeting,{greeting=it.take(180)},label={Text("Persönlicher Gruß (optional)")},
                modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=4,enabled=!busy)
            Text("Vorschau entspricht der exportierten Karte. Daten aus dem gespeicherten Logbucheintrag; Änderungen am Eintrag bitte im Logbuch vornehmen.",style=MaterialTheme.typography.bodySmall)
            if(entry.ownCall.isBlank())Text("Kein eigenes Rufzeichen im Eintrag gespeichert.",color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(entry.type=="SWL")Text("SWL-Empfangsbericht: keine Bestätigung durch die Gegenstation.",style=MaterialTheme.typography.bodySmall)
            if(status.isNotBlank())Text(status,color=MaterialTheme.colorScheme.primary)
            if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
        }
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Button(enabled=!busy&&previewReady,onClick={
                exportGreeting=greeting;exportStyle=style
                export.launch("QSL-Kurzwellenfreunde-${entry.id}.png")
            },modifier=Modifier.weight(1f)){Text("PNG speichern")}
            OutlinedButton(enabled=!busy&&previewReady,onClick={
                busy=true;error="";status=""
                scope.launch{
                    try{
                        val uri=withContext(Dispatchers.IO){
                            val dir=File(context.cacheDir,"qsl_share").apply{mkdirs()}
                            dir.listFiles()?.filter{it.isFile&&it.name.startsWith("QSL-")&&System.currentTimeMillis()-it.lastModified()>86400000L}?.forEach{it.delete()}
                            val file=File(dir,"QSL-${entry.id}-${System.currentTimeMillis()}.png")
                            file.outputStream().use{writeCard(data,theme,it)}
                            FileProvider.getUriForFile(context,"${context.packageName}.qslfiles",file)
                        }
                        val intent=Intent(Intent.ACTION_SEND).apply{
                            type="image/png";putExtra(Intent.EXTRA_STREAM,uri)
                            clipData=ClipData.newUri(context.contentResolver,"QSL-Karte",uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent,"QSL-Karte teilen"))
                    }catch(cancelled:CancellationException){throw cancelled}
                    catch(_:Exception){error="Teilen konnte nicht geöffnet werden."}
                    finally{busy=false}
                }
            },modifier=Modifier.weight(1f)){Text("Teilen …")}
        }
    }
}
