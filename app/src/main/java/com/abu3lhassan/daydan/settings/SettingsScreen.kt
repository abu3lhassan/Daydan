package com.abu3lhassan.daydan.settings

import androidx.compose.material3.Icon
import com.abu3lhassan.daydan.ui.IconLabel
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import kotlinx.coroutines.launch
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.abu3lhassan.daydan.calendar.MonthStart
import com.abu3lhassan.daydan.calendar.MonthStartStatus
import com.abu3lhassan.daydan.calendar.TableError
import com.abu3lhassan.daydan.formatDate
import com.abu3lhassan.daydan.getImagesDir
import com.abu3lhassan.daydan.reminders.DaydanRuntime
import com.abu3lhassan.daydan.shell.DateField
import com.abu3lhassan.daydan.gcal.GoogleCalendar
import com.abu3lhassan.daydan.gcal.GoogleCalendarSection
import com.abu3lhassan.daydan.shell.DaydanState
import com.abu3lhassan.daydan.ui.DaydanCard
import com.abu3lhassan.daydan.ui.DaydanText
import java.time.Instant
import java.time.LocalDate

/** What Settings needs from the main screen: the existing actions (backup, PIN, categories, lock, language, theme). */
class SettingsActions(
    val onExport: () -> Unit,
    val onRestore: () -> Unit,
    val onChangePin: () -> Unit,
    val onCategories: () -> Unit,
    val onLock: () -> Unit,
    val onToggleArabic: () -> Unit,
    val onToggleDark: () -> Unit,
    val onToggleRelock: () -> Unit,
    val onAbout: () -> Unit,
    val onMonthStarts: () -> Unit,
)

@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    DaydanCard {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
internal fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, note: String? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked, onChange)
    }
}

@Composable
internal fun ActionRow(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(text, Modifier.fillMaxWidth()) }
}

@Composable
internal fun Advanced(arabic: Boolean, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = !open }, Modifier.heightIn(min = 48.dp)) {
        Text(DaydanText.t(arabic, "خيارات متقدمة", "Advanced options") + if (open) " ▴" else " ▾")
    }
    if (open) Column(Modifier.padding(start = 8.dp), content = content)
}

private fun Context.has(permission: String) = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun folderSize(dir: java.io.File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

@Composable
fun SettingsScreen(
    arabic: Boolean,
    darkMode: Boolean,
    relockAfterBackground: Boolean,
    lastExportAt: Long,
    state: DaydanState,
    gcal: GoogleCalendar,
    backdrop: com.abu3lhassan.daydan.ui.BackdropPhoto,
    actions: SettingsActions,
) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var showCities by rememberSaveable { mutableStateOf(false) }

    val pickBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) { AutoBackup.setFile(context, uri); refresh++ }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Section(DaydanText.t(arabic, "التقويم", "Calendar")) {
                Text(DaydanText.t(arabic, "مدينتي: ", "My city: ") + (state.city?.name ?: DaydanText.t(arabic, "لم تُحدَّد", "Not set")))
                Text(DaydanText.t(arabic, "يبدأ اليوم الهجري من المغرب في مدينتك.", "The Hijri day starts at maghrib in your city."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ActionRow(DaydanText.t(arabic, "اختر المدينة", "Choose city")) { showCities = true }
                Advanced(arabic) {
                    ActionRow(DaydanText.t(arabic, "بدايات الشهور", "Month starts"), actions.onMonthStarts)
                    SwitchRow(DaydanText.t(arabic, "اسألني عن الهلال آخر الشهر", "Ask me about the crescent at month end"), state.askCrescent, state::updateAskCrescent)
                }
            }
        }
        item {
            Section(DaydanText.t(arabic, "التنبيهات", "Notifications")) {
                val exact = remember(refresh, state.now) { DaydanRuntime.canExact(context) }
                if (!exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Text(DaydanText.t(arabic, "قد تصل التذكيرات متأخرة بضع دقائق.", "Reminders may arrive a few minutes late."))
                    ActionRow(DaydanText.t(arabic, "اسمح بالتذكير في الوقت الدقيق", "Allow reminders at the exact time")) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))) }
                    }
                }
                if (Build.VERSION.SDK_INT >= 33 && !context.has(Manifest.permission.POST_NOTIFICATIONS)) {
                    Text(DaydanText.t(arabic, "التنبيهات متوقفة لدَيْدَن.", "Notifications are off for Daydan."))
                    ActionRow(DaydanText.t(arabic, "افتح إعدادات التنبيهات", "Open notification settings")) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                    }
                }
                Advanced(arabic) {
                    SwitchRow(DaydanText.t(arabic, "إخفاء التفاصيل والتطبيق مقفل", "Hide details while locked"), state.hideDetailsLocked, state::updateHideDetails,
                        DaydanText.t(arabic, "يظهر «لديك تذكير» بدل العنوان في التنبيه والأداة.", "Shows \"You have a reminder\" instead of the title in notifications and the widget."))
                }
            }
        }
        item {
            Section(DaydanText.t(arabic, "النسخ الاحتياطي", "Backup")) {
                val uri = remember(refresh, state.now) { AutoBackup.uri(context) }
                val (at, error) = remember(refresh, state.now) { AutoBackup.lastResult(context) }
                val size = remember(refresh, state.now) { AutoBackup.lastSize(context) }
                Text(DaydanText.t(arabic, "ملف النسخ التلقائي", "Automatic backup file"), fontWeight = FontWeight.SemiBold)
                when {
                    uri == null -> Text(DaydanText.t(arabic, "اختر ملفًا مرة واحدة (مثلًا في قوقل درايف) ويحفظ دَيْدَن نسخة فيه تلقائيًّا.",
                        "Pick a file once (for example on Google Drive) and Daydan keeps a backup in it automatically."), style = MaterialTheme.typography.bodySmall)
                    error == "lost" -> Text(DaydanText.t(arabic, "لم يعد دَيْدَن يصل إلى ملف النسخ (ربما حُذف أو نُقل). اختر الملف من جديد.",
                        "Daydan can no longer reach the backup file (it may have been deleted or moved). Pick the file again."), color = MaterialTheme.colorScheme.error)
                    error != null -> Text(DaydanText.t(arabic, "تعذّر حفظ آخر نسخة. سيحاول دَيْدَن مرة أخرى لاحقًا.", "The last backup could not be saved. Daydan will try again later."),
                        color = MaterialTheme.colorScheme.error)
                    at > 0 -> Text(DaydanText.t(arabic, "آخر نسخة تلقائية: ", "Last automatic backup: ") + formatDate(at, arabic) + " · " + "%.1f MB".format(size / 1_048_576.0))
                }
                ActionRow(if (uri == null) DaydanText.t(arabic, "اختر ملف النسخ التلقائي", "Choose the automatic backup file")
                    else DaydanText.t(arabic, "اختر ملفًا آخر", "Choose another file")) { pickBackupFile.launch("daydan-backup.daydan") }
                if (uri != null) {
                    ActionRow(DaydanText.t(arabic, "انسخ الآن", "Back up now")) { Thread { AutoBackup.writeNow(context.applicationContext); refresh++ }.start() }
                    ActionRow(DaydanText.t(arabic, "أوقف النسخ التلقائي", "Stop automatic backup")) { AutoBackup.clear(context); refresh++ }
                }
                ActionRow(DaydanText.t(arabic, "استعادة من ملف", "Restore from file"), actions.onRestore)
                ActionRow(DaydanText.t(arabic, "تصدير نسخة الآن", "Export a copy now"), actions.onExport)
                if (lastExportAt > 0) Text(DaydanText.t(arabic, "آخر تصدير: ", "Last export: ") + formatDate(lastExportAt, arabic), style = MaterialTheme.typography.bodySmall)
                Text(DaydanText.t(arabic, "ينسخ أندرويد دَيْدَن أيضًا إلى حساب قوقل تلقائيًّا إذا كان النسخ الاحتياطي مفعّلًا في إعدادات الجوال.",
                    "Android also backs up Daydan to your Google account automatically when backup is on in the phone's settings."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val imagesBytes = remember { folderSize(getImagesDir(context)) }
                if (imagesBytes > 20L * 1_048_576) Text(DaydanText.t(arabic, "صورك كبيرة الحجم، وقد لا تتسع لها نسخة أندرويد. ملف النسخ التلقائي يحفظها كاملة.",
                    "Your photos are large and may not fit in Android's backup. The automatic backup file keeps them all."), style = MaterialTheme.typography.bodySmall)
                Advanced(arabic) {
                    SwitchRow(DaydanText.t(arabic, "ضمّ الصور إلى النسخة", "Include photos in the backup"), state.includeImages, state::updateIncludeImages)
                }
            }
        }
        item { BackdropSection(arabic, backdrop) }
        item { GoogleCalendarSection(arabic, gcal) }
        item {
            Section(DaydanText.t(arabic, "القفل", "Lock")) {
                ActionRow(DaydanText.t(arabic, "رمز الدخول", "PIN"), actions.onChangePin)
                SwitchRow(DaydanText.t(arabic, "أعد القفل بعد دقيقتين في الخلفية", "Relock after two minutes in the background"), relockAfterBackground, { actions.onToggleRelock() })
                ActionRow(DaydanText.t(arabic, "اقفل التطبيق الآن", "Lock the app now"), actions.onLock)
            }
        }
        item {
            Section(DaydanText.t(arabic, "اللغة والمظهر", "Language and theme")) {
                ActionRow(if (arabic) "English" else "العربية", actions.onToggleArabic)
                SwitchRow(DaydanText.t(arabic, "الوضع الداكن", "Dark theme"), darkMode, { actions.onToggleDark() })
                ActionRow(DaydanText.t(arabic, "تصنيفات الأماكن", "Place categories"), actions.onCategories)
            }
        }
        item { Section(DaydanText.t(arabic, "عن دَيْدَن", "About Daydan")) { ActionRow(DaydanText.t(arabic, "عن التطبيق والتراخيص", "About and licences"), actions.onAbout) } }
        item {
            Text(DaydanText.t(arabic, AboutText.CREDIT_AR, AboutText.CREDIT_EN), Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = com.abu3lhassan.daydan.ui.goldInk(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }

    if (showCities) CityPickerDialog(arabic, state) { showCities = false }
}

/** Month starts the user set by the announcement they follow (advanced). */
@Composable
fun MonthStartsScreen(arabic: Boolean, state: DaydanState) {
    val engine = state.engine
    val current = engine.resolve(state.effective)
    var year by rememberSaveable { mutableIntStateOf(current.year) }
    var month by rememberSaveable { mutableIntStateOf(current.month) }
    var date by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            DaydanCard {
                Text(DaydanText.t(arabic, "ضبط بداية شهر", "Set a month start"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { if (month == 1) { month = 12; year-- } else month-- }, Modifier.heightIn(min = 48.dp)) { Text("−") }
                    Text("${DaydanText.hijriMonth(month, arabic)} $year", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { if (month == 12) { month = 1; year++ } else month++ }, Modifier.heightIn(min = 48.dp)) { Text("+") }
                }
                val suggested = engine.startOf(year, month)
                DateField(arabic, DaydanText.t(arabic, "أول الشهر يوم…", "The 1st is on…"), date?.let(LocalDate::parse) ?: suggested, { date = it?.toString() }, allowClear = false)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                FilledTonalButton(onClick = {
                    val start = date?.let(LocalDate::parse) ?: suggested
                    val err = state.saveMonthStart(MonthStart(year, month, start, MonthStartStatus.CONFIRMED, Instant.now()))
                    error = when (err) {
                        null -> null
                        TableError.GAP -> DaydanText.t(arabic, "هذا التاريخ يجعل الشهر أقصر من 29 أو أطول من 30 يومًا.", "That date makes a month shorter than 29 or longer than 30 days.")
                        else -> DaydanText.t(arabic, "هذا التاريخ لا يتّسق مع الشهور المجاورة.", "That date does not fit the neighbouring months.")
                    }
                    if (err == null) date = null
                }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "احفظ بداية الشهر", "Save month start")) }
            }
        }
        item {
            var syncing by remember { mutableStateOf(false) }
            var syncNote by remember { mutableStateOf<String?>(null) }
            DaydanCard {
                Text(DaydanText.t(arabic, "تقويم جمعية الفلك بالقطيف", "Qatif Astronomy Society calendar"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(DaydanText.t(arabic,
                    "بدايات الشهور المتوقعة تُحدَّث تلقائيًا من تقويم الجمعية مرة في الأسبوع. ليلة التاسع والعشرين يسألك التطبيق عن الهلال ليجعل البداية مؤكدة، وما تضبطه أنت لا يُستبدل.",
                    "Expected month starts update from the society's calendar once a week. On the evening of the 29th the app asks about the crescent to confirm the start, and what you set yourself is never replaced."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val last = state.qasSyncedAt.takeIf { it > 0 }?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
                Text(last?.let { DaydanText.t(arabic, "آخر تحديث: ", "Last updated: ") + DaydanText.gregorian(it, arabic) }
                    ?: DaydanText.t(arabic, "لم يُحدَّث بعد.", "Not updated yet."), style = MaterialTheme.typography.bodySmall)
                syncNote?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                FilledTonalButton(enabled = !syncing, onClick = {
                    syncing = true; syncNote = null
                    state.syncQas { n ->
                        syncing = false
                        syncNote = when {
                            n == null -> DaydanText.t(arabic, "تعذّر الوصول لتقويم الجمعية. تأكد من الإنترنت وحاول لاحقًا.", "Couldn't reach the society's calendar. Check the connection and try later.")
                            n.skipped > 0 -> (if (n.changed > 0) DaydanText.t(arabic, "حُدِّثت بدايات ${n.changed} من الشهور. ", "${n.changed} month(s) updated. ") else "") +
                                DaydanText.t(arabic, "لم تُضَف بدايات ${n.skipped} من شهور الجمعية لأنها لا تتّسق مع الشهور التي أكّدتها.", "${n.skipped} month(s) from the society's calendar don't fit the months you confirmed, so they were not added.")
                            n.changed == 0 -> DaydanText.t(arabic, "بدايات الشهور محدّثة.", "Month starts are up to date.")
                            else -> DaydanText.t(arabic, "حُدِّثت بدايات ${n.changed} من الشهور.", "${n.changed} month(s) updated.")
                        }
                    }
                }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (syncing) DaydanText.t(arabic, "جارٍ التحديث…", "Updating…") else DaydanText.t(arabic, "حدّث الآن", "Update now"))
                }
            }
        }
        val rows = state.data.monthStarts.sortedWith(compareByDescending<MonthStart> { it.hijriYear }.thenByDescending { it.hijriMonth })
        if (rows.isEmpty()) item {
            Text(DaydanText.t(arabic, "لم تضبط أي بداية شهر بعد. التواريخ الآن تقديرية حسب أم القرى.", "No month start set yet. Dates are estimated from Umm al-Qura."),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(rows, key = { "${it.hijriYear}-${it.hijriMonth}" }) { r ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${DaydanText.hijriMonth(r.hijriMonth, arabic)} ${r.hijriYear}", fontWeight = FontWeight.SemiBold)
                    Text(DaydanText.gregorian(r.startDate, arabic) + " · " + if (r.status == MonthStartStatus.CONFIRMED)
                        DaydanText.t(arabic, "بداية الشهر مؤكدة", "Month start confirmed") else DaydanText.t(arabic, "متوقعة", "Expected"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { state.removeMonthStart(r.hijriYear, r.hijriMonth) }, Modifier.heightIn(min = 48.dp)) {
                    Text(DaydanText.t(arabic, "إزالة", "Remove"), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** City for the maghrib time: the bundled list, or one approximate fix (permission asked only on tap). */
@Composable
fun CityPickerDialog(arabic: Boolean, state: DaydanState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var cityNote by remember { mutableStateOf<String?>(null) }
    var locating by remember { mutableStateOf(false) }
    var locationOff by remember { mutableStateOf(false) }
    fun locate() {
        locating = true; cityNote = null; locationOff = false
        LocationFix.request(context) { r ->
            locating = false
            when (r) {
                is FixResult.Found -> { state.updateCity(Places.fromFix(r.location.latitude, r.location.longitude, arabic)); onDismiss() }
                FixResult.Off -> { locationOff = true; cityNote = DaydanText.t(arabic, "خدمة الموقع مقفلة في جوالك. شغّلها ثم حاول مرة ثانية.", "Location is off on your phone. Turn it on and try again.") }
                FixResult.TimedOut -> cityNote = DaydanText.t(arabic, "ما وصلنا إشارة الموقع. اقترب من نافذة أو اطلع للخارج وحاول مرة ثانية، أو اختر مدينتك من القائمة.",
                    "No location signal yet. Move near a window or outside and try again, or pick your city from the list.")
            }
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) locate()
        else cityNote = DaydanText.t(arabic, "لم يُسمح بالموقع. اختر مدينتك من القائمة.", "Location was not allowed. Pick your city from the list.")
    }

    var query by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { onDismiss() },
            title = { Text(DaydanText.t(arabic, "اختر مدينتك", "Choose your city")) },
            text = {
                Column {
                    val current = state.city
                    Text(
                        if (current == null) DaydanText.t(arabic, "لم تُحدَّد مدينة بعد.", "No city set yet.")
                        else DaydanText.t(arabic, "مدينتك الآن: ", "Your city now: ") + current.name,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = com.abu3lhassan.daydan.ui.goldInk(),
                    )
                    // \u2066…\u2069 keeps the numbers left to right inside Arabic text
                    if (current != null) Text("\u2066${"%.4f".format(java.util.Locale.ROOT, current.lat)}, ${"%.4f".format(java.util.Locale.ROOT, current.lon)}\u2069",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.Button(onClick = {
                        if (context.has(Manifest.permission.ACCESS_FINE_LOCATION) || context.has(Manifest.permission.ACCESS_COARSE_LOCATION)) locate()
                        else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !locating) {
                        if (locating) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(if (locating) DaydanText.t(arabic, "  جارٍ تحديد موقعك…", "  Finding your location…")
                            else DaydanText.t(arabic, "حدّد موقعي (GPS)", "Use my location (GPS)"))
                    }
                    Text(DaydanText.t(arabic, "يُستخدم موقعك لحساب المواقيت والقبلة بدقة، ويبقى في جوالك.", "Your location is used for exact prayer times and the qibla, and stays on your phone."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    cityNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp)) }
                    if (locationOff) TextButton(onClick = {
                        runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "افتح إعدادات الموقع", "Open location settings")) }
                    Spacer(Modifier.height(10.dp))
                    var mapText by rememberSaveable { mutableStateOf("") }
                    var opened by remember { mutableStateOf<Pair<String, Pair<Double, Double>?>?>(null) }
                    var opening by remember { mutableStateOf(false) }
                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                    val link = MapsLink.linkIn(mapText)?.takeIf { runCatching { MapsLink.isGoogleMaps(java.net.URL(it)) }.getOrDefault(false) }
                    val point = Places.coordinatesIn(mapText) ?: opened?.takeIf { it.first == mapText }?.second
                    OutlinedTextField(mapText, { mapText = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(DaydanText.t(arabic, "من قوقل ماب: الصق الإحداثيات أو الرابط", "From Google Maps: paste coordinates or link")) },
                        supportingText = {
                            Text(when {
                                mapText.isBlank() -> DaydanText.t(arabic, "في قوقل ماب اضغط مطوّلًا على المكان، وانسخ الأرقام اللي تطلع فوق (مثل 26.5711, 50.0123).",
                                    "In Google Maps, long-press the place and copy the numbers shown at the top (like 26.5711, 50.0123).")
                                point != null -> Places.fromFix(point.first, point.second, arabic, DaydanText.t(arabic, "من الخريطة", "From the map")).name
                                opening -> DaydanText.t(arabic, "جارٍ فتح الرابط…", "Opening the link…")
                                opened?.first == mapText -> DaydanText.t(arabic, "ما قدرنا نطلع النقطة من هذا الرابط (أو ما فيه اتصال). في قوقل ماب اضغط مطوّلًا على المكان لتثبيت دبوس، ثم شارك الرابط أو انسخ الأرقام.",
                                    "Could not get the point from this link (or no connection). In Google Maps, long-press to drop a pin, then share the link or copy the numbers.")
                                link != null -> DaydanText.t(arabic, "رابط قوقل ماب: اضغط «افتح الرابط» لمعرفة النقطة.", "Google Maps link: tap \"Open link\" to find the point.")
                                else -> DaydanText.t(arabic, "ما لقيت إحداثيات أو رابط قوقل ماب في هذا النص.", "No coordinates or Google Maps link found in this text.")
                            })
                        })
                    Row {
                        TextButton(onClick = {
                            val c = current ?: CITIES.first().saved(arabic)
                            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("geo:${c.lat},${c.lon}?z=12"))) }
                        }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "افتح الخرائط", "Open Maps")) }
                        if (point == null && link != null) TextButton(onClick = {
                            val text = mapText
                            opening = true
                            scope.launch {
                                val p = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { MapsLink.resolve(link) }
                                opened = text to p; opening = false
                            }
                        }, Modifier.heightIn(min = 48.dp), enabled = !opening) { Text(DaydanText.t(arabic, "افتح الرابط", "Open link"), fontWeight = FontWeight.SemiBold) }
                        if (point != null) TextButton(onClick = {
                            state.updateCity(Places.fromFix(point.first, point.second, arabic, DaydanText.t(arabic, "من الخريطة", "From the map"))); onDismiss()
                        }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "اعتمد هذه النقطة", "Use this point"), fontWeight = FontWeight.SemiBold) }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(DaydanText.t(arabic, "ابحث في المدن", "Search cities")) })
                    val list = CITIES.filter { query.isBlank() || it.ar.contains(query.trim()) || it.en.contains(query.trim(), ignoreCase = true) }
                    LazyColumn(Modifier.heightIn(max = 220.dp)) {
                        items(list, key = { it.en }) { c ->
                            val chosen = current != null && current.lat == c.lat && current.lon == c.lon
                            val rowMod = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { state.updateCity(c.saved(arabic)); onDismiss() }.padding(vertical = 12.dp)
                            if (chosen) IconLabel(DaydanIcons.Check, c.name(arabic), rowMod, color = goldInk(), fontWeight = FontWeight.SemiBold, iconSize = 18.dp)
                            else Text(c.name(arabic), rowMod, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                Row {
                    if (state.city != null) TextButton(onClick = { state.updateCity(null); onDismiss() }) { Text(DaydanText.t(arabic, "إزالة المدينة", "Remove city")) }
                    TextButton(onClick = { onDismiss() }) { Text(DaydanText.t(arabic, "إغلاق", "Close")) }
                }
            }
        )
}

/** Background: Daydan's own moon arc, or a photo from the phone. */
@Composable
private fun BackdropSection(arabic: Boolean, backdrop: com.abu3lhassan.daydan.ui.BackdropPhoto) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { failed = !backdrop.set(uri) }
    }
    Section(DaydanText.t(arabic, "الخلفية", "Background")) {
        Text(
            if (backdrop.image == null) DaydanText.t(arabic, "هلال الشهر: يمرّ على أيام الشهر الهجري ويضيء على يومك.", "The month's arc: it marks the days of the Hijri month and lights today.")
            else DaydanText.t(arabic, "صورة من جوالك. تبقى في جوالك ولا تدخل في النسخة الاحتياطية.", "A photo from your phone. It stays on this phone and is not in the backup."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ActionRow(DaydanText.t(arabic, if (backdrop.image == null) "اختر صورة من جوالك" else "غيّر الصورة",
            if (backdrop.image == null) "Choose a photo from your phone" else "Change the photo")) {
            pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        if (backdrop.image != null) ActionRow(DaydanText.t(arabic, "ارجع لهلال الشهر", "Back to the month's arc")) { scope.launch { backdrop.clear() } }
        if (failed) Text(DaydanText.t(arabic, "ما قدرنا نفتح هذه الصورة. جرّب صورة غيرها.", "That photo could not be opened. Try another one."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}
