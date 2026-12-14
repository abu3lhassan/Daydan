package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.calendar.Occasions
import com.abu3lhassan.daydan.data.DaydanStore
import com.abu3lhassan.daydan.data.Sections
import com.abu3lhassan.daydan.settings.Debouncer
import com.abu3lhassan.daydan.settings.atomicBackupWrite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class DaydanAndroidLogicTest {
    @get:Rule val tmp = TemporaryFolder()

    private val res = File("src/main/res").let { if (it.exists()) it else File("app/src/main/res") }

    @Test fun bundledOccasionsParse() {
        // empty until Ali approves docs/occasions-review.md
        assertEquals(emptyList<Any>(), Occasions.parse(File(res, "raw/occasions.json").readText()))
    }

    @Test fun occasionRulesAreEnforced() {
        val ok = """[{"id":"x","titleAr":"أ","titleEn":"A","kind":"birth","sources":[{"book":"mufid","date":{"month":7,"day":13},"quote":"نص"},{"book":"bahai","date":{"month":7,"day":14},"quote":"نص آخر"}],"localPractice":null,"displayDate":"mufid"}]"""
        val o = Occasions.parse(ok).single()
        assertEquals(7 to 13, o.month to o.day)
        assertEquals(listOf(14), o.otherDates.map { it.day })
        val local = ok.replace("\"localPractice\":null,\"displayDate\":\"mufid\"", "\"localPractice\":{\"month\":7,\"day\":14},\"displayDate\":\"local\"")
        assertEquals(14, Occasions.parse(local).single().day)
        for (bad in listOf(
            ok.replace("\"titleEn\":\"A\"", "\"titleEn\":\"\""),
            ok.replace("\"book\":\"bahai\"", "\"book\":\"wiki\""),
            ok.replace("\"quote\":\"نص\"", "\"quote\":\"\""),
            ok.replace("\"displayDate\":\"mufid\"", "\"displayDate\":\"local\""),
            "[" + ok.drop(1).dropLast(1) + "," + ok.drop(1),
        )) {
            try { Occasions.parse(bad); fail("accepted: $bad") } catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun backupRulesBackUpEveryStoreAndExcludeDeviceValues() {
        val files = listOf("xml/backup_rules.xml", "xml/data_extraction_rules.xml").map { File(res, it).readText() }
        val stores = Sections.all.map { DaydanStore.fileFor(it) } + listOf("daydan_data", "daydan_categories", "daydan_settings", "daydan_events")
        for (xml in files) {
            // exclude-only rules: everything not excluded is backed up
            assertFalse(xml.contains("<include"))
            stores.forEach { assertFalse("$it must be backed up", xml.contains("path=\"$it.xml\"")) }
            assertTrue(xml.contains("path=\"daydan_device.xml\""))
            assertTrue(xml.contains("path=\"daydan_security.xml\""))
            assertFalse(xml.contains("daydan_images"))
        }
        val extraction = files[1]
        assertEquals(2, Regex("path=\"daydan_device.xml\"").findAll(extraction).count()) // cloud and device transfer
    }

    @Test fun failedBackupNeverTouchesTheFile() {
        var opened = false
        try {
            atomicBackupWrite(tmp.newFile(), { out -> out.write(1); throw java.io.IOException("disk full") }, { opened = true; ByteArrayOutputStream() })
            fail()
        } catch (_: java.io.IOException) { }
        assertFalse(opened)
        val sink = ByteArrayOutputStream()
        assertEquals(3L, atomicBackupWrite(tmp.newFile(), { it.write(byteArrayOf(1, 2, 3)) }, { sink }))
        assertEquals(3, sink.size())
    }

    @Test fun manyQuickChangesWriteOnce() {
        val pending = mutableListOf<Runnable>()
        var writes = 0
        val d = Debouncer(30_000, { _, r -> pending += r }, { pending.remove(it) }) { writes++ }
        repeat(20) { d.poke() }
        assertEquals(1, pending.size)
        pending.toList().forEach { it.run() }
        assertEquals(1, writes)
    }
}
