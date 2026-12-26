package de.kurzwellenfreunde.app

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale

internal data class ReminderOccurrence(val startsAt:Long,val alarmAt:Long)
internal data class ReminderRule(
    val station:String,val frequencyKHz:Double,val timeUtc:String,val days:String,val source:String,
    val transmitter:String,val language:String,val startDate:String,val stopDate:String,val leadMinutes:Int,
    val untilDate:String,val repeat:Boolean
) {
    companion object {
        fun from(entry:SenderScheduleEntry,lead:Int,repeat:Boolean,now:Instant):ReminderRule{
            return ReminderRule(entry.station,entry.frequencyKHz,entry.timeUtc,entry.days,entry.source,
                entry.transmitter,entry.language,entry.startDate,entry.stopDate,lead,
                now.atOffset(ZoneOffset.UTC).toLocalDate().plusDays(if(repeat) 6L else 14L).toString(),repeat)
        }
    }
}
internal object SenderReminderMath {
    private val names=mapOf("mo" to 1,"di" to 2,"mi" to 3,"do" to 4,"fr" to 5,"sa" to 6,"so" to 7)

    // The existing source parsers normalize AOKI to ISO numbers and HFCC to German day names.
    // EiBi uses ISO numbers and may use German day ranges. Unknown formats must not be guessed.
    fun days(raw:String):Set<Int>? {
        val text=raw.trim().lowercase(Locale.ROOT)
        if(text.isBlank()||text=="-")return (1..7).toSet()
        if(text.matches(Regex("[1-7]+")))return text.map{it.digitToInt()}.toSet()
        fun code(s:String):Int?=names[s]?:s.toIntOrNull()?.takeIf{it in 1..7}
        val result=mutableSetOf<Int>()
        for(token in text.split(Regex("[,;\\s]+")).filter{it.isNotBlank()}){
            val p=token.split('-')
            if(p.size==1)result.add(code(p[0])?:return null)
            else if(p.size==2){
                var d=code(p[0])?:return null;val end=code(p[1])?:return null
                for(i in 0..6){result.add(d);if(d==end)break;d=d%7+1}
            }else return null
        }
        return result.takeIf{it.isNotEmpty()}
    }

    private fun hfccDate(value:String):LocalDate? = runCatching {
        require(value.matches(Regex("[0-9]{6}")))
        LocalDate.of(2000+value.takeLast(2).toInt(),value.substring(2,4).toInt(),value.take(2).toInt())
    }.getOrNull()
    private fun time(raw:String):LocalTime? = runCatching{
        require(raw.matches(Regex("[0-9]{4}")))
        LocalTime.of(raw.take(2).toInt(),raw.takeLast(2).toInt())
    }.getOrNull()

    fun next(rule:ReminderRule,now:Instant,afterBroadcast:Long=0):ReminderOccurrence? {
        if(rule.leadMinutes !in listOf(5,10,15,30)||!rule.frequencyKHz.isFinite()||rule.frequencyKHz<=0||rule.station.isBlank())return null
        val parts=rule.timeUtc.split('-')
        if(parts.size!=2)return null
        val start=time(parts[0])?:return null
        val end=if(parts[1]=="2400")LocalTime.MIDNIGHT else time(parts[1])?:return null
        if(start==end)return null // all-day/ambiguous start is not a timed programme.
        val days=days(rule.days)?:return null
        val first=hfccDate(rule.startDate)
        val last=hfccDate(rule.stopDate)
        if(rule.startDate.isNotBlank()&&first==null)return null
        if(rule.stopDate.isNotBlank()&&last==null)return null
        val until=runCatching{LocalDate.parse(rule.untilDate)}.getOrNull()?:return null
        val today=now.atOffset(ZoneOffset.UTC).toLocalDate()
        for(i in 0..14){
            val date=today.plusDays(i.toLong())
            if(date.isAfter(until)||(last!=null&&date.isAfter(last)))break
            if(first!=null&&date.isBefore(first))continue
            if(date.dayOfWeek.value !in days)continue
            val epoch=date.atTime(start).toInstant(ZoneOffset.UTC).epochSecond
            if(epoch<=now.epochSecond+5||epoch<=afterBroadcast)continue
            val alarm=maxOf(epoch-rule.leadMinutes*60L,now.epochSecond+2)
            return ReminderOccurrence(epoch,alarm)
        }
        return null
    }
}
