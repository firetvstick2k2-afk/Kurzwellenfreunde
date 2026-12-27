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
        assertEquals("from=StationList;freq=95400000\u0000",TefRemoteCommand.payload(9540,TefRemoteProtocol.STATION_LIST))
        assertEquals("from=StationList;freq=95500000\u0000",TefRemoteCommand.payload(9540+10,TefRemoteProtocol.STATION_LIST))
        assertEquals("from=StationList;freq=95350000\u0000",TefRemoteCommand.payload(9540-5,TefRemoteProtocol.STATION_LIST))
        assertEquals("95,40",TefRemoteCommand.label(9540))
        assertEquals("95.40",TefRemoteCommand.inputLabel(9540))
        assertEquals("*T9541\u0000",TefRemoteCommand.payload(9540+1,TefRemoteProtocol.APP))
        assertEquals("*T10010\u0000",TefRemoteCommand.payload(10010,TefRemoteProtocol.APP))
        assertEquals("*T9540\u0000",TefRemoteCommand.payload(9540,TefRemoteProtocol.APP))
        assertNull(TefRemoteCommand.payload(10800,TefRemoteProtocol.APP))
    }
    @Test fun excludesUnsupportedOrAmbiguousValues(){
        assertEquals(8750,TefRemoteCommand.parse("87.50"))
        assertEquals(10799,TefRemoteCommand.parse("107.99"))
        for(input in listOf("87.49","108.00","0","95.401","9e1","NaN","95,5.0","95;bandwidth=100",""))assertNull(input,TefRemoteCommand.parse(input))
        assertNull(TefRemoteCommand.payload(8749,TefRemoteProtocol.STATION_LIST))
        assertNull(TefRemoteCommand.payload(10800,TefRemoteProtocol.STATION_LIST))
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
    @Test fun autoProtocolUsesVersionOrReceiveFormat(){
        assertEquals(TefRemoteProtocol.APP,TefRemoteCommand.preferred(9100,"Ver2.00.15 Mod16 by Megatron"))
        assertEquals(TefRemoteProtocol.APP,TefRemoteCommand.preferred(9100,"2.00.15"))
        assertEquals(TefRemoteProtocol.APP,TefRemoteCommand.preferred(9100,"v2.11.23"))
        assertEquals(TefRemoteProtocol.APP,TefRemoteCommand.preferred(9100,"2.20.5"))
        assertEquals(TefRemoteProtocol.APP,TefRemoteCommand.preferred(9100,"unknown"))
        assertEquals(TefRemoteProtocol.STATION_LIST,TefRemoteCommand.preferred(9100,"v2.11.22"))
        assertEquals(TefRemoteProtocol.STATION_LIST,TefRemoteCommand.preferred(9030,""))
        assertEquals(TefRemoteProtocol.STATION_LIST,TefRemoteCommand.preferred(9100,"2.20.5",TefRemoteProtocol.STATION_LIST))
        assertEquals(TefRemoteProtocol.STATION_LIST,TefRemoteProtocol.APP.other())
        assertEquals(TefRemoteProtocol.APP,TefRemoteProtocol.STATION_LIST.other())
    }
    @Test fun alternativeOnlyAfterFreshUnchangedFrequency(){
        fun decide(received:Long?,mhz:Double?,now:Long,used:Boolean=false)=
            TefRemoteCommand.decide(10010,10000,1000,received,mhz,now,used)
        assertEquals(TefTuneDecision.CONFIRMED,decide(1500,100.10,1600))
        assertEquals(TefTuneDecision.WAIT,decide(1500,100.0,1600))
        assertEquals(TefTuneDecision.TRY_OTHER,decide(5900,100.0,6000))
        assertEquals(TefTuneDecision.STOP,decide(5900,100.0,6000,true))
        assertEquals(TefTuneDecision.STOP,decide(1000,100.0,6000))
        assertEquals(TefTuneDecision.STOP,decide(null,null,6000))
        assertEquals(TefTuneDecision.STOP,decide(1500,99.9,1600))
        assertEquals(TefTuneDecision.STOP,decide(1500,100.0,8000))
        assertEquals(TefTuneDecision.WAIT,decide(1000,100.10,1600))
    }
    @Test fun appControlCommandsAndRealTelemetry(){
        assertEquals("*<\u0000",TefControlAction.SEEK_DOWN.payload())
        assertEquals("*>\u0000",TefControlAction.SEEK_UP.payload())
        assertEquals("*S\u0000",TefControlAction.SCAN_START.payload())
        assertEquals("*E\u0000",TefControlAction.SCAN_STOP.payload())
        assertEquals("*R\u0000",TefControlAction.RDS_RESET.payload())
        val old=TefTelemetry(95.4,"D399","MUENSTER",40.0,scanActive=false)
        val new=old.copy(mhz=95.5)
        fun check(action:TefControlAction,data:TefTelemetry?,received:Long?,now:Long)=
            TefRemoteCommand.controlDecision(action,9540,1000,received,data,now)
        assertEquals(TefControlDecision.CONFIRMED,check(TefControlAction.SEEK_UP,new,1200,1300))
        assertEquals(TefControlDecision.WAIT,check(TefControlAction.SEEK_UP,new,1000,1300))
        assertEquals(TefControlDecision.WAIT,check(TefControlAction.SEEK_UP,old,5900,6000))
        assertEquals(TefControlDecision.UNCONFIRMED,check(TefControlAction.SEEK_UP,old,12900,13000))
        assertEquals(TefControlDecision.CONFIRMED,check(TefControlAction.SCAN_START,old.copy(scanActive=true),1200,1300))
        assertEquals(TefControlDecision.UNCONFIRMED,check(TefControlAction.SCAN_START,old,5900,6000))
        assertEquals(TefControlDecision.CONFIRMED,check(TefControlAction.SCAN_STOP,old,1200,1300))
        assertEquals(TefControlDecision.WAIT,check(TefControlAction.SCAN_STOP,old.copy(scanActive=null),1200,1300))
        assertEquals(TefControlDecision.CONFIRMED,check(TefControlAction.RDS_RESET,old.copy(pi="",ps=""),1200,1300))
        assertEquals(TefControlDecision.UNCONFIRMED,check(TefControlAction.RDS_RESET,old,5900,6000))
    }
    @Test fun confirmationNeedsMatchingFrequency(){
        assertTrue(TefRemoteCommand.matches(9540,95.4))
        assertFalse(TefRemoteCommand.matches(9540,95.5))
        assertFalse(TefRemoteCommand.matches(9540,95.405))
        assertFalse(TefRemoteCommand.matches(9540,Double.NaN))
    }
}
