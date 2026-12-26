package de.kurzwellenfreunde.app

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * StationList frequency request, UDP 9031. Frequency is an integer in Hz.
 * Reference: PE5PVB v2.00 and main, src/comms.cpp (see UKW_DX_LOG.md).
 * Independent implementation; only manual FM receiver tuning is supported.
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
    // NUL terminator also accommodates older firmware's C-string receiver.
    fun payload(frequency:Int):String?=frequency.takeIf{it in range}?.let{"from=StationList;freq="+it*10_000+"\u0000"}
    fun matches(frequency:Int,mhz:Double):Boolean=mhz.isFinite()&&abs(mhz-frequency/100.0)<0.001
    fun canSend(requestedSource:String,observedSource:String?,received:Long,requested:Long,now:Long,frequency:Int):Boolean=
        requestedSource==observedSource&&TefTelemetryParser.localIp(requestedSource)==requestedSource&&
            now-received in 0L..6_000L&&now-requested in 0L..2_500L&&frequency in range
}
