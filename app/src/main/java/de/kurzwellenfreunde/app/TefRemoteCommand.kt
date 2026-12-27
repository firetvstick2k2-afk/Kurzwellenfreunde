package de.kurzwellenfreunde.app

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class TefRemoteProtocol(val label:String){
    APP("App-Protokoll"), STATION_LIST("StationList");
    fun other()=if(this==APP)STATION_LIST else APP
}
internal enum class TefTuneDecision { WAIT, CONFIRMED, TRY_OTHER, STOP }
internal enum class TefControlAction(val code:String,val label:String){
    SEEK_DOWN("*<","Suchlauf abwärts"),SEEK_UP("*>","Suchlauf aufwärts"),
    SCAN_START("*S","DX-Scan starten"),SCAN_STOP("*E","DX-Scan stoppen"),RDS_RESET("*R","RDS-Reset");
    fun payload()=code+"\u0000"
}
internal enum class TefControlDecision { WAIT, CONFIRMED, UNCONFIRMED }

/**
 * Both documented PE5PVB UDP 9031 manual FM tuning formats.
 * App protocol: *T and frequency in 10 kHz units; StationList: integer Hz.
 * See UKW_DX_LOG.md for the firmware and Mod16 compatibility references.
 */
internal object TefRemoteCommand {
    const val PORT=9031
    // Older v2.00 firmware excludes exactly 108.00 MHz.
    private val range=8750..10799
    fun parse(input:String):Int?{
        val value=input.trim().replace(',','.')
        if(!value.matches(Regex("[0-9]{2,3}(?:\\.[0-9]{1,2})?")))return null
        val parts=value.split('.')
        val integer=parts[0].toIntOrNull()?:return null
        val fractional=parts.getOrNull(1)?.padEnd(2,'0')?.toIntOrNull()?:0
        return (integer*100+fractional).takeIf{it in range}
    }
    fun nearest(mhz:Double):Int=(mhz*100).roundToInt()
    fun label(frequency:Int):String=String.format(Locale.GERMANY,"%.2f",frequency/100.0)
    fun inputLabel(frequency:Int):String=String.format(Locale.US,"%.2f",frequency/100.0)
    fun controlDecision(action:TefControlAction,original:Int,sent:Long,received:Long?,data:TefTelemetry?,now:Long):TefControlDecision{
        val fresh=received!=null&&received>sent&&now-received in 0L..6_000L&&data!=null
        if(fresh){
            val d=data!!
            val confirmed=when(action){
                TefControlAction.SEEK_DOWN,TefControlAction.SEEK_UP -> !matches(original,d.mhz)
                TefControlAction.SCAN_START -> d.scanActive==true
                TefControlAction.SCAN_STOP -> d.scanActive==false
                // Fast RDS reacquisition can mask the reset. Never claim it without such a report.
                TefControlAction.RDS_RESET -> matches(original,d.mhz)&&d.pi.isBlank()&&d.ps.isBlank()&&d.radioText.isBlank()
            }
            if(confirmed)return TefControlDecision.CONFIRMED
        }
        val timeout=if(action==TefControlAction.SEEK_UP||action==TefControlAction.SEEK_DOWN)12_000L else 5_000L
        return if(now-sent>=timeout)TefControlDecision.UNCONFIRMED else TefControlDecision.WAIT
    }
    // NUL terminator also accommodates older firmware's C-string receiver.
    fun payload(frequency:Int,protocol:TefRemoteProtocol):String?=frequency.takeIf{it in range}?.let{
        when(protocol){
            TefRemoteProtocol.APP -> "*T"+it+"\u0000"
            TefRemoteProtocol.STATION_LIST -> "from=StationList;freq="+it*10_000+"\u0000"
        }
    }
    fun supported(frequency:Int)=frequency in range
    fun preferred(port:Int,version:String,learned:TefRemoteProtocol?=null):TefRemoteProtocol{
        if(learned!=null)return learned
        if(Regex("(?i)mod\\s*(16|17)\\b").containsMatchIn(version))return TefRemoteProtocol.APP
        if(port==9030)return TefRemoteProtocol.STATION_LIST
        // Newer stock versions have the mobile control protocol from 2.11.23.
        // Unrecognized versions use the modern logger protocol first.
        val stock=Regex("(?i)^v?(\\d{1,2})\\.(\\d{1,2})(?:\\.(\\d{1,2}))?$").matchEntire(version.trim())
        if(stock!=null){
            val major=stock.groupValues[1].toInt()
            val minor=stock.groupValues[2].toInt()
            val patch=stock.groupValues[3].toIntOrNull()?:0
            if(major==2&&minor==0&&patch==15)return TefRemoteProtocol.APP // Mod firmware may omit its suffix.
            if(major*10_000+minor*100+patch<21123)return TefRemoteProtocol.STATION_LIST
        }
        return TefRemoteProtocol.APP
    }
    // A single alternative command is permitted only with a NEW actual report
    // of the unchanged original frequency, not a stale signal/PS/PI snapshot.
    fun decide(target:Int,original:Int,sent:Long,received:Long?,mhz:Double?,now:Long,alternativeUsed:Boolean):TefTuneDecision{
        val fresh=received!=null&&received>sent&&now-received in 0L..6_000L&&mhz!=null
        if(fresh&&matches(target,mhz!!))return TefTuneDecision.CONFIRMED
        if(fresh&&!matches(original,mhz!!))return TefTuneDecision.STOP
        if(now-sent<5_000L)return TefTuneDecision.WAIT
        return if(fresh&&!alternativeUsed)TefTuneDecision.TRY_OTHER else TefTuneDecision.STOP
    }
    fun matches(frequency:Int,mhz:Double):Boolean=mhz.isFinite()&&abs(mhz-frequency/100.0)<0.001
    fun canSend(requestedSource:String,observedSource:String?,received:Long,requested:Long,now:Long,frequency:Int):Boolean=
        requestedSource==observedSource&&TefTelemetryParser.localIp(requestedSource)==requestedSource&&
            now-received in 0L..6_000L&&now-requested in 0L..2_500L&&frequency in range
}
