package de.kurzwellenfreunde.app

import java.util.Locale
import kotlin.math.round

internal data class TefTelemetry(val mhz:Double,val pi:String,val ps:String,val dbuv:Double?)
internal object TefTelemetryParser {
    // PE5PVB UDP broadcast protocol, port 9100, src/logbook.cpp (see UKW_DX_LOG.md).
    // Only the format is used; independent decoder. Never sends a command to the radio.
    fun parse(row:String):TefTelemetry?{
        if(row.length !in 10..4096)return null
        val f=row.trimEnd('\r','\n').split(',')
        if(f.size !in 16..24||f[0] !in listOf("TEF6686","TEF6687","TEF6688","TEF6689"))return null
        if(f[1].isBlank()||f[1].length>40)return null
        val mhz=RadioLogDraft.fmMHz(f[4])?:return null
        val pi=f[5].trim().uppercase(Locale.ROOT).takeIf{it.matches(Regex("[0-9A-F]{4}"))&&it!="0000"}.orEmpty()
        val ps=f[14].trim().takeIf{it.length<=8&&it.none{c->c.isISOControl()}}.orEmpty()
        val parts=f[6].trim().split(Regex("\\s+"),limit=2)
        val level=if(parts.size==2)parts[0].toDoubleOrNull()?.takeIf{it.isFinite()}?.let{value->
            when(parts[1]){
                "dBμV","dBµV","dBuV"->value
                "dBf"->value-10.875
                "dBm"->value+108.7506126339
                else->null
            }
        }else null
        return TefTelemetry(mhz,pi,ps,level?.takeIf{it in -40.0..140.0}?.let{round(it*10)/10})
    }
    fun localIp(value:String):String? {
        val fields=value.trim().split('.')
        if(fields.size!=4||fields.any{!it.matches(Regex("0|[1-9][0-9]{0,2}"))})return null
        val n=fields.map{it.toIntOrNull()?.takeIf{v->v in 0..255}?:return null}
        if(n[3] !in 1..254)return null
        return if(n[0]==10||(n[0]==192&&n[1]==168)||(n[0]==172&&n[1] in 16..31)||(n[0]==169&&n[1]==254))n.joinToString(".")else null
    }
}
