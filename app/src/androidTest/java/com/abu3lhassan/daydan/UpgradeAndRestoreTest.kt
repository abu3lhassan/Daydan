package com.abu3lhassan.daydan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.abu3lhassan.daydan.backup.BackupException
import com.abu3lhassan.daydan.backup.BackupFiles
import com.abu3lhassan.daydan.backup.BackupProblem
import com.abu3lhassan.daydan.backup.BackupSettings
import com.abu3lhassan.daydan.backup.BackupSnapshot
import com.abu3lhassan.daydan.backup.CurrentData
import com.abu3lhassan.daydan.backup.ImportMode
import com.abu3lhassan.daydan.backup.commitImport
import com.abu3lhassan.daydan.backup.planImport
import com.abu3lhassan.daydan.backup.stageBackup
import com.abu3lhassan.daydan.backup.validateStagedImage
import com.abu3lhassan.daydan.backup.writeBackupV2
import com.abu3lhassan.daydan.events.InvitationTemplate
import com.abu3lhassan.daydan.events.PlaceSnapshot
import com.abu3lhassan.daydan.events.ShareEvent
import com.abu3lhassan.daydan.events.invitationPhotoChoice
import com.abu3lhassan.daydan.events.loadEventsChecked
import com.abu3lhassan.daydan.events.loadTemplatesChecked
import com.abu3lhassan.daydan.events.saveEvents
import com.abu3lhassan.daydan.events.saveTemplates
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class UpgradeAndRestoreTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val category = Category("اختبار", "Review")
    private val template = InvitationTemplate(
        id = "review-template", name = "Review invitation", body = "{title}"
    )
    private val image get() = File(getImagesDir(context), "review-upgrade.png")

    private fun fixturePlace(path: String) = Place(
        id = "review-place", placeName = "Review location", title = "Building 12",
        url = "https://maps.app.goo.gl/ReviewA", description = "Public description",
        privateNotes = "Private review note", categoryAr = category.ar, categoryEn = category.en,
        images = listOf(path), rating = 4, favorite = true, pinned = true,
        createdAt = 1L, updatedAt = 2L
    )

    private fun fixtureEvent(path: String) = ShareEvent(
        id = "review-event", title = "Review event", placeId = "review-place",
        place = PlaceSnapshot("Review location", "Building 12", "https://maps.app.goo.gl/ReviewA"),
        date = "2026-12-05", time = "20:30", templateId = template.id,
        invitationText = "Saved custom text", textEdited = true, invitationPhoto = path
    )

    private fun requireDisposableInstall() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("daydanDisposable") == "true")
        assertTrue(context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0)
    }

    @Test
    fun seedBaseline() {
        requireDisposableInstall()
        assertEquals("1.2.1", appVersionName(context))
        assertTrue(loadPlacesChecked(context).value.isEmpty())
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.CYAN)
        image.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
        savePlaces(context, listOf(fixturePlace(image.absolutePath)))
        saveCategories(context, listOf(category))
        saveEvents(context, listOf(fixtureEvent(image.absolutePath)))
        saveTemplates(context, listOf(template))
        saveBoolean(context, "arabic", false)
        saveBoolean(context, "darkMode", true)
        savePin(context, "6842")
        listOf("daydan_data", "daydan_categories", "daydan_events", "daydan_settings", "daydan_security").forEach {
            // Instrumentation exits immediately after the test, so wait for the app's asynchronous writes.
            assertTrue(context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().commit())
        }
        assertTrue(hasPin(context))
        assertEquals(fixturePlace(image.absolutePath), loadPlacesChecked(context).value.single())
    }

    @Test
    fun verifyUpgradeAndRestore() {
        requireDisposableInstall()
        assertEquals(6L, appVersionCode(context))
        assertTrue(hasPin(context))
        assertFalse(checkPin(context, "1234"))
        assertTrue(checkPin(context, "6842"))
        val storedPin = context.getSharedPreferences("daydan_security", Context.MODE_PRIVATE)
            .getString("pin_hash", "")
        assertTrue(storedPin.orEmpty().startsWith("v2:"))
        assertTrue(checkPin(context, "6842"))
        val places = loadPlacesChecked(context).value
        val categories = loadCategoriesChecked(context).value
        val events = loadEventsChecked(context).value
        val templates = loadTemplatesChecked(context).value
        assertEquals(fixturePlace(image.absolutePath), places.single())
        assertEquals(listOf(category), categories)
        assertEquals(fixtureEvent(image.absolutePath), events.single())
        assertTrue(template in templates)
        assertFalse(loadBoolean(context, "arabic", true))
        val originalBytes = image.readBytes()

        val output = ByteArrayOutputStream()
        writeBackupV2(
            output,
            BackupSnapshot(places, categories, BackupSettings(false, true), events, templates, 1L,
                appVersionName(context), appVersionCode(context)),
            { openImageInputStream(context, it) }
        )

        val staging = BackupFiles.newStagingDir(context)
        try {
            val staged = stageBackup(ByteArrayInputStream(output.toByteArray()), staging, ::validateStagedImage, { false })
            val current = CurrentData(places, categories, events, templates)
            val skipPlan = planImport(current, staged, ImportMode.SKIP_DUPLICATES, getImagesDir(context))
            assertEquals(0, skipPlan.placesAdded)
            assertEquals(1, skipPlan.placesSkipped)
            val mergePlan = planImport(current, staged, ImportMode.MERGE_ALL, getImagesDir(context))
            assertEquals(2, mergePlan.places.map { it.id }.distinct().size)
            val restore = planImport(current, staged, ImportMode.REPLACE_ALL, getImagesDir(context))
            commitImport(context, restore)
            val recoveredPlace = loadPlacesChecked(context).value.single()
            val recoveredPath = recoveredPlace.images.single()
            assertEquals(fixturePlace(recoveredPath), recoveredPlace)
            assertEquals(fixtureEvent(recoveredPath), loadEventsChecked(context).value.single())
            assertEquals(listOf(category), loadCategoriesChecked(context).value)
            assertTrue(template in loadTemplatesChecked(context).value)
            assertArrayEquals(originalBytes, File(recoveredPath).readBytes())
            assertFalse(BackupFiles.journal(context).exists())
        } finally {
            BackupFiles.deleteStagingDir(context, staging)
        }
    }

    @Test
    fun verifyDetachedInvitationAndIncompleteBackup() {
        requireDisposableInstall()
        val place = loadPlacesChecked(context).value.single()
        val originalPhoto = File(place.images.single())
        val originalBytes = originalPhoto.readBytes()
        val detached = fixtureEvent(originalPhoto.absolutePath).copy(placeId = "removed-place")
        val current = CurrentData(listOf(place), listOf(category), listOf(detached), listOf(template))
        val staging = BackupFiles.newStagingDir(context)

        try {
            val incomplete = """{"format":"daydan-backup","formatVersion":3,"categories":[]}"""
            try {
                stageBackup(ByteArrayInputStream(incomplete.toByteArray()), staging, ::validateStagedImage, { false })
                fail("Incomplete backup must be rejected before import planning")
            } catch (e: BackupException) {
                assertEquals(BackupProblem.DAMAGED, e.problem)
            }
            assertEquals(listOf(place), loadPlacesChecked(context).value)

            val output = ByteArrayOutputStream()
            val snapshot = BackupSnapshot(emptyList(), listOf(category), BackupSettings(false, true),
                listOf(detached), listOf(template), 1L, appVersionName(context), appVersionCode(context))
            val stats = writeBackupV2(output, snapshot, { openImageInputStream(context, it) })
            assertEquals(1, stats.imagesWritten)
            val staged = stageBackup(ByteArrayInputStream(output.toByteArray()), staging, ::validateStagedImage, { false })
            val plan = planImport(current, staged, ImportMode.REPLACE_ALL, getImagesDir(context))
            commitImport(context, plan)

            assertTrue(loadPlacesChecked(context).value.isEmpty())
            val restored = loadEventsChecked(context).value.single()
            assertEquals(detached.copy(invitationPhoto = restored.invitationPhoto), restored)
            assertFalse(restored.invitationPhoto == originalPhoto.absolutePath)
            assertArrayEquals(originalBytes, File(restored.invitationPhoto).readBytes())
            val choice = invitationPhotoChoice(restored, null, { false }, { isPrivateImage(context, it) })
            assertEquals(restored.invitationPhoto, choice.selected)
            assertFalse(BackupFiles.journal(context).exists())
        } finally {
            BackupFiles.deleteStagingDir(context, staging)
        }
    }
}
