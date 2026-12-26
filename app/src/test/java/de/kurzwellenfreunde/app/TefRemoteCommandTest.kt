package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class TefRemoteCommandTest {
    @Test fun frequencyAndWireFormat(){
        assertEquals(9540,TefRemoteCommand.parse("95,40"))
        assertEquals(9540,TefRemoteCommand.parse("95.4"))
        assertEquals(9500,TefRemoteCommand.parse("95"))
        assertEquals(9540,TefRemoteCommand.nearest(95.4))
        assertEquals(9031,TefRemoteCommand.PORT)
        assertEquals("from=StationList;freq=95400000\u0000",TefRemoteCommand.payload(9540))
        assertEquals("from=StationList;freq=95500000\u0000",TefRemoteCommand.payload(9540+10))
        assertEquals("from=StationList;freq=95350000\u0000",TefRemoteCommand.payload(9540-5))
        assertEquals("95,40",TefRemoteCommand.label(9540))
    }
    @Test fun excludesUnsupportedOrAmbiguousValues(){
        assertEquals(8750,TefRemoteCommand.parse("87.50"))
        assertEquals(10799,TefRemoteCommand.parse("107.99"))
        for(input in listOf("87.49","108.00","0","95.401","9e1","NaN","95,5.0","95;bandwidth=100",""))assertNull(input,TefRemoteCommand.parse(input))
        assertNull(TefRemoteCommand.payload(8749))
        assertNull(TefRemoteCommand.payload(10800))
    }
    @Test fun onlyFreshObservedLocalTarget(){
        val radio="192.168.4.20"
        assertTrue(TefRemoteCommand.canSend(radio,radio,500,700,1_000,9540))
        assertFalse(TefRemoteCommand.canSend(radio,"192.168.4.21",500,700,1_000,9540))
        assertFalse(TefRemoteCommand.canSend(radio,null,500,700,1_000,9540))
        assertFalse(TefRemoteCommand.canSend("8.8.8.8","8.8.8.8",500,700,1_000,9540))
        assertFalse(TefRemoteCommand.canSend(radio,radio,500,6_900,7_000,9540))
        assertFalse(TefRemoteCommand.canSend(radio,radio,6_000,1_000,7_000,9540))
        assertFalse(TefRemoteCommand.canSend(radio,radio,6_000,8_000,7_000,9540))
        assertFalse(TefRemoteCommand.canSend(radio,radio,500,700,1_000,10800))
    }
    @Test fun confirmationNeedsMatchingFrequency(){
        assertTrue(TefRemoteCommand.matches(9540,95.4))
        assertFalse(TefRemoteCommand.matches(9540,95.5))
        assertFalse(TefRemoteCommand.matches(9540,95.405))
        assertFalse(TefRemoteCommand.matches(9540,Double.NaN))
    }
}
