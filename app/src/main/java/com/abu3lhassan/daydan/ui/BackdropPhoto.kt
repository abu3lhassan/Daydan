package com.abu3lhassan.daydan.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * The user's own picture behind every tab. The chosen photo is copied, scaled down, into this phone's
 * no-backup folder: Daydan keeps no link to the gallery, and the picture never leaves the phone
 * (not in Daydan backups either).
 */
class BackdropPhoto(context: Context) {
    private val file = File(context.applicationContext.noBackupFilesDir, "backdrop.jpg")
    private val resolver = context.applicationContext.contentResolver

    var image by mutableStateOf<ImageBitmap?>(null)
        private set

    suspend fun load() {
        image = withContext(Dispatchers.IO) { if (file.exists()) BitmapFactory.decodeFile(file.path)?.asImageBitmap() else null }
    }

    /** Copies the picked picture in. False when it could not be read. */
    suspend fun set(uri: Uri): Boolean {
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val b = decode(uri) ?: return@runCatching null
                val tmp = File(file.parentFile, "backdrop.tmp")
                tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
                b
            }.getOrNull()
        } ?: return false
        image = bmp.asImageBitmap()
        return true
    }

    suspend fun clear() {
        withContext(Dispatchers.IO) { file.delete() }
        image = null
    }

    private fun decode(uri: Uri): Bitmap? = if (Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder applies the photo's rotation itself
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { d, info, _ ->
            val s = sampleFor(info.size.width, info.size.height)
            d.setTargetSize(info.size.width / s, info.size.height / s)
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        // shortcut: Android 8 ignores EXIF rotation, so a sideways phone photo stays sideways; add exifinterface if that matters
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight) }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    /** Power-of-two step that brings the long side to at most 1600 px: enough for a phone screen, small on disk. */
    private fun sampleFor(w: Int, h: Int): Int {
        var s = 1
        while (max(w, h) / s > 1600) s *= 2
        return s
    }
}
