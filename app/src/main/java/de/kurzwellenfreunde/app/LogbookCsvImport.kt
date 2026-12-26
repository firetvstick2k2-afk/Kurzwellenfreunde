package de.kurzwellenfreunde.app

internal data class LogbookImportPreview(val entries:List<RadioLogEntry>,val rejected:Int)
internal data class LogbookImportResult(val added:Int,val duplicates:Int)

/** Strict reader for our own semicolon-separated, fully quoted CSV export format. */
internal object LogbookCsvImport {
    private const val MAX_ROWS=10000
    private fun unprotect(value:String):String {
        if(!value.startsWith("'"))return value
        val candidate=value.substring(1)
        val first=candidate.trimStart().firstOrNull()
        return if((first!=null && first in listOf('=','+','-','@')) ||
            candidate.firstOrNull()?.let{it in listOf('\t','\r','\n')}==true)candidate else value
    }
    fun parse(text:String):LogbookImportPreview {
        require(text.length<=8*1024*1024){"CSV ist zu groß."}
        val data=text.removePrefix("\uFEFF")
        var index=0
        fun newline(){if(index<data.length&&data[index]=='\r')index++;if(index<data.length&&data[index]=='\n')index++}
        fun row():List<String> {
            val fields=mutableListOf<String>()
            while(true){
                require(index<data.length&&data[index]=='"'){"Unerwartetes CSV-Format."}
                index++
                val value=StringBuilder()
                var closed=false
                while(index<data.length){
                    val ch=data[index++]
                    if(ch=='"'){
                        if(index<data.length&&data[index]=='"'){value.append('"');index++}
                        else{closed=true;break}
                    }else value.append(ch)
                    require(value.length<=10000){"CSV-Feld ist zu lang."}
                }
                require(closed){"CSV unvollständig."}
                fields.add(value.toString())
                require(fields.size<=LogbookCsv.header.size){"Zu viele CSV-Spalten."}
                if(index>=data.length)return fields
                when(data[index]){
                    ';'->{index++}
                    '\r','\n'->{newline();return fields}
                    else->error("Unerwarteter CSV-Trenner.")
                }
            }
        }
        val header=row()
        require(header==LogbookCsv.header||header==LogbookCsv.legacyHeader){"Keine Kurzwellenfreunde-Logbuch-CSV."}
        val entries=mutableListOf<RadioLogEntry>();var rejected=0;var count=0
        while(index<data.length){
            if(data[index]=='\r'||data[index]=='\n'){newline();continue}
            val fields=row().map(::unprotect);count++;require(count<=MAX_ROWS){"Maximal $MAX_ROWS CSV-Einträge."}
            if(fields.size!=header.size){rejected++;continue}
            val draft=RadioLogDraft(type=fields[0],date=fields[1],time=fields[2],frequency=if(fields[0]=="UKW-DX")fields[3].replace(',','.').toDoubleOrNull()?.let{(it/1000).toString()}.orEmpty()else fields[3],station=fields[4],
                contactName=fields[5],mode=fields[6],ownCall=fields[7],ownQth=fields[8],otherQth=fields[9],
                country=fields[10],site=fields[11],language=fields[12],report=fields[13],receivedReport=fields[14],notes=fields[15],pi=fields.getOrElse(16){""},ps=fields.getOrElse(17){""},signal=fields.getOrElse(18){""},rxLat=fields.getOrElse(19){""},rxLon=fields.getOrElse(20){""},txLat=fields.getOrElse(21){""},txLon=fields.getOrElse(22){""})
            val entry=draft.toEntry()
            if(entry==null)rejected++ else entries.add(entry)
        }
        return LogbookImportPreview(entries,rejected)
    }
}
