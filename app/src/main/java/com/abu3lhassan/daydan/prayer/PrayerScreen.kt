package com.abu3lhassan.daydan.prayer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.abu3lhassan.daydan.astro.MoonPhase
import com.abu3lhassan.daydan.astro.Prayer
import com.abu3lhassan.daydan.astro.PrayerTimes
import com.abu3lhassan.daydan.astro.Qibla
import com.abu3lhassan.daydan.reminders.PrayerAlarm
import com.abu3lhassan.daydan.settings.CityPickerDialog
import com.abu3lhassan.daydan.settings.DaydanPrefs
import com.abu3lhassan.daydan.shell.DaydanState
import com.abu3lhassan.daydan.ui.DaydanCard
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.SectionTitle
import com.abu3lhassan.daydan.ui.goldInk
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** "2 h 05 min" / "٢ س ٥ د" style: hours and minutes left. */
fun leftText(d: Duration, arabic: Boolean): String {
    val m = d.toMinutes().coerceAtLeast(0)
    val h = m / 60; val r = m % 60
    return when {
        h == 0L -> DaydanText.t(arabic, "$r د", "$r min")
        else -> DaydanText.t(arabic, "$h س $r د", "$h h $r min")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerScreen(arabic: Boolean, state: DaydanState, listState: LazyListState) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = ZonedDateTime.now(zone) } }
    var pickCity by remember { mutableStateOf(false) }
    val city = state.city
    val gold = goldInk()

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (city == null) {
            item {
                DaydanCard(onClick = { pickCity = true }) {
                    Text(DaydanText.t(arabic, "اختر مدينتك لتظهر مواقيت الصلاة واتجاه القبلة.", "Choose your city to see prayer times and the qibla."),
                        style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { pickCity = true }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "اختر المدينة", "Choose city"), color = gold) }
                }
            }
        } else {
            val (nextP, nextAt) = PrayerTimes.next(now, city.lat, city.lon, PrayerTimes.ADHAN.toSet())
            // once every time of today has passed, show tomorrow's
            val todayTimes = PrayerTimes.forDay(now.toLocalDate(), city.lat, city.lon, zone)
            val tomorrow = todayTimes.values.all { it.isBefore(now) }
            val times = if (tomorrow) PrayerTimes.forDay(now.toLocalDate().plusDays(1), city.lat, city.lon, zone) else todayTimes
            item {
                DaydanCard(hairline = true) {
                    Text(DaydanText.t(arabic, "الصلاة القادمة", "Next prayer"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(PrayerAlarm.label(nextP, arabic), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = gold,
                            modifier = Modifier.weight(1f))
                        Text(DaydanText.t(arabic, "بعد ", "in ") + leftText(Duration.between(now, nextAt), arabic),
                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    Text(DaydanText.time(nextAt.toLocalTime(), arabic), style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                DaydanCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (tomorrow) DaydanText.t(arabic, "مواقيت الغد", "Tomorrow's times") else DaydanText.t(arabic, "مواقيت اليوم", "Today's times"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pickCity = true }, Modifier.heightIn(min = 48.dp)) { Text(city.name, color = gold) }
                    }
                    val adhan = remember { mutableStateOf(DaydanPrefs(context).adhan) }
                    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                    times.forEach { (p, at) ->
                        val passed = at.isBefore(now)
                        val isNext = at.toEpochSecond() == nextAt.toEpochSecond()
                        val canAlert = p in PrayerTimes.ADHAN
                        val on = p.name in adhan.value
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .then(if (canAlert) Modifier.toggleable(on, role = Role.Switch) { v ->
                                    val set = if (v) adhan.value + p.name else adhan.value - p.name
                                    DaydanPrefs(context).adhan = set; adhan.value = set
                                    if (v && Build.VERSION.SDK_INT >= 33 &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    PrayerAlarm.arm(context.applicationContext)
                                } else Modifier),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(PrayerAlarm.label(p, arabic), Modifier.weight(1f), fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                                color = if (passed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            Text(DaydanText.time(at.toLocalTime(), arabic), fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                                color = if (isNext) gold else if (passed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            if (canAlert) Switch(on, null, Modifier.padding(start = 12.dp).semantics {
                                contentDescription = DaydanText.t(arabic, "تنبيه الأذان", "Adhan alert")
                            })
                        }
                    }
                    // the adhan needs "Alarms & reminders" to ring on the minute; without it Android may delay it.
                    // Re-checked on resume (state.now is reset then), so the note goes once the person grants it.
                    val exact = remember(state.now) { com.abu3lhassan.daydan.reminders.DaydanRuntime.canExact(context) }
                    if (adhan.value.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exact) {
                        Text(DaydanText.t(arabic, "ليرنّ الأذان في دقيقته بالضبط، اسمح لدَيْدَن بالمنبّهات والتذكيرات.",
                            "For the adhan to ring on its minute, allow Daydan alarms and reminders."),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = {
                            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                android.net.Uri.parse("package:" + context.packageName))) }
                        }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "اسمح بالمنبّهات", "Allow alarms"), color = gold) }
                    }
                    Text(DaydanText.t(arabic, "على الطريقة الجعفرية، محسوبة كتقويم جمعية الفلك بالقطيف: الفجر عند ١٥٫٥ درجة، والفجر الفلكي عند ١٨ درجة، والعصر كما في التقويم (مثل ظل الشيء بعد ظل الزوال)، والمغرب بعد زوال الحمرة (٤ درجات)، ومنتصف الليل بين الغروب والفجر. في القطيف تطابق الدقيقة المطبوعة في أغلب الأيام، وقد تختلف بدقيقة. يرنّ التنبيه بصوت إشعارات الجوال.",
                        "Ja'fari method, computed like the Qatif Astronomy Society calendar: fajr at 15.5°, astronomical dawn at 18°, asr as in the calendar (a shadow equal to its object after the noon shadow), maghrib when the redness passes (4°), midnight halfway from sunset to fajr. In Qatif it matches the printed minute on most days and may differ by one. The alert uses the phone's notification sound."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { QiblaCard(arabic, city.lat, city.lon) }
        }
        item { MoonCard(arabic, now.toInstant(), zone) }
        item { TasbihCard(arabic) }
    }
    if (pickCity) CityPickerDialog(arabic, state) { pickCity = false }
}

// ------------------------------------------------------------------ moon

@Composable
private fun MoonCard(arabic: Boolean, now: Instant, zone: ZoneId) {
    val moon = MoonPhase.at(now)
    val lit = Color(0xFFF2E6C4); val dark = if (com.abu3lhassan.daydan.ui.isNight()) Color(0xFF2A2D52) else Color(0xFFDCD5C4)
    val name = when {
        moon.ageDays < 1.5 || moon.ageDays > 28.0 -> DaydanText.t(arabic, "محاق", "New moon")
        moon.ageDays < 6.4 -> DaydanText.t(arabic, "هلال متزايد", "Waxing crescent")
        moon.ageDays < 8.4 -> DaydanText.t(arabic, "التربيع الأول", "First quarter")
        moon.ageDays < 13.8 -> DaydanText.t(arabic, "أحدب متزايد", "Waxing gibbous")
        moon.ageDays < 15.8 -> DaydanText.t(arabic, "بدر", "Full moon")
        moon.ageDays < 21.1 -> DaydanText.t(arabic, "أحدب متناقص", "Waning gibbous")
        moon.ageDays < 23.1 -> DaydanText.t(arabic, "التربيع الأخير", "Last quarter")
        else -> DaydanText.t(arabic, "هلال متناقص", "Waning crescent")
    }
    DaydanCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(72.dp).semantics { contentDescription = name }) {
                val r = size.minDimension / 2; val c = center
                drawCircle(dark, r, c)
                // lit part: half disc plus an ellipse whose width follows the phase (lit on the right while waxing)
                val k = (1 - 2 * moon.illumination).toFloat()   // 1 = new, -1 = full
                val right = moon.waxing
                val half = Path().apply {
                    addArc(androidx.compose.ui.geometry.Rect(c, r), if (right) -90f else 90f, 180f)
                }
                drawPath(half, lit)
                val w = kotlin.math.abs(k) * r
                val oval = androidx.compose.ui.geometry.Rect(c.x - w, c.y - r, c.x + w, c.y + r)
                if (k > 0) drawOval(dark, oval.topLeft, oval.size)
                else drawOval(lit, oval.topLeft, oval.size)
            }
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(DaydanText.t(arabic, "القمر الليلة", "The moon tonight"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(DaydanText.t(arabic, "مضاء ${(moon.illumination * 100).roundToInt()}٪", "${(moon.illumination * 100).roundToInt()}% lit"), style = MaterialTheme.typography.bodySmall)
                val full = MoonPhase.nextFull(now).atZone(zone).toLocalDate()
                val new = MoonPhase.nextNew(now).atZone(zone).toLocalDate()
                Text(DaydanText.t(arabic, "البدر القادم ", "Next full moon ") + DaydanText.gregorian(full, arabic), style = MaterialTheme.typography.bodySmall)
                Text(DaydanText.t(arabic, "المحاق القادم ", "Next new moon ") + DaydanText.gregorian(new, arabic), style = MaterialTheme.typography.bodySmall)
            }
        }
        Text(DaydanText.t(arabic, "تقريبي حسابيًا. بداية الشهر تبقى على ما يعلنه مرجعك.", "An approximate calculation. Month starts still follow your marja's announcement."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
