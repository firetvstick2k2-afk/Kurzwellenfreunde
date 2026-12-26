package de.kurzwellenfreunde.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils

/** One vector-style drawing routine for the preview and high-resolution PNG export. */
internal object QslCardRenderer {
    private data class Palette(val start:Int,val end:Int,val panel:Int,val accent:Int,val muted:Int,val text:Int)
    private fun palette(theme:QslTheme)=when(theme) {
        QslTheme.BLUE -> Palette(0xff06101e.toInt(),0xff102b4c.toInt(),0xff101c30.toInt(),
            0xff35a1ff.toInt(),0xffb9c9dc.toInt(),0xfff2f7ff.toInt())
        QslTheme.RETRO -> Palette(0xff171109.toInt(),0xff362314.toInt(),0xff241a10.toInt(),
            0xffffc45c.toInt(),0xffdfc5a5.toInt(),0xfffff1d8.toInt())
    }
    fun render(data:QslCardData,theme:QslTheme,width:Int=1800): Bitmap {
        require(width in 600..1800)
        val height=width*3/5
        val bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
        val c=Canvas(bitmap)
        c.scale(width/1200f,height/720f)
        val p=palette(theme)
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.shader=LinearGradient(0f,0f,1200f,720f,p.start,p.end,Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,1200f,720f,paint);paint.shader=null
        fun rect(x:Float,y:Float,r:Float,b:Float,color:Int,radius:Float=0f) {
            paint.color=color;paint.style=Paint.Style.FILL
            c.drawRoundRect(RectF(x,y,r,b),radius,radius,paint)
        }
        fun text(value:String,x:Float,y:Float,max:Float,size:Float,color:Int,bold:Boolean=false) {
            paint.color=color;paint.typeface=if(bold)Typeface.create("sans-serif",Typeface.BOLD) else Typeface.create("sans-serif",Typeface.NORMAL)
            paint.textSize=size
            val clean=value.replace('\n',' ').replace('\r',' ')
            val measured=paint.measureText(clean)
            if(measured>max&&measured>0)paint.textSize=(size*max/measured).coerceAtLeast(16f)
            c.drawText(TextUtils.ellipsize(clean,paint,max,TextUtils.TruncateAt.END).toString(),x,y,paint)
        }
        fun field(label:String,value:String,x:Float,y:Float,max:Float) {
            text(label,x,y,max,17f,p.muted,true)
            text(value,x,y+34f,max,30f,p.text,true)
        }
        rect(0f,0f,1200f,9f,p.accent)
        // Own original signal motif, kept behind the header.
        paint.color=p.accent;paint.alpha=20;paint.style=Paint.Style.STROKE;paint.strokeWidth=2f
        for(i in 0..4)c.drawCircle(1080f,120f,30f+i*28f,paint)
        paint.style=Paint.Style.FILL;paint.alpha=255
        text("KURZWELLENFREUNDE",44f,59f,690f,24f,p.accent,true)
        text(data.kind,44f,98f,1060f,23f,p.muted,true)
        text(data.ownCall,44f,172f,790f,64f,p.text,true)
        text("MEIN QTH",900f,115f,252f,16f,p.muted,true)
        text(data.ownQth,900f,157f,252f,33f,p.accent,true)
        rect(44f,197f,1156f,537f,p.panel,16f)
        text("AN / TO",68f,234f,1040f,18f,p.accent,true)
        text(data.other,68f,286f,1040f,43f,p.text,true)
        text(data.otherQth,68f,321f,1040f,21f,p.muted)
        rect(68f,341f,1132f,343f,p.accent)
        field("DATUM",data.date,68f,374f,244f)
        field("UTC",data.time,334f,374f,124f)
        field("FREQUENZ",data.frequency,485f,374f,280f)
        field("BETRIEBSART",data.mode,805f,374f,320f)
        text("EMPFANG / RAPPORT",68f,453f,1040f,17f,p.muted,true)
        text(data.report,68f,490f,1050f,28f,p.text,true)
        val greeting=data.greeting.trim()
        if(greeting.isNotBlank()) {
            paint.color=p.text;paint.textSize=25f;paint.typeface=Typeface.create("sans-serif",Typeface.NORMAL)
            val layout=StaticLayout.Builder.obtain(greeting,0,greeting.length,paint,1060)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(3)
                .setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
            c.save();c.translate(68f,558f);layout.draw(c);c.restore()
        }
        rect(44f,666f,1156f,668f,p.accent)
        text("QSL · ${if(data.kind.startsWith("SWL")||data.kind.startsWith("UKW-DX"))"Eigener Empfangsbericht" else "Eigene QSO-Bestätigung"}",44f,696f,800f,18f,p.muted)
        text("73!",1050f,696f,106f,23f,p.accent,true)
        return bitmap
    }
}
