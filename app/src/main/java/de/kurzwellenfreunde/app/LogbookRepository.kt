package de.kurzwellenfreunde.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Local private SQLite database. No network and no transmission of logbook contents. */
internal class LogbookRepository private constructor(private val context: Context) {
    companion object {
        @Volatile private var instance: LogbookRepository? = null
        fun get(context: Context): LogbookRepository = instance ?: synchronized(this) {
            instance ?: LogbookRepository(context.applicationContext).also { instance = it }
        }
        private const val TABLE = "radio_log"
    }
    private val helper = object : SQLiteOpenHelper(context,"radio_logbook.db",null,2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE radio_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, utc_seconds INTEGER NOT NULL,
                frequency_khz REAL NOT NULL, station TEXT NOT NULL, contact_name TEXT NOT NULL, mode TEXT NOT NULL,
                own_call TEXT NOT NULL, own_qth TEXT NOT NULL, other_qth TEXT NOT NULL, country TEXT NOT NULL,
                site TEXT NOT NULL, language TEXT NOT NULL, report TEXT NOT NULL, received_report TEXT NOT NULL, notes TEXT NOT NULL,
                pi TEXT NOT NULL DEFAULT '', ps TEXT NOT NULL DEFAULT '', signal TEXT NOT NULL DEFAULT '',
                rx_lat TEXT NOT NULL DEFAULT '', rx_lon TEXT NOT NULL DEFAULT '', tx_lat TEXT NOT NULL DEFAULT '', tx_lon TEXT NOT NULL DEFAULT ''
            )""".trimIndent())
            db.execSQL("CREATE INDEX radio_log_time ON radio_log(utc_seconds DESC,id DESC)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if(oldVersion==1&&newVersion==2){
                listOf("pi","ps","signal","rx_lat","rx_lon","tx_lat","tx_lon").forEach{column->
                    db.execSQL("ALTER TABLE radio_log ADD COLUMN $column TEXT NOT NULL DEFAULT ''")
                }
            }else error("Unbekannte Logbuch-Schemamigration $oldVersion → $newVersion")
        }
    }
    private fun values(entry: RadioLogEntry) = ContentValues().apply {
        put("type",entry.type); put("utc_seconds",entry.utcSeconds); put("frequency_khz",entry.frequencyKHz)
        put("station",entry.station); put("contact_name",entry.contactName); put("mode",entry.mode)
        put("own_call",entry.ownCall); put("own_qth",entry.ownQth); put("other_qth",entry.otherQth)
        put("country",entry.country); put("site",entry.site); put("language",entry.language)
        put("report",entry.report); put("received_report",entry.receivedReport); put("notes",entry.notes)
        put("pi",entry.pi);put("ps",entry.ps);put("signal",entry.signal);put("rx_lat",entry.rxLat);put("rx_lon",entry.rxLon);put("tx_lat",entry.txLat);put("tx_lon",entry.txLon)
    }
    private fun read(cursor: Cursor): RadioLogEntry {
        fun string(name: String) = cursor.getString(cursor.getColumnIndexOrThrow(name))
        return RadioLogEntry(cursor.getLong(cursor.getColumnIndexOrThrow("id")),string("type"),
            cursor.getLong(cursor.getColumnIndexOrThrow("utc_seconds")),cursor.getDouble(cursor.getColumnIndexOrThrow("frequency_khz")),
            string("station"),string("contact_name"),string("mode"),string("own_call"),string("own_qth"),string("other_qth"),
            string("country"),string("site"),string("language"),string("report"),string("received_report"),string("notes"),string("pi"),string("ps"),string("signal"),string("rx_lat"),string("rx_lon"),string("tx_lat"),string("tx_lon"))
    }
    private fun query() = helper.readableDatabase.query(TABLE,null,null,null,null,null,"utc_seconds DESC,id DESC")

    suspend fun entries(): List<RadioLogEntry> = withContext(Dispatchers.IO) {
        query().use { cursor -> buildList { while(cursor.moveToNext()) add(read(cursor)) } }
    }
    suspend fun save(entry: RadioLogEntry): Long = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        if(entry.id == 0L) db.insertOrThrow(TABLE,null,values(entry))
        else {
            check(db.update(TABLE,values(entry),"id = ?",arrayOf(entry.id.toString())) == 1) { "Eintrag nicht mehr gefunden." }
            entry.id
        }
    }
    suspend fun delete(id: Long): Boolean = withContext(Dispatchers.IO) {
        helper.writableDatabase.delete(TABLE,"id = ?",arrayOf(id.toString())) == 1
    }
    suspend fun exportCsv(uri: Uri): Int = withContext(Dispatchers.IO) {
        var count = 0
        val stream = context.contentResolver.openOutputStream(uri,"w") ?: error("Datei kann nicht geöffnet werden.")
        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write("\uFEFF")
            writer.write(LogbookCsv.row(LogbookCsv.header));writer.write("\r\n")
            query().use { cursor ->
                while(cursor.moveToNext()) {
                    writer.write(LogbookCsv.record(read(cursor)));writer.write("\r\n");count++
                }
            }
        }
        count
    }
    suspend fun previewCsv(uri: Uri): LogbookImportPreview = withContext(Dispatchers.IO) {
        val stream=context.contentResolver.openInputStream(uri) ?: error("Datei kann nicht gelesen werden.")
        val bytes=stream.use { input ->
            val out=java.io.ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            while(true){
                val n=input.read(buffer);if(n<0)break
                require(out.size()+n<=8*1024*1024){"CSV ist zu groß (maximal 8 MB)."}
                out.write(buffer,0,n)
            }
            out.toByteArray()
        }
        val decoder=Charsets.UTF_8.newDecoder()
        decoder.onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
        LogbookCsvImport.parse(decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString())
    }

    suspend fun importEntries(entries:List<RadioLogEntry>):LogbookImportResult=withContext(Dispatchers.IO){
        val db=helper.writableDatabase
        fun key(e:RadioLogEntry)=e.copy(id=0,frequencyKHz=kotlin.math.round(e.frequencyKHz*1000)/1000)
        var added=0;var duplicates=0
        db.beginTransaction()
        try {
            val known=mutableSetOf<RadioLogEntry>()
            db.query(TABLE,null,null,null,null,null,null).use{cursor->while(cursor.moveToNext())known.add(key(read(cursor)))}
            for(e in entries){
                if(known.add(key(e))){db.insertOrThrow(TABLE,null,values(e));added++}else duplicates++
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        LogbookImportResult(added,duplicates)
    }

}
