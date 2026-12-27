package de.kurzwellenfreunde.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

// The independent native cockpit uses the colors and square panels of
// the owner's Galaxy OS web controller; no external asset or web view.
private val radioBg=Color(0xFF020611)
private val radioPanel=Color(0xFF030D27)
private val radioLine=Color(0xFF123A78)
private val radioBlue=Color(0xFF2585FF)
private val radioCyan=Color(0xFF45DFFF)
private val radioText=Color(0xFFE7F1FF)
private val radioMuted=Color(0xFF7192C6)
private val radioRed=Color(0xFFFF4A45)

// A B C D E F G segments in standard seven-segment positions.
private val digitSegments=intArrayOf(0x3f,0x06,0x5b,0x4f,0x66,0x6d,0x7d,0x07,0x7f,0x6f)
@Composable
internal fun RadioDigits(frequency:String,unit:String="MHz"){
    Canvas(Modifier.fillMaxWidth().height(76.dp).semantics{contentDescription="Frequenz $frequency $unit"}){
        val width=frequency.fold(0){total,c->total+if(c=='.')12 else 39}.toFloat()
        val scale=minOf(size.width/width,size.height/64f)
        val originX=(size.width-width*scale)/2
        val originY=(size.height-64f*scale)/2
        var position=0f
        fun segment(x:Float,y:Float,w:Float,h:Float,vertical:Boolean,on:Boolean){
            val color=if(on)radioBlue else Color(0xFF071A3A)
            val t=if(vertical)w/2 else h/2
            val vertices=if(vertical)listOf(Offset(x+w/2,y),Offset(x+w,y+t),Offset(x+w,y+h-t),Offset(x+w/2,y+h),Offset(x,y+h-t),Offset(x,y+t))
                else listOf(Offset(x,y+h/2),Offset(x+t,y),Offset(x+w-t,y),Offset(x+w,y+h/2),Offset(x+w-t,y+h),Offset(x+t,y+h))
            val path=Path()
            vertices.forEachIndexed{i,v->
                val px=originX+(position+v.x)*scale;val py=originY+v.y*scale
                if(i==0)path.moveTo(px,py) else path.lineTo(px,py)
            }
            path.close()
            drawPath(path,color)
        }
        frequency.forEach{c->
            if(c=='.'){
                drawCircle(radioBlue,3.8f*scale,Offset(originX+(position+5)*scale,originY+59*scale))
                position+=12
            }else{
                val bits=c.digitToIntOrNull()?.let{digitSegments[it]}?:0
                fun on(bit:Int)=(bits and (1 shl bit))!=0
                segment(5f,1f,25f,5f,false,on(0))
                segment(29f,5f,5f,25f,true,on(1))
                segment(29f,34f,5f,25f,true,on(2))
                segment(5f,58f,25f,5f,false,on(3))
                segment(1f,34f,5f,25f,true,on(4))
                segment(1f,5f,5f,25f,true,on(5))
                segment(5f,29.5f,25f,5f,false,on(6)||c=='-')
                position+=39
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TefRadioDisplay(data:TefTelemetry?,connected:Boolean,modifier:Modifier=Modifier){
    Column(modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF04112D),radioBg))).border(1.dp,radioLine).padding(10.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Text("UKW · FM",color=radioMuted,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold)
            Text(if(connected)"● LIVE" else "○ OFFLINE",color=if(connected)radioCyan else radioMuted,fontWeight=FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().background(radioBg).border(1.dp,radioLine).padding(8.dp),contentAlignment=Alignment.Center){
            Text(data?.ps?.ifBlank{"RDS —"}?:"TEF6686",color=radioCyan,fontFamily=FontFamily.Monospace,
                fontSize=22.sp,fontWeight=FontWeight.Bold,maxLines=1,modifier=Modifier.basicMarquee(iterations=Int.MAX_VALUE))
        }
        Box(Modifier.fillMaxWidth().background(radioBg).border(1.dp,radioLine).padding(8.dp)){
            Column(horizontalAlignment=Alignment.CenterHorizontally){
                if(data!=null)RadioDigits(String.format(Locale.US,"%.2f",data.mhz))
                else RadioDigits("--.--")
                Text("MHz",color=radioBlue,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold)
            }
        }
        Box(Modifier.fillMaxWidth().background(radioBg).border(1.dp,radioLine).padding(horizontal=8.dp,vertical=10.dp)){
            val rt=data?.radioText.orEmpty()
            Text(rt.ifBlank{"Radiotext —"},color=if(rt.isNotBlank())radioCyan else radioMuted,
                fontFamily=FontFamily.Monospace,maxLines=1,modifier=Modifier.fillMaxWidth().basicMarquee(iterations=Int.MAX_VALUE))
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            RadioStat("PI",data?.pi?.ifBlank{"—"}?:"—",Modifier.weight(1f))
            RadioStat("PEGEL",data?.dbuv?.let{String.format(Locale.US,"%.1f dBµV",it)}?:"—",Modifier.weight(1.45f))
            RadioStat("MODUS",when(data?.stereo){true->"STEREO";false->"MONO";null->"—"},Modifier.weight(1.1f),if(data?.stereo==true)radioRed else radioText)
        }
        if(data!=null){
            Text(listOfNotNull(data.pty?.let{"PTY $it"},if(data.tp==true)"TP" else null,if(data.ta==true)"TA" else null,
                if(data.scanActive==true)"SCAN" else null).joinToString(" · ").ifBlank{"RDS · PI / PS / RT"},
                color=radioMuted,style=MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun RadioStat(label:String,value:String,modifier:Modifier,color:Color=radioText){
    Column(modifier.background(radioPanel).border(1.dp,radioLine).padding(6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Text(label,color=radioMuted,style=MaterialTheme.typography.labelSmall,fontFamily=FontFamily.Monospace)
        Text(value,color=color,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.bodyMedium)
    }
}
