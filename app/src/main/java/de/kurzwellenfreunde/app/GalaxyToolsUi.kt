package de.kurzwellenfreunde.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
internal fun GalaxyMemoryPanel(memories:List<GalaxyMemory>?,readReady:Boolean,tuneReady:Boolean,onLoad:()->Unit,onTune:(Long,GalaxyMode)->Unit){
    var expanded by rememberSaveable{mutableStateOf(false)}
    OutlinedButton(onClick={
        expanded=!expanded
        if(expanded&&memories==null&&readReady)onLoad()
    },modifier=Modifier.fillMaxWidth()){
        Text((if(expanded)"▾ " else "▸ ")+"Speicher · "+(memories?.size?.let{"$it benannt"}?:"schnell abstimmen"))
    }
    if(expanded){
        OutlinedButton(enabled=readReady,onClick=onLoad,modifier=Modifier.fillMaxWidth()){Text("Speicher vom ATS Mini lesen")}
        if(memories!=null&&memories.isEmpty())Text("Keine benannten Speicher gemeldet.",style=MaterialTheme.typography.bodySmall)
        memories.orEmpty().forEach{m->
            OutlinedButton(enabled=tuneReady,onClick={onTune(m.hz,m.mode)},modifier=Modifier.fillMaxWidth()){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Column(Modifier.weight(1f)){
                        Text(m.name,fontWeight=FontWeight.Bold)
                        Text(GalaxyControlMath.label(m.hz,m.mode)+" "+m.mode.unit+" · "+m.mode.name,style=MaterialTheme.typography.bodySmall)
                    }
                    Text("#${m.slot+1}",style=MaterialTheme.typography.labelSmall)
                }
            }
        }
        Text("Nur lesen und direkt abstimmen; keine Speicheränderung.",style=MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun GalaxyGuidePanel(ready:Boolean,onTune:(Long,GalaxyMode)->Unit){
    var expanded by rememberSaveable{mutableStateOf(false)}
    var selected by rememberSaveable{mutableIntStateOf(-1)}
    OutlinedButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){
        Text((if(expanded)"▾ " else "▸ ")+"Frequenzsammlung · ${GalaxyGuide.groups.sumOf{it.items.size}}")
    }
    if(expanded){
        Text("Bänder, Zeitzeichen, Wetterdaten und DX-Frequenzen wie auf der Galaxy-OS-Webseite; keine Live-Empfangsgarantie.",style=MaterialTheme.typography.bodySmall)
        GalaxyGuide.groups.forEachIndexed{i,g->
            OutlinedButton(onClick={selected=if(selected==i)-1 else i},modifier=Modifier.fillMaxWidth()){Text((if(selected==i)"▾ " else "▸ ")+g.name)}
            if(selected==i)g.items.forEach{item->
                OutlinedButton(enabled=ready,onClick={onTune(item.hz,item.mode)},modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.fillMaxWidth()){
                        Text(item.name,fontWeight=FontWeight.Bold)
                        Text(GalaxyControlMath.label(item.hz,item.mode)+" "+item.mode.unit+" · "+item.mode.name,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GalaxySweepPanel(fm:Boolean,ready:Boolean,busy:Boolean,scanning:Boolean,result:GalaxySweepResult?,
    progress:Int,onStart:(GalaxySweepSpec)->Unit,onTune:(Long,GalaxyMode)->Unit,onStopViewing:()->Unit){
    var expanded by rememberSaveable{mutableStateOf(false)}
    var from by rememberSaveable{mutableStateOf(if(fm)"87.50" else "7000")}
    var to by rememberSaveable{mutableStateOf(if(fm)"108.00" else "7200")}
    var mode by rememberSaveable{mutableStateOf(if(fm)GalaxyMode.FM else GalaxyMode.AM)}
    var step by rememberSaveable{mutableIntStateOf(if(fm)100 else 5)}
    OutlinedButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){
        Text((if(expanded)"▾ " else "▸ ")+(if(fm)"UKW-Spektrumscanner" else "Allband-Scanner")+(if(scanning)" · läuft" else if(result!=null)" · ${result.samples.size} Messpunkte" else ""))
    }
    if(!expanded)return
    Column(Modifier.fillMaxWidth().background(Color(0xFF030D27)).border(1.dp,Color(0xFF123A78)).padding(8.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(if(fm)"FM · 100 kHz Raster" else "AM / USB / LSB · Bereich bis 1000 kHz",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.tertiary)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            OutlinedTextField(from,{from=it.replace(',','.').take(14)},enabled=!busy,label={Text("Start "+mode.unit)},singleLine=true,
                modifier=Modifier.weight(1f),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            OutlinedTextField(to,{to=it.replace(',','.').take(14)},enabled=!busy,label={Text("Ende "+mode.unit)},singleLine=true,
                modifier=Modifier.weight(1f),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
        }
        if(!fm){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                listOf(GalaxyMode.AM,GalaxyMode.USB,GalaxyMode.LSB).forEach{m->
                    FilterChip(selected=mode==m,enabled=!busy,onClick={mode=m},label={Text(m.name)})
                }
            }
            Text("Schrittweite",style=MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                GalaxySweepSpec.hfSteps.forEach{k->
                    FilterChip(selected=step==k,enabled=!busy,onClick={step=k},label={Text("$k kHz")})
                }
            }
        }
        val spec=GalaxySweepSpec.parse(mode,from,to,step)
        Button(enabled=ready&&spec!=null,onClick={spec?.let(onStart)},modifier=Modifier.fillMaxWidth()){
            Text(if(fm)"UKW-Bereich messen" else "HF-Bereich messen")
        }
        if(spec==null)Text(if(fm)"Gültiger Bereich, durch 100 kHz teilbar."else"Bereich und Schritt prüfen (max. 1000 kHz und 201 Messpunkte).",style=MaterialTheme.typography.labelSmall)
        if(scanning){
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Scan läuft am Radio · $progress s",color=MaterialTheme.colorScheme.tertiary)
            OutlinedButton(onClick=onStopViewing,modifier=Modifier.fillMaxWidth()){Text("Anzeige beenden")}
        }
        if(result!=null){
            Text("${result.samples.size} tatsächliche RSSI-Messpunkte · ${result.spec.mode.name}",fontWeight=FontWeight.Bold)
            if(result.samples.isNotEmpty()){
                GalaxySpectrumPlot(result,ready,onTune)
                Text("Signalspitzen antippen zum Abstimmen; keine bestätigten Sender.",style=MaterialTheme.typography.labelSmall)
                result.peaks().take(12).forEach{peak->
                    OutlinedButton(enabled=ready,onClick={onTune(peak.hz,result.spec.mode)},modifier=Modifier.fillMaxWidth()){
                        Text(GalaxyControlMath.label(peak.hz,result.spec.mode)+" "+result.spec.mode.unit+" · "+peak.rssi+" dBµV · SNR "+peak.snr+" dB")
                    }
                }
            }else Text("Keine gültigen Messpunkte erhalten.",style=MaterialTheme.typography.bodySmall)
        }
        Text("Der ATS Mini misst und stellt den ursprünglichen Empfang wieder her. Keine Web-Stoppfunktion; bei Bedarf direkt am Radio abbrechen.",style=MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun GalaxySpectrumPlot(result:GalaxySweepResult,ready:Boolean,onTune:(Long,GalaxyMode)->Unit){
    val samples=result.samples
    val currentTune by rememberUpdatedState(onTune)
    val lowest=(samples.minOfOrNull{it.rssi}?:0).coerceAtMost(0)
    val highest=(samples.maxOfOrNull{it.rssi}?:1).coerceAtLeast(lowest+1)
    val range=(result.spec.last-result.spec.first).coerceAtLeast(1L).toFloat()
    val peaks=remember(result){result.peaks().take(12).map{it.hz}.toSet()}
    val background=Color(0xFF01040B)
    Canvas(Modifier.fillMaxWidth().height(170.dp).background(background).border(1.dp,Color(0xFF123A78))
        .pointerInput(result,ready){
            detectTapGestures{point->
                if(ready&&samples.isNotEmpty()&&size.width>0){
                    val wanted=result.spec.first+(point.x/size.width).coerceIn(0f,1f)*range
                    val peak=samples.minByOrNull{abs(it.hz-wanted)}
                    if(peak!=null)currentTune(peak.hz,result.spec.mode)
                }
            }
        }){
        if(size.width<=0f||size.height<=0f)return@Canvas
        for(i in 0..4){
            val y=i*size.height/4f
            drawLine(Color(0xFF123A78),Offset(0f,y),Offset(size.width,y),strokeWidth=1f)
        }
        var previous:GalaxySpectrumPoint?=null
        var last:Offset?=null
        samples.forEach{sample->
            val x=(sample.hz-result.spec.first)/range*size.width
            val y=size.height-(sample.rssi-lowest).toFloat()/(highest-lowest)*size.height
            val point=Offset(x,y.coerceIn(0f,size.height))
            drawLine(Color(0xFF167BFF),Offset(x,size.height),point,strokeWidth=2f)
            if(previous?.let{sample.hz-it.hz==result.spec.step}==true)last?.let{drawLine(Color(0xFF45DFFF),it,point,strokeWidth=2f)}
            if(sample.hz in peaks)drawCircle(Color(0xFFFFCC47),radius=4f,center=point)
            previous=sample;last=point
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Text(GalaxyControlMath.label(result.spec.first,result.spec.mode)+" "+result.spec.mode.unit,style=MaterialTheme.typography.labelSmall)
        Text("RSSI $lowest–$highest dBµV",style=MaterialTheme.typography.labelSmall)
        Text(GalaxyControlMath.label(result.spec.last,result.spec.mode)+" "+result.spec.mode.unit,style=MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun GalaxyInfoPanel(info:GalaxyDeviceInfo?,readReady:Boolean,onLoad:()->Unit,onOriginal:()->Unit){
    var expanded by rememberSaveable{mutableStateOf(false)}
    OutlinedButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){Text((if(expanded)"▾ " else "▸ ")+"Geräte- und Verbindungsinfos")}
    if(expanded){
        OutlinedButton(enabled=readReady,onClick=onLoad,modifier=Modifier.fillMaxWidth()){Text("Infos vom Radio lesen")}
        info?.let{
            listOf("Akku" to it.battery,"Geräteuhr" to it.clock,"Netzwerk" to it.network,"Radio-IP" to it.ip,"MAC" to it.mac,"Firmware" to it.firmware)
                .forEach{(label,value)->Text("$label: ${value.ifBlank{"—"}}",style=MaterialTheme.typography.bodySmall)}
        }
        Text("Informationen von der lokalen Controller-Hauptseite. Nicht gespeichert oder hochgeladen.",style=MaterialTheme.typography.labelSmall)
        OutlinedButton(enabled=readReady,onClick=onOriginal,modifier=Modifier.fillMaxWidth()){Text("Original-Webcontroller öffnen")}
        Text("Speicher bearbeiten, Konfiguration, Firmware und Patches bleiben im Originalcontroller.",style=MaterialTheme.typography.labelSmall)
    }
}
