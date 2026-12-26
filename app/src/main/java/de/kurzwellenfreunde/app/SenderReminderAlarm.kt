package de.kurzwellenfreunde.app

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object SenderReminderAlarm {
    private const val CHANNEL="senderwecker"
    private const val ACTION="de.kurzwellenfreunde.app.SENDER_REMINDER"

    private fun manager(context:Context)=context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private fun notifications(context:Context)=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    fun createChannel(context:Context){notifications(context).createNotificationChannel(NotificationChannel(CHANNEL,"Senderwecker",NotificationManager.IMPORTANCE_DEFAULT))}
    fun notificationAllowed(context:Context):Boolean =
        (Build.VERSION.SDK_INT<33||context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)&&
            notifications(context).areNotificationsEnabled()&&notifications(context).getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
    fun exactAllowed(context:Context):Boolean=Build.VERSION.SDK_INT<31||manager(context).canScheduleExactAlarms()

    private fun intent(context:Context,id:String)=Intent(context,SenderReminderReceiver::class.java).setAction(ACTION)
        .setData(Uri.parse("kurzwellenfreunde://senderwecker/$id"))
    private fun pending(context:Context,reminder:SavedSenderReminder):PendingIntent =
        PendingIntent.getBroadcast(context,0,intent(context,reminder.id).putExtra("start",reminder.occurrence.startsAt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun dismissNotification(context:Context,id:String){notifications(context).cancel(id,id.hashCode())}
    fun cancel(context:Context,id:String){
        val operation=PendingIntent.getBroadcast(context,0,intent(context,id),PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if(operation!=null){manager(context).cancel(operation);operation.cancel()}
    }
    fun schedule(context:Context,reminder:SavedSenderReminder){
        if(!reminder.enabled||!notificationAllowed(context)){cancel(context,reminder.id);return}
        val now=Instant.now().epochSecond
        if(reminder.occurrence.startsAt<=now){cancel(context,reminder.id);return}
        val time=maxOf(reminder.occurrence.alarmAt,now+2)*1000L
        val op=pending(context,reminder)
        if(exactAllowed(context)){
            try{manager(context).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,op);return}
            catch(_:SecurityException){}
        }
        manager(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,op)
    }
    fun reschedule(context:Context){
        val now=Instant.now()
        runCatching{
            SenderReminderStore.all(context).filter{it.enabled}.forEach{old->
                if(old.occurrence.startsAt>now.epochSecond){schedule(context,old)}
                else{
                    val next=if(old.rule.repeat)SenderReminderMath.next(old.rule,now,old.occurrence.startsAt)else null
                    val value=if(next==null)old.copy(enabled=false,status="Zeitfenster abgelaufen")
                        else old.copy(occurrence=next,status="Nächster Termin",lastStart=old.occurrence.startsAt)
                    if(SenderReminderStore.replace(context,old,value))schedule(context,value)
                }
            }
        }
    }
    private fun publish(context:Context,r:SavedSenderReminder):Boolean{
        if(!notificationAllowed(context))return false
        createChannel(context)
        val start=Instant.ofEpochSecond(r.occurrence.startsAt)
        val utc=start.atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("HH:mm' UTC'"))
        val local=start.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
        val open=PendingIntent.getActivity(context,r.id.hashCode(),
            Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val details=String.format(Locale.GERMANY,"%.1f kHz · %s (%s Ortszeit) laut gespeichertem Sendeplan.",r.rule.frequencyKHz,utc,local)
        return try{
            notifications(context).notify(r.id,r.id.hashCode(),Notification.Builder(context,CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Senderwecker: ${r.rule.station}")
                .setContentText(details).setStyle(Notification.BigTextStyle().bigText(details))
                .setContentIntent(open).setAutoCancel(true).build());true
        }catch(_:SecurityException){false}
    }
    suspend fun fire(context:Context,id:String,expected:Long){
        val r=SenderReminderStore.all(context).firstOrNull{it.enabled&&it.id==id&&it.occurrence.startsAt==expected}?:return
        val availability=SenderScheduleRepository.reminderAvailability(context,r.rule)
        if(SenderReminderStore.all(context).none{it==r})return
        val now=Instant.now()
        val status=when{
            availability==SenderScheduleRepository.ReminderAvailability.CHANGED -> "Sendeplan geändert · bitte neu auswählen"
            now.epochSecond>r.occurrence.startsAt+60 -> "Zeitfenster verpasst"
            now.epochSecond<r.occurrence.alarmAt-5->{schedule(context,r);return}
            publish(context,r)->"Erinnert"
            else->"Benachrichtigung nicht erlaubt"
        }
        val next=if(r.rule.repeat&&availability!=SenderScheduleRepository.ReminderAvailability.CHANGED)
            SenderReminderMath.next(r.rule,now,r.occurrence.startsAt)else null
        val updated=if(next==null)r.copy(enabled=false,status=status,lastStart=r.occurrence.startsAt)
            else r.copy(occurrence=next,status="$status · nächster Termin",lastStart=r.occurrence.startsAt)
        if(SenderReminderStore.replace(context,r,updated))schedule(context,updated)
    }
}

class SenderReminderReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val id=intent.data?.lastPathSegment?:return
        val start=intent.getLongExtra("start",-1)
        if(start<0)return
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch{
            try{SenderReminderAlarm.fire(context.applicationContext,id,start)}
            catch(_:Exception){}
            finally{pending.finish()}
        }
    }
}
class SenderReminderBootReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch{
            try{SenderReminderAlarm.reschedule(context.applicationContext)}
            finally{pending.finish()}
        }
    }
}
