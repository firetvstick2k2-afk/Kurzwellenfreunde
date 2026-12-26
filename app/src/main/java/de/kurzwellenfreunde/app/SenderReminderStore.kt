package de.kurzwellenfreunde.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

internal data class SavedSenderReminder(
    val id:String,val rule:ReminderRule,val occurrence:ReminderOccurrence,val enabled:Boolean=true,
    val status:String="Geplant",val lastStart:Long=0
)

internal object SenderReminderStore {
    private val lock=Any()
    fun prefs(context:Context)=context.getSharedPreferences("sender_reminders",Context.MODE_PRIVATE)
    private fun decode(j:JSONObject):SavedSenderReminder{
        val r=j.getJSONObject("rule")
        return SavedSenderReminder(j.getString("id"),
            ReminderRule(r.getString("station"),r.getDouble("freq"),r.getString("time"),r.getString("days"),r.getString("source"),
                r.getString("transmitter"),r.getString("language"),r.getString("startDate"),r.getString("stopDate"),r.getInt("lead"),
                r.getString("until"),r.getBoolean("repeat")),
            ReminderOccurrence(j.getLong("starts"),j.getLong("alarm")),j.getBoolean("enabled"),j.getString("status"),j.optLong("lastStart",0))
    }
    private fun encode(value:SavedSenderReminder):JSONObject{
        val r=value.rule
        return JSONObject().put("id",value.id).put("starts",value.occurrence.startsAt).put("alarm",value.occurrence.alarmAt)
            .put("enabled",value.enabled).put("status",value.status).put("lastStart",value.lastStart)
            .put("rule",JSONObject().put("station",r.station).put("freq",r.frequencyKHz).put("time",r.timeUtc).put("days",r.days)
                .put("source",r.source).put("transmitter",r.transmitter).put("language",r.language).put("startDate",r.startDate).put("stopDate",r.stopDate)
                .put("lead",r.leadMinutes).put("until",r.untilDate).put("repeat",r.repeat))
    }
    private fun read(context:Context):List<SavedSenderReminder>{
        val raw=prefs(context).getString("rules",null)?:return emptyList()
        val a=JSONArray(raw)
        require(a.length()<=100){"Zu viele Wecker."}
        return List(a.length()){decode(a.getJSONObject(it))}
    }
    private fun write(context:Context,values:List<SavedSenderReminder>){
        val a=JSONArray();values.forEach{a.put(encode(it))}
        check(prefs(context).edit().putString("rules",a.toString()).commit()){"Senderwecker konnte nicht gespeichert werden."}
    }
    fun all(context:Context):List<SavedSenderReminder> = synchronized(lock){read(context)}
    fun add(context:Context,rule:ReminderRule,now:Instant):SavedSenderReminder = synchronized(lock){
        val occurrence=SenderReminderMath.next(rule,now)?:error("Kein eindeutig planbarer Sendebeginn in den nächsten Tagen.")
        val list=read(context)
        require(list.size<100){"Maximal 100 Senderwecker."}
        require(list.none{it.enabled&&it.rule.station==rule.station&&it.rule.frequencyKHz==rule.frequencyKHz&&it.rule.timeUtc==rule.timeUtc&&it.rule.transmitter==rule.transmitter&&it.rule.source==rule.source}){"Dieser Senderwecker ist bereits aktiv."}
        val entry=SavedSenderReminder(UUID.randomUUID().toString(),rule,occurrence)
        write(context,list+entry);entry
    }
    // Compare the entire current value before writing, so a deleted/replaced reminder is never recreated.
    fun replace(context:Context,previous:SavedSenderReminder,next:SavedSenderReminder):Boolean=synchronized(lock){
        val list=read(context)
        if(previous !in list)return@synchronized false
        write(context,list.map{if(it.id==previous.id)next else it});true
    }
    fun remove(context:Context,id:String)=synchronized(lock){write(context,read(context).filterNot{it.id==id})}
}
