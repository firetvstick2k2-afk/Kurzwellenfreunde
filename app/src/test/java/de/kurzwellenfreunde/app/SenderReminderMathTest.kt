package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class SenderReminderMathTest {
    private val now=Instant.parse("2026-12-26T18:00:00Z")
    private val rule=ReminderRule("Test",5990.0,"0005-0100","7","HFCC","","","","",10,"2027-01-03",true)
    @Test fun daysAndMidnight(){
        assertEquals(setOf(1,2,3,4,5),SenderReminderMath.days("Mo-Fr"))
        assertEquals(setOf(5,6,7,1),SenderReminderMath.days("Fr-Mo"))
        assertEquals(setOf(1,2,3,4,5),SenderReminderMath.days("12345"))
        assertNull(SenderReminderMath.days("unknown"))
        val next=SenderReminderMath.next(rule,now)!!
        assertEquals(Instant.parse("2026-12-27T00:05:00Z").epochSecond,next.startsAt)
        assertEquals(Instant.parse("2026-12-26T23:55:00Z").epochSecond,next.alarmAt)
        assertEquals(Instant.parse("2027-01-03T00:05:00Z").epochSecond,SenderReminderMath.next(rule,now,next.startsAt)!!.startsAt)
    }
    @Test fun validityAndLead(){
        val monday=rule.copy(days="1",startDate="281226",stopDate="301226")
        assertEquals(Instant.parse("2026-12-28T00:05:00Z").epochSecond,SenderReminderMath.next(monday,now)!!.startsAt)
        assertNull(SenderReminderMath.next(monday.copy(stopDate="271226"),now))
        assertNull(SenderReminderMath.next(monday.copy(startDate="991226"),now))
        assertNull(SenderReminderMath.next(rule.copy(timeUtc="0000-2400"),now))
        assertNull(SenderReminderMath.next(rule.copy(untilDate="2026-12-26"),now))
        val close=Instant.parse("2026-12-27T00:00:00Z")
        assertEquals(close.epochSecond+2,SenderReminderMath.next(rule,close)!!.alarmAt)
    }
}
