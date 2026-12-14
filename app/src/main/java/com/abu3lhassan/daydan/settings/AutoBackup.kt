package com.abu3lhassan.daydan.settings

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.abu3lhassan.daydan.appVersionCode
import com.abu3lhassan.daydan.appVersionName
import com.abu3lhassan.daydan.backup.BackupSettings
import com.abu3lhassan.daydan.backup.BackupSnapshot
import com.abu3lhassan.daydan.backup.writeBackupV2
import com.abu3lhassan.daydan.data.DaydanStore
import com.abu3lhassan.daydan.events.loadEventsChecked
import com.abu3lhassan.daydan.events.loadTemplatesChecked
import com.abu3lhassan.daydan.loadBoolean
import com.abu3lhassan.daydan.loadCategoriesChecked
import com.abu3lhassan.daydan.loadPlacesChecked
import com.abu3lhassan.daydan.openImageInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Writes the whole backup to a temporary file first and copies it to [sink] only when it is complete,
 * so a failed backup never leaves a half-written file behind. Returns the size written.
 */
fun atomicBackupWrite(temp: File, produce: (OutputStream) -> Unit, sink: () -> OutputStream?): Long {
    try {
        temp.outputStream().buffered().use(produce)
        val out = sink() ?: throw java.io.IOException("cannot open the backup file")
        out.use { o -> temp.inputStream().use { it.copyTo(o) } }
        return temp.length()
    } finally {
        temp.delete()
    }
}

/** Runs [action] once, [delayMs] after the last of many quick [poke] calls. */
class Debouncer(private val delayMs: Long, private val post: (Long, Runnable) -> Unit, private val cancel: (Runnable) -> Unit, private val action: () -> Unit) {
    private val run = Runnable { action() }
    fun poke() { cancel(run); post(delayMs, run) }
}

/** The automatic backup file the user picked once (usually on Google Drive). */
object AutoBackup {
    private const val JOB_ID = 4401
    private const val DEBOUNCE_MS = 30_000L

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var appContext: Context? = null
    private val debouncer by lazy {
        Debouncer(DEBOUNCE_MS, { d, r -> handler.postDelayed(r, d) }, { handler.removeCallbacks(it) }) {
            appContext?.let { ctx -> Thread { writeNow(ctx) }.start() }
        }
    }

    fun uri(context: Context): Uri? = DaydanPrefs(context).device.getString("autoBackupUri", null)?.let(Uri::parse)

    fun lastResult(context: Context): Pair<Long, String?> {
        val d = DaydanPrefs(context).device
        return d.getLong("autoBackupAt", 0L) to d.getString("autoBackupError", null)
    }

    fun lastSize(context: Context): Long = DaydanPrefs(context).device.getLong("autoBackupSize", 0L)

    /** Keeps the picked document; [Intent.FLAG_GRANT_WRITE_URI_PERMISSION] is persisted so it survives restarts. */
    fun setFile(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        DaydanPrefs(context).device.edit().putString("autoBackupUri", uri.toString()).remove("autoBackupError").apply()
        schedule(context)
        Thread { writeNow(context.applicationContext) }.start()
    }

    fun clear(context: Context) {
        uri(context)?.let { u -> runCatching { context.contentResolver.releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
        DaydanPrefs(context).device.edit().remove("autoBackupUri").remove("autoBackupError").apply()
        context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
    }

    /** Called after data changes while the app runs: one write 30 s after the last change. */
    fun onChanged(context: Context) {
        if (uri(context) == null) return
        appContext = context.applicationContext
        handler.post { debouncer.poke() }
    }

    fun schedule(context: Context) {
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, AutoBackupJob::class.java))
            .setPeriodic(24 * 60 * 60_000L)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build()
        context.getSystemService(JobScheduler::class.java).schedule(job)
    }

    /** Writes a full backup to the picked file. Errors are stored as a plain-words state, never retried in a loop. */
    @Synchronized
    fun writeNow(context: Context): Boolean {
        val uri = uri(context) ?: return false
        val device = DaydanPrefs(context).device
        return try {
            val places = loadPlacesChecked(context)
            val categories = loadCategoriesChecked(context)
            val events = loadEventsChecked(context)
            val templates = loadTemplatesChecked(context)
            // never back up over a good file from storage that could not be read
            if (!places.ok || !categories.ok || !events.ok || !templates.ok || !DaydanStore.readable(context)) error("storage unreadable")
            val includeImages = DaydanPrefs(context).backupIncludeImages
            val snapshot = BackupSnapshot(
                places.value, categories.value,
                BackupSettings(loadBoolean(context, "arabic", true), loadBoolean(context, "darkMode", true)),
                events.value, templates.value, System.currentTimeMillis(), appVersionName(context), appVersionCode(context),
                DaydanStore.load(context)
            )
            val open: (String) -> InputStream? = if (includeImages) { ref -> openImageInputStream(context, ref) } else { _ -> null }
            val size = atomicBackupWrite(
                File.createTempFile("daydan-auto", ".tmp", context.cacheDir),
                { out -> writeBackupV2(out, snapshot, open) },
                { context.contentResolver.openOutputStream(uri, "wt") }
            )
            device.edit().putLong("autoBackupAt", System.currentTimeMillis()).putLong("autoBackupSize", size).remove("autoBackupError").apply()
            true
        } catch (e: SecurityException) {
            device.edit().putString("autoBackupError", "lost").apply(); false
        } catch (e: java.io.FileNotFoundException) {
            device.edit().putString("autoBackupError", "lost").apply(); false
        } catch (e: Exception) {
            device.edit().putString("autoBackupError", "failed").apply(); false
        }
    }
}

/** Daily automatic backup (platform JobScheduler; no extra library). */
class AutoBackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            AutoBackup.writeNow(applicationContext)
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = false
}
