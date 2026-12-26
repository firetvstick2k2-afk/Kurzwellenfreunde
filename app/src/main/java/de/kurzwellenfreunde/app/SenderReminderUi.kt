package de.kurzwellenfreunde.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun formatReminder(epoch:Long):String {
    val instant=Instant.ofEpochSecond(epoch)
    val formatter=DateTimeFormatter.ofPattern("dd.MM. HH:mm")
    return instant.atOffset(ZoneOffset.UTC).format(formatter)+" UTC · "+instant.atZone(ZoneId.systemDefault()).format(formatter)+" Ortszeit"
}

@Composable
internal fun SenderReminderDialog(entry:SenderScheduleEntry,onClose:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var lead by rememberSaveable{mutableStateOf(10)}
    var repeat by rememberSaveable{mutableStateOf(false)}
    var revision by remember{mutableIntStateOf(0)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        revision++
        if(!granted)error="Benachrichtigungen nicht erlaubt."
    }
    val settings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){revision++}
    val allowed=remember(revision){SenderReminderAlarm.notificationAllowed(context)}
    val exact=remember(revision){SenderReminderAlarm.exactAllowed(context)}
    val now=Instant.now()
    val rule=ReminderRule.from(entry,lead,repeat,now)
    val next=SenderReminderMath.next(rule,now)
    AlertDialog(onDismissRequest={if(!busy)onClose()},title={Text("Senderwecker")},
        text={
            Column(Modifier.fillMaxWidth().heightIn(max=450.dp).verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text(entry.station,fontWeight=FontWeight.Bold)
                Text(String.format(Locale.GERMANY,"%.1f kHz · %s UTC · %s",entry.frequencyKHz,entry.timeUtc,entry.days.ifBlank{"täglich"}))
                Text("Erinnerung vor Sendebeginn",fontWeight=FontWeight.Bold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    listOf(5,10,15,30).forEach{minutes->FilterChip(selected=minutes==lead,onClick={lead=minutes},label={Text("$minutes min")})}
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    FilterChip(selected=!repeat,onClick={repeat=false},label={Text("Einmalig")})
                    FilterChip(selected=repeat,onClick={repeat=true},label={Text("7 Tage wiederholen")})
                }
                if(next!=null){
                    Text("Sendebeginn: ${formatReminder(next.startsAt)}",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                    Text("Wecker: ${formatReminder(next.alarmAt)}",style=MaterialTheme.typography.bodySmall)
                }else Text("Kein eindeutig planbarer Sendebeginn in den nächsten Tagen. Ganztägige oder unklare Tage werden nicht geraten.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                if(!allowed){
                    OutlinedButton(onClick={
                        SenderReminderAlarm.createChannel(context)
                        if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else settings.launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))
                    },modifier=Modifier.fillMaxWidth()){Text("Benachrichtigungen erlauben")}
                }
                if(!exact&&Build.VERSION.SDK_INT>=31){
                    Text("Ohne Berechtigung für exakte Alarme kann Android den Wecker deutlich verzögern.",style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={
                        try{settings.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:${context.packageName}")))}
                        catch(_:Exception){error="Bitte exakte Alarme in den Android-App-Einstellungen erlauben."}
                    },modifier=Modifier.fillMaxWidth()){Text("Exakte Alarme erlauben")}
                }else Text("Exakte Alarmplanung verfügbar; Android kann unter besonderen Bedingungen trotzdem verzögern.",style=MaterialTheme.typography.bodySmall)
                Text("Basiert auf dem gespeicherten Sendeplan, nicht auf einem empfangenen Signal. Funktioniert auch offline. Bei geändertem lokalem Plan wird der Wecker gestoppt.",style=MaterialTheme.typography.bodySmall)
                if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton={TextButton(enabled=next!=null&&allowed&&!busy,onClick={
            busy=true;error=""
            val chosen=ReminderRule.from(entry,lead,repeat,Instant.now())
            scope.launch{
                try{
                    withContext(Dispatchers.IO){
                        SenderReminderAlarm.createChannel(context)
                        val saved=SenderReminderStore.add(context,chosen,Instant.now())
                        SenderReminderAlarm.schedule(context,saved)
                    }
                    Toast.makeText(context,"Senderwecker gespeichert",Toast.LENGTH_SHORT).show();onClose()
                }catch(cancelled:CancellationException){throw cancelled}
                catch(e:Exception){error=e.message?.take(160)?.takeIf{it.contains("Senderwecker")||it.contains("Sendebeginn")} ?: "Senderwecker konnte nicht eingerichtet werden."}
                finally{busy=false}
            }
        }){Text("Wecker speichern")}},
        dismissButton={TextButton(enabled=!busy,onClick=onClose){Text("Abbrechen")}})
}

@Composable
internal fun SenderReminderCard(){
    val context=LocalContext.current
    val prefs=remember{SenderReminderStore.prefs(context)}
    val revision=rememberPreferenceRevision(prefs)
    var expanded by rememberSaveable{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    var remove by remember{mutableStateOf<SavedSenderReminder?>(null)}
    val scope=rememberCoroutineScope()
    val rows=remember(revision){runCatching{SenderReminderStore.all(context)}.getOrDefault(emptyList()).sortedBy{it.occurrence.startsAt}}
    val settings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        scope.launch{withContext(Dispatchers.IO){SenderReminderAlarm.reschedule(context.applicationContext)}}
    }
    remove?.let{reminder->
        AlertDialog(onDismissRequest={remove=null},title={Text("Senderwecker entfernen?")},text={Text(reminder.rule.station)},
            confirmButton={TextButton(onClick={
                remove=null
                scope.launch{
                    try{withContext(Dispatchers.IO){
                        SenderReminderStore.remove(context,reminder.id)
                        SenderReminderAlarm.cancel(context,reminder.id)
                        SenderReminderAlarm.dismissNotification(context,reminder.id)
                    }}catch(cancelled:CancellationException){throw cancelled}
                    catch(_:Exception){error="Senderwecker konnte nicht entfernt werden."}
                }
            }){Text("Entfernen")}},dismissButton={TextButton(onClick={remove=null}){Text("Abbrechen")}})
    }
    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){
                Column(Modifier.weight(1f)){
                    Text("Senderwecker",fontWeight=FontWeight.Bold,fontSize=17.sp)
                    Text("${rows.count{it.enabled}} aktiv · Lieblingssendungen",style=MaterialTheme.typography.bodySmall)
                }
                Icon(if(expanded)Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,contentDescription=if(expanded)"Zuklappen" else "Aufklappen")
            }
            if(expanded){
                Text("In LIVE oder Sender am gewünschten Sendeplaneintrag „Wecker“ antippen. Gespeicherte Erinnerungen funktionieren auch offline.")
                if(!SenderReminderAlarm.notificationAllowed(context))TextButton(onClick={
                    settings.launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))
                }){Text("Benachrichtigungs-Einstellungen")}
                if(!SenderReminderAlarm.exactAllowed(context)&&Build.VERSION.SDK_INT>=31)TextButton(onClick={
                    try{settings.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:${context.packageName}")))}
                    catch(_:Exception){error="Exakte Alarme bitte in Android-Einstellungen freigeben."}
                }){Text("Exakte Alarme erlauben")}
                if(rows.isEmpty())Text("Noch keine gespeicherten Senderwecker.",style=MaterialTheme.typography.bodySmall)
                rows.forEach{r->
                    HorizontalDivider()
                    Text(r.rule.station,fontWeight=FontWeight.Bold)
                    Text(String.format(Locale.GERMANY,"%.1f kHz · %s UTC",r.rule.frequencyKHz,r.rule.timeUtc),style=MaterialTheme.typography.bodySmall)
                    Text(if(r.enabled)"Nächste Erinnerung: ${formatReminder(r.occurrence.alarmAt)}" else r.status,
                        color=if(r.enabled)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    if(r.enabled)Text(r.status,style=MaterialTheme.typography.labelSmall)
                    TextButton(onClick={remove=r}){Text("Entfernen")}
                }
                if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
            }
        }
    }
}
