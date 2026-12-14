package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.core.JsonTree
import com.abu3lhassan.daydan.core.JObj
import com.abu3lhassan.daydan.data.Codecs
import com.abu3lhassan.daydan.notes.CheckItem
import com.abu3lhassan.daydan.notes.InkStroke
import com.abu3lhassan.daydan.notes.Note
import com.abu3lhassan.daydan.notes.NoteFormat
import com.abu3lhassan.daydan.notes.Notes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NoteFormatTest {
    private val t0 = Instant.parse("2026-12-13T10:00:00Z")

    @Test fun enterContinuesBullet() {
        val before = "• milk"
        val after = "• milk\n"
        val r = NoteFormat.afterEdit(before, after, after.length)
        assertEquals("• milk\n• ", r.text); assertEquals(r.text.length, r.cursor)
    }

    @Test fun enterContinuesNumbering() {
        val r = NoteFormat.afterEdit("1. a\n2. b", "1. a\n2. b\n", 10)
        assertEquals("1. a\n2. b\n3. ", r.text)
    }

    @Test fun enterOnEmptyItemEndsTheList() {
        val r = NoteFormat.afterEdit("• a\n• ", "• a\n• \n", 7)
        assertEquals("• a\n", r.text); assertEquals(4, r.cursor)
    }

    @Test fun enterInPlainTextDoesNothing() {
        val r = NoteFormat.afterEdit("hello", "hello\n", 6)
        assertEquals("hello\n", r.text)
    }

    @Test fun bulletsToggleOnEverySelectedLine() {
        val r = NoteFormat.toggleBullets("a\nb\nc", 0, 3)   // selection covers lines a and b
        assertEquals("• a\n• b\nc", r.text)
        assertEquals("a\nb\nc", NoteFormat.toggleBullets(r.text, 0, 7).text)
    }

    @Test fun numbersReplaceBullets() {
        assertEquals("1. a\n2. b", NoteFormat.toggleNumbers("• a\n• b", 0, 7).text)
    }

    @Test fun textToChecklistAndBack() {
        val items = NoteFormat.toItems("• milk\n2. eggs\n\nbread")
        assertEquals(listOf("milk", "eggs", "bread"), items.map { it.text })
        assertEquals("☐ milk\n☑ eggs", NoteFormat.fromItems(listOf(CheckItem("milk", false), CheckItem("eggs", true))))
    }

    @Test fun inkPointsRoundTrip() {
        val s = InkStroke(0xFFD4AF37.toInt(), 0.01f, floatArrayOf(0.1f, 0.2f, 0.333f, 0.9f))
        val back = InkStroke.decode(s.encodePoints())
        assertEquals(4, back.size); assertEquals(0.333f, back[2], 0.001f)
    }

    @Test fun noteWithChecklistAndInkSurvivesJson() {
        val n = Note("n1", "shop", "", "sage", false, t0,
            items = listOf(CheckItem("milk", true), CheckItem("bread", false)),
            ink = listOf(InkStroke(-1, 0.02f, floatArrayOf(0f, 0f, 0.5f, 0.5f))))
        val back = Codecs.note(JObj.parse(JsonTree.stringify(Codecs.note(n)))!!)!!
        assertEquals(n.items, back.items)
        assertEquals(1, back.ink.size); assertEquals(0.5f, back.ink[0].points[3], 0.001f)
    }

    @Test fun oldNoteJsonHasNoItems() {
        val back = Codecs.note(JObj(mapOf("id" to "a", "title" to "t", "body" to "b", "updatedAt" to 0L)))!!
        assertTrue(back.items.isEmpty() && back.ink.isEmpty())
    }

    @Test fun searchFindsChecklistItems() {
        val n = Note("n", "", "", "paper", false, t0, items = listOf(CheckItem("حليب", false)))
        assertEquals(1, Notes.search(listOf(n), "حليب").size)
    }
}

class NoteFormatEmptyLineTest {
    @Test fun bulletOnEmptyNoteStartsAList() {
        val r = NoteFormat.toggleBullets("", 0, 0)
        assertEquals("• ", r.text); assertEquals(2, r.cursor); assertEquals(2, r.selEnd)
    }
    @Test fun numberOnEmptyLineAfterText() {
        val r = NoteFormat.toggleNumbers("title\n", 6, 6)
        assertEquals("title\n1. ", r.text); assertEquals(9, r.cursor)
    }
}
