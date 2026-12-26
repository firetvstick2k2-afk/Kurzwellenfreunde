package de.kurzwellenfreunde.app

import org.junit.Assert.*
import org.junit.Test

class LogbookCsvImportTest {
    private val first=RadioLogDraft(date="2026-12-26",time="18:45",frequency="6070,5",station="Test; \"Sender\"",report="-12",notes="Zeile 1\nZeile 2")
        .toEntry()!!
    @Test fun ownCsvRoundTripWithBomAndQuotedMultiline() {
        val csv="\uFEFF"+LogbookCsv.row(LogbookCsv.header)+"\r\n"+LogbookCsv.record(first)+"\r\n"
        val result=LogbookCsvImport.parse(csv)
        assertEquals(0,result.rejected)
        assertEquals(listOf(first),result.entries)
    }
    @Test fun invalidRowsAreSkippedAndShownInPreview() {
        val csv=LogbookCsv.row(LogbookCsv.header)+"\n"+LogbookCsv.record(first).replace("\"6070,500\"","\"NaN\"")+"\n"+LogbookCsv.record(first)
        val result=LogbookCsvImport.parse(csv)
        assertEquals(1,result.rejected)
        assertEquals(listOf(first),result.entries)
    }
    @Test fun unknownHeaderAndStructuralErrorsRefused() {
        for(value in listOf("Anderes;Format\n",LogbookCsv.row(LogbookCsv.header)+"\n\"unterbrochen")){
            assertTrue(runCatching{LogbookCsvImport.parse(value)}.isFailure)
        }
    }
}
