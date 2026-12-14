package com.abu3lhassan.daydan.gcal

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.settings.ActionRow
import com.abu3lhassan.daydan.settings.Advanced
import com.abu3lhassan.daydan.settings.Section
import com.abu3lhassan.daydan.settings.SwitchRow
import com.abu3lhassan.daydan.ui.DaydanText

private enum class Pending { None, Read, Write }

/** Settings → Google Calendar (spec 12.9): two switches up front, the rest under advanced options. */
@Composable
fun GoogleCalendarSection(arabic: Boolean, gcal: GoogleCalendar) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showTarget by rememberSaveable { mutableStateOf(false) }
    var askRemove by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf(Pending.None) }

    fun proceed(p: Pending) {
        note = null
        when (p) {
            Pending.Read -> { gcal.setRead(true); showPicker = true }
            Pending.Write -> showTarget = true
            Pending.None -> Unit
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) proceed(pending)
        else note = DaydanText.t(arabic, "لم يُسمح بالوصول إلى التقويم، فبقي الخيار مطفأً.", "Calendar access was not allowed, so this stays off.")
        pending = Pending.None
    }

    fun turnOn(p: Pending) {
        if (gcal.hasPermission()) proceed(p)
        else { pending = p; permission.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) }
    }

    Section(DaydanText.t(arabic, "تقويم قوقل", "Google Calendar")) {
        SwitchRow(DaydanText.t(arabic, "اعرض تقويمات قوقل في ديدن", "Show Google calendars in Daydan"), gcal.readOn, { on ->
            if (on) turnOn(Pending.Read) else gcal.setRead(false)
        })
        if (gcal.readOn) {
            val names = remember(gcal.shown) { gcal.calendars().filter { it.id in gcal.shown }.joinToString("، ") { it.name } }
            Hint(if (names.isBlank()) DaydanText.t(arabic, "لم تختر تقويمًا بعد.", "No calendar chosen yet.") else names)
            ActionRow(DaydanText.t(arabic, "اختر التقويمات", "Choose calendars")) { showPicker = true }
        }

        SwitchRow(DaydanText.t(arabic, "أضف مواعيد ديدن إلى قوقل", "Add Daydan items to Google"), gcal.writeOn, { on ->
            if (on) turnOn(Pending.Write) else askRemove = true
        })
        if (gcal.writeOn) {
            val name = remember(gcal.target) { gcal.calendars().firstOrNull { it.id == gcal.target }?.let { "${it.name} (${it.account})" } }
            Hint(DaydanText.t(arabic, "تُكتب في: ", "Written to: ") + (name ?: "—"))
            ActionRow(DaydanText.t(arabic, "غيّر التقويم", "Change calendar")) { turnOn(Pending.Write) }
            Hint(DaydanText.t(arabic, "تعديل هذه المواعيد في قوقل لا يرجع إلى ديدن، وإذا عدّلتها في ديدن تُعتمد نسخة ديدن.",
                "Changes made to these events in Google do not come back to Daydan; when you change the item in Daydan, Daydan's version wins."))
            Hint(DaydanText.t(arabic, "تظهر العناوين كاملة في قوقل حتى لو أخفيت التفاصيل في ديدن وهو مقفل.",
                "Titles show in full in Google, even when Daydan hides details while locked."))
        } else Hint(DaydanText.t(arabic, "ننصح بإنشاء تقويم باسم «دَيْدَن» مرة واحدة في تقويم قوقل على الويب، ثم اختياره هنا، ليبقى تقويمك الأساسي مرتبًا.",
            "We suggest creating a calendar named “Daydan” once in Google Calendar on the web and picking it here, so your main calendar stays tidy."))
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }

        if (gcal.writeOn) Advanced(arabic) {
            val t = gcal.types
            SwitchRow(DaydanText.t(arabic, "التذكيرات", "Reminders"), t.reminders, { gcal.chooseTypes(t.copy(reminders = it)) })
            SwitchRow(DaydanText.t(arabic, "المهام التي لها تاريخ", "Tasks with a date"), t.tasks, { gcal.chooseTypes(t.copy(tasks = it)) })
            SwitchRow(DaydanText.t(arabic, "العدّ التنازلي", "Countdowns"), t.countdowns, { gcal.chooseTypes(t.copy(countdowns = it)) })
            SwitchRow(DaydanText.t(arabic, "الدعوات التي لها تاريخ", "Invitations with a date"), t.invitations, { gcal.chooseTypes(t.copy(invitations = it)) })
            SwitchRow(DaydanText.t(arabic, "المناسبات الدينية المميّزة بنجمة", "Starred religious occasions"), t.occasions, { gcal.chooseTypes(t.copy(occasions = it)) })
        }
    }

    if (showPicker) {
        val all = remember { gcal.calendars() }
        var chosen by remember { mutableStateOf(gcal.shown) }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(DaydanText.t(arabic, "التقويمات المعروضة", "Calendars to show")) },
            text = {
                if (all.isEmpty()) Text(DaydanText.t(arabic, "لا توجد تقويمات على هذا الجوال.", "There are no calendars on this phone."))
                else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(all, key = { it.id }) { c ->
                        val on = c.id in chosen
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox) { chosen = if (it) chosen + c.id else chosen - c.id },
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, null)
                            CalendarLabel(c)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { gcal.chooseShown(chosen); showPicker = false }) { Text(DaydanText.t(arabic, "تم", "Done")) } },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text(DaydanText.t(arabic, "إلغاء", "Cancel")) } },
        )
    }

    if (showTarget) {
        val writable = remember { gcal.calendars().filter { it.googleWritable } }
        var chosen by remember { mutableStateOf(gcal.target ?: writable.firstOrNull()?.id) }
        AlertDialog(
            onDismissRequest = { showTarget = false },
            title = { Text(DaydanText.t(arabic, "أضف مواعيد ديدن إلى", "Add Daydan items to")) },
            text = {
                if (writable.isEmpty()) Text(DaydanText.t(arabic,
                    "لا يوجد على هذا الجوال تقويم قوقل يمكن الكتابة فيه. أضف حساب قوقل في إعدادات الجوال، أو أنشئ تقويمًا باسم «دَيْدَن» في تقويم قوقل على الويب، ثم ارجع هنا.",
                    "There is no Google calendar on this phone that Daydan can add to. Add a Google account in the phone's settings, or create a calendar named “Daydan” in Google Calendar on the web, then come back here."))
                else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(writable, key = { it.id }) { c ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(c.id == chosen, role = Role.RadioButton) { chosen = c.id },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(c.id == chosen, null)
                            CalendarLabel(c)
                        }
                    }
                }
            },
            confirmButton = {
                if (writable.isNotEmpty()) TextButton(onClick = { chosen?.let(gcal::startWriting); showTarget = false }) { Text(DaydanText.t(arabic, "ابدأ", "Start")) }
            },
            dismissButton = { TextButton(onClick = { showTarget = false }) { Text(DaydanText.t(arabic, "إغلاق", "Close")) } },
        )
    }

    if (askRemove) AlertDialog(
        onDismissRequest = { askRemove = false },
        title = { Text(DaydanText.t(arabic, "إيقاف الإضافة إلى قوقل", "Stop adding to Google")) },
        text = { Text(DaydanText.t(arabic, "هل تحذف من قوقل المواعيد التي أضافها ديدن؟ لن يُمسّ أي موعد آخر.",
            "Remove the events Daydan added from Google? No other event is touched.")) },
        confirmButton = { TextButton(onClick = { gcal.stopWriting(removeEvents = true); askRemove = false }) { Text(DaydanText.t(arabic, "احذفها", "Remove them")) } },
        dismissButton = { TextButton(onClick = { gcal.stopWriting(removeEvents = false); askRemove = false }) { Text(DaydanText.t(arabic, "أبقِها", "Keep them")) } },
    )
}

@Composable
private fun CalendarLabel(c: CalendarInfo) {
    Box(Modifier.size(12.dp).background(Color(c.color), CircleShape))
    Spacer(Modifier.width(8.dp))
    Column {
        Text(c.name)
        Text(c.account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ColumnScope.Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
