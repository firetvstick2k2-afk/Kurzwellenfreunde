package de.kurzwellenfreunde.app

internal data class GalaxyMemory(val slot:Int,val name:String,val hz:Long,val mode:GalaxyMode)
internal data class GalaxyGuideEntry(val name:String,val hz:Long,val mode:GalaxyMode)
internal data class GalaxyGuideGroup(val name:String,val items:List<GalaxyGuideEntry>)

// Same fixed tuning references as the owner's Galaxy OS 1.1 main page.
// The list is a tuning guide, not proof of on-air reception.
internal object GalaxyGuide{
    private fun group(name:String,vararg entries:GalaxyGuideEntry)=GalaxyGuideGroup(name,entries.toList())
    private fun e(name:String,hz:Long,mode:GalaxyMode)=GalaxyGuideEntry(name,hz,mode)
    private val usb=GalaxyMode.USB
    private val lsb=GalaxyMode.LSB
    private val am=GalaxyMode.AM
    val groups=listOf(
        group("Internationale Baken",
            e("20 m · IARU-Bake",14_100_000,usb),e("17 m · IARU-Bake",18_110_000,usb),e("15 m · IARU-Bake",21_150_000,usb),
            e("12 m · IARU-Bake",24_930_000,usb),e("10 m · IARU-Bake",28_200_000,usb)),
        group("DWD · Wetterdaten",
            e("DWD RTTY",3_855_000,usb),e("DWD RTTY",4_583_000,usb),e("DWD RTTY",7_646_000,usb),
            e("DWD Wetterfax",7_880_000,usb),e("DWD RTTY",10_100_800,usb),e("DWD RTTY",11_039_000,usb),
            e("DWD Wetterfax",13_882_500,usb),e("DWD RTTY",14_467_300,usb)),
        group("Zeitzeichen",
            e("WWV / WWVH",2_500_000,am),e("WWV / WWVH",5_000_000,am),e("WWV / WWVH",10_000_000,am),
            e("WWV / WWVH",15_000_000,am),e("WWV",20_000_000,am),e("WWV · experimentell",25_000_000,am)),
        group("Kurzwellen-Rundfunkbänder",
            e("75 m",3_950_000,am),e("60 m",5_000_000,am),e("49 m",6_000_000,am),e("41 m",7_300_000,am),
            e("31 m",9_500_000,am),e("25 m",11_800_000,am),e("19 m",15_100_000,am),e("16 m",17_500_000,am)),
        group("Amateurfunkbänder",
            e("80 m",3_700_000,lsb),e("40 m",7_100_000,lsb),e("20 m",14_200_000,usb),e("17 m",18_130_000,usb),
            e("15 m",21_285_000,usb),e("12 m",24_950_000,usb),e("10 m",28_400_000,usb)),
        group("Mystery / Zahlensender",
            e("The Buzzer · UVB-76",4_625_000,usb),e("V32",7_910_000,usb),e("V32 Alternative",7_842_000,usb)),
        group("Digitale Signale",
            e("HF-Daten",10_150_000,usb),e("HF-Daten",14_070_000,usb),e("HF-Daten",21_070_000,usb))
    )
}
internal data class GalaxySweepSpec(val mode:GalaxyMode,val first:Long,val last:Long,val step:Long){
    init{
        require(last>first&&step>0&&(last-first)%step==0L)
        require(GalaxyControlMath.valid(first,mode)&&GalaxyControlMath.valid(last,mode))
        if(mode==GalaxyMode.FM)require(first%100_000L==0L&&last%100_000L==0L&&step==100_000L&&(last-first)/step+1<=441)
        else require(first>=150_000L&&first%1000L==0L&&last%1000L==0L&&step%1000L==0L&&step/1000L in 5L..1000L&&
            (step/1000L).toInt() in listOf(5,10,25,50,100,250,500,1000)&&last-first<=1_000_000L&&(last-first)/step+1<=201)
    }
    val fm get()=mode==GalaxyMode.FM
    val startPath get()=if(fm)"/spectrum/start" else "/all-spectrum/start"
    val resultPath get()=if(fm)"/spectrum.json" else "/all-spectrum.json"
    val count get()=((last-first)/step+1).toInt()
    fun form()=if(fm)"start_hz=$first&end_hz=$last&mode=FM&step_hz=$step"
        else "start_khz=${first/1000}&end_khz=${last/1000}&mode=${mode.name}&step_khz=${step/1000}"
    fun accepts(hz:Long)=hz in first..last&&(hz-first)%step==0L
    companion object{
        val hfSteps=listOf(5,10,25,50,100,250,500,1000)
        fun parse(mode:GalaxyMode,from:String,to:String,stepKHz:Int):GalaxySweepSpec?{
            val first=GalaxyControlMath.parse(from,mode)?:return null
            val last=GalaxyControlMath.parse(to,mode)?:return null
            val step=stepKHz*1000L
            if(last<=first||step<=0||(last-first)%step!=0L)return null
            val count=(last-first)/step+1
            if(mode==GalaxyMode.FM){
                if(stepKHz!=100||first%100000L!=0L||last%100000L!=0L||count !in 2L..441L)return null
            }else{
                if(stepKHz !in hfSteps||first%1000L!=0L||last%1000L!=0L||first<150_000L||last-first>1_000_000L||count !in 2L..201L)return null
            }
            return GalaxySweepSpec(mode,first,last,step)
        }
    }
}
internal data class GalaxySpectrumPoint(val hz:Long,val rssi:Int,val snr:Int)
internal data class GalaxySweepResult(val spec:GalaxySweepSpec,val samples:List<GalaxySpectrumPoint>){
    // Local maxima of real measured RSSI. They are signal candidates, not confirmed stations.
    fun peaks():List<GalaxySpectrumPoint> = samples.filterIndexed{index,p->
        val left=samples.getOrNull(index-1)?.rssi?:-1
        val right=samples.getOrNull(index+1)?.rssi?:-1
        p.rssi>=left&&p.rssi>=right&&(p.rssi>left||p.rssi>right)
    }.sortedByDescending{it.rssi}
}

internal data class GalaxyDeviceInfo(val battery:String,val clock:String,val network:String,val ip:String,val mac:String,val firmware:String)
internal object GalaxyDeviceInfoParser{
    fun parse(html:String):GalaxyDeviceInfo?{
        if(!html.contains("GALAXY OS",ignoreCase=true))return null
        val from=html.indexOf("<DIV CLASS=\"GRID\">",ignoreCase=true)
        if(from<0)return null
        val block=html.substring(from).substringBefore("<SCRIPT>")
        val values=Regex("<SPAN CLASS=\"VALUE\">(.*?)</SPAN>",setOf(RegexOption.IGNORE_CASE,RegexOption.DOT_MATCHES_ALL))
            .findAll(block).take(8).map{m->
                m.groupValues[1].replace(Regex("<[^>]*>"),"").replace("&amp;","&").replace("&quot;","\"")
                    .replace("&#39;","'").replace("&lt;","<").replace("&gt;",">").replace("&nbsp;"," ").trim().take(128)
            }.toList()
        if(values.size!=8)return null
        return GalaxyDeviceInfo(values[2],values[3],values[4],values[5],values[6],values[7])
    }
}
