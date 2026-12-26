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
        if(f.size !in 16..28||f[0].trim().removePrefix("\uFEFF") !in listOf("TEF6686","TEF6687","TEF6688","TEF6689"))return null
        if(f[1].isBlank()||f[1].length>40)return null
        // getCurrentDateTime(true) expands into date,time,UTC offset, then an empty column.
        // Without RTC it returns "-,-". Some variants use one combined timestamp.
        val date=Regex("(?:[0-9]{2}[-/][0-9]{2}[-/][0-9]{4}|[0-9]{4}-[0-9]{2}-[0-9]{2})")
        val time=Regex("[0-9]{1,2}:[0-9]{2}:[0-9]{2}(?: [AP]M)?",RegexOption.IGNORE_CASE)
        val offset=Regex("(?:UTC|GMT)?\\s*[+-]?[0-9]{1,2}(?::[0-9]{2}|\\.[0-9]{1,2})?",RegexOption.IGNORE_CASE)
        val base=when{
            f[3].trim()=="-"&&f[4].trim()=="-"->5
            date.matches(f[3].trim())&&time.matches(f[4].trim())&&offset.matches(f[5].trim())&&f[6].isBlank()->7
            date.matches(f[3].trim())&&time.matches(f[4].trim())&&offset.matches(f[5].trim())->6
            date.matches(f[3].trim())&&time.matches(f[4].trim())->5
            f[3].trim().matches(Regex("${date.pattern}[ T]${time.pattern}"))->4
            else->return null
        }
        if(f.size<=base+11)return null
        val mhz=RadioLogDraft.fmMHz(f[base])?:return null
        val pi=f[base+1].trim().uppercase(Locale.ROOT).takeIf{it.matches(Regex("[0-9A-F]{4}"))&&it!="0000"}.orEmpty()
        val ps=f[base+10].trim().takeIf{it.length<=8&&it.none{c->c.isISOControl()}}.orEmpty()
        val parts=f[base+2].trim().split(Regex("\\s+"),limit=2)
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

/** Legacy PE5PVB StationList messages (UDP 9030): each datagram updates one field.
 * Never interprets a signal-only packet as a known frequency. */
internal class LegacyTefAssembler {
    private var id:Int?=null
    private var mhz:Double?=null
    private var pi=""
    private var ps=""
    private var level:Double?=null
    private var last:Long?=null
    private val pattern=Regex("^from=TEF_tuner[ _]([0-9]{1,3});(freq|PI|PS|RcvLevel)=([^\\r\\n]*)$")
    private fun reset(){id=null;mhz=null;pi="";ps="";level=null;last=null}
    fun accept(row:String,now:Long):Boolean{
        if(row.length>256)return false
        if(last?.let{now-it>6_000}==true)reset()
        val match=pattern.matchEntire(row.trimEnd('\r','\n'))?:return false
        val (device,key,value)=match.destructured
        val n=device.toIntOrNull()?.takeIf{it in 0..255}?:return false
        if(id!=null&&id!=n)return false
        when(key){
            "freq"->{
                val hz=value.takeIf{it.matches(Regex("[0-9]{7,9}"))}?.toLongOrNull()?:return false
                val next=(hz/1_000_000.0).takeIf{it in 87.5..108.0}
                if(next!=mhz||next==null){pi="";ps="";level=null}
                mhz=next
            }
            "PI"->{
                if(mhz==null)return true
                val next=value.trim().uppercase(Locale.ROOT).takeIf{it.matches(Regex("[0-9A-F]{4}"))&&it!="0000"}.orEmpty()
                if(pi.isNotBlank()&&pi!=next)ps=""
                pi=next
            }
            "PS"->{
                if(mhz==null)return true
                if(!value.matches(Regex("[0-9A-Fa-f]{16}")))return false
                val chars=value.chunked(2).map{it.toInt(16)}
                ps=if(chars.all{it==0||it in 32..126}) chars.map{if(it==95||it==0)' ' else it.toChar()}.joinToString("").trim() else ""
            }
            "RcvLevel"->{
                val v=value.toDoubleOrNull()?.takeIf{it.isFinite()&&it in -40.0..140.0}?:return false
                level=v
            }
        }
        id=n;last=now
        return true
    }
    fun snapshot(now:Long):TefTelemetry?{
        if(last?.let{now-it>6_000}!=false){reset();return null}
        return mhz?.let{TefTelemetry(it,pi,ps,level)}
    }
}
