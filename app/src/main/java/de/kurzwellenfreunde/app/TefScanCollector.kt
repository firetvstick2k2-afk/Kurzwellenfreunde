package de.kurzwellenfreunde.app

internal data class TefScanReading(val frequency:Int,val peakDbuv:Double?,val pi:String,val ps:String)

/**
 * The hardware scan reports live frequency/level snapshots via UDP 9100.
 * A table contains observed scan reports only, not a fabricated full band sweep.
 * 10 kHz keys are bounded by the FM band, with one result per frequency.
 */
internal class TefScanCollector(initial:Int){
    private val rows=mutableMapOf<Int,TefScanReading>()
    private var last=initial
    private var moved=false
    var bandEnd=false
        private set
    fun observe(data:TefTelemetry):Boolean{
        if(data.scanActive!=true||!data.mhz.isFinite())return false
        val freq=TefRemoteCommand.nearest(data.mhz)
        if(freq !in 8750..10800)return false
        val movedBefore=moved
        if(freq!=last)moved=true
        val old=rows[freq]
        val newPi=data.pi.takeIf{it.matches(Regex("[0-9A-F]{4}"))&&it!="0000"}.orEmpty()
        val pi=newPi.ifBlank{old?.pi.orEmpty()}
        val ps=when{
            newPi.isNotBlank()&&old?.pi!=newPi -> data.ps
            newPi.isBlank()&&old?.pi?.isNotBlank()==true -> old?.ps.orEmpty()
            else -> data.ps.ifBlank{old?.ps.orEmpty()}
        }
        val peak=listOfNotNull(old?.peakDbuv,data.dbuv?.takeIf{it.isFinite()&&it in -40.0..140.0}).maxOrNull()
        rows[freq]=TefScanReading(freq,peak,pi,ps)
        val wrap=movedBefore&&last>=10780&&freq<=8800&&freq<last
        last=freq
        if(moved&&(freq>=10790||wrap))bandEnd=true
        return bandEnd
    }
    fun readings():List<TefScanReading> = rows.values.sortedWith(
        compareByDescending<TefScanReading>{it.pi.isNotBlank()}.thenByDescending{it.peakDbuv?:Double.NEGATIVE_INFINITY}.thenBy{it.frequency})
}
