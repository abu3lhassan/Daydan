@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.abu3lhassan.daydan.shell

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import com.abu3lhassan.daydan.ui.IconLabel
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.abu3lhassan.daydan.ui.glass
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.countdown.CountdownTarget
import com.abu3lhassan.daydan.countdown.Repeat
import com.abu3lhassan.daydan.notes.CheckItem
import com.abu3lhassan.daydan.notes.InkPad
import com.abu3lhassan.daydan.notes.Note
import com.abu3lhassan.daydan.notes.NoteFormat
import com.abu3lhassan.daydan.notes.NoteReminders
import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import com.abu3lhassan.daydan.notes.Notes
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import com.abu3lhassan.daydan.reminders.isPastOnce
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import com.abu3lhassan.daydan.tasks.Task
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.SwatchPicker
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

enum class QuickKind { Reminder, Task, Note, Countdown, Invitation }

/** Sheet shell for every editor: title, fields, one primary button. */
@Composable
private fun EditorSheet(title: String, onDismiss: () -> Unit, primary: String, primaryEnabled: Boolean, onPrimary: () -> Unit,
                        secondary: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = com.abu3lhassan.daydan.ui.sheetGround(), contentColor = MaterialTheme.colorScheme.onSurface, dragHandle = { com.abu3lhassan.daydan.ui.GoldHandle() }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).imePadding().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            content()
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                secondary?.invoke()
                Spacer(Modifier.weight(1f))
                Button(onClick = onPrimary, enabled = primaryEnabled, modifier = Modifier.heightIn(min = 52.dp).widthIn(min = 120.dp)) {
                    Text(primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** The whole row toggles, so the label is a 48 dp target too. */
@Composable
private fun LabeledSwitch(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f)); Switch(checked, null)
    }
}

@Composable
private fun TitleField(value: String, onChange: (String) -> Unit, label: String, autofocus: Boolean) {
    val focus = remember { FocusRequester() }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().focusRequester(focus), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    )
    if (autofocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
fun QuickAddSheet(arabic: Boolean, onPick: (QuickKind) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.abu3lhassan.daydan.ui.sheetGround(), contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { com.abu3lhassan.daydan.ui.GoldHandle() }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                QuickKind.Reminder to DaydanText.t(arabic, "تذكير", "Reminder"),
                QuickKind.Task to DaydanText.t(arabic, "مهمة", "Task"),
                QuickKind.Note to DaydanText.t(arabic, "ملاحظة", "Note"),
                QuickKind.Countdown to DaydanText.t(arabic, "عدّ تنازلي", "Countdown"),
                QuickKind.Invitation to DaydanText.t(arabic, "دعوة", "Invitation"),
            ).forEach { (kind, label) ->
                val shape = RoundedCornerShape(18.dp)
                Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).glass(shape).clip(shape)
                    .clickable(role = Role.Button) { onPick(kind) }.padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ date and time pickers

@Composable
fun DateField(arabic: Boolean, label: String, date: LocalDate?, onChange: (LocalDate?) -> Unit, allowClear: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { open = true }, Modifier.heightIn(min = 48.dp)) {
            Text(if (date == null) label else "${DaydanText.weekday(date, arabic)} ${DaydanText.gregorian(date, arabic)}")
        }
        if (allowClear && date != null) TextButton(onClick = { onChange(null) }) { Text(DaydanText.t(arabic, "بلا تاريخ", "No date")) }
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text(DaydanText.t(arabic, "تم", "OK")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(DaydanText.t(arabic, "إلغاء", "Cancel")) } }
        ) { DatePicker(state) }
    }
}

@Composable
fun TimeField(arabic: Boolean, time: LocalTime, onChange: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.time(time, arabic)) }
    if (open) {
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { onChange(LocalTime.of(state.hour, state.minute)); open = false }) { Text(DaydanText.t(arabic, "تم", "OK")) } },
            dismissButton = { TextButton(onClick = { open = false }) { Text(DaydanText.t(arabic, "إلغاء", "Cancel")) } },
            text = { TimePicker(state) }
        )
    }
}

@Composable
private fun NumberStepper(arabic: Boolean, label: String, value: Int, range: IntRange, display: (Int) -> String = { it.toString() }, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, Modifier.weight(1f))
        TextButton(onClick = { onChange(if (value <= range.first) range.last else value - 1) }, Modifier.heightIn(min = 48.dp)) { Text("−") }
        Text(display(value), fontWeight = FontWeight.SemiBold)
        TextButton(onClick = { onChange(if (value >= range.last) range.first else value + 1) }, Modifier.heightIn(min = 48.dp)) { Text("+") }
    }
    @Suppress("UNUSED_EXPRESSION") arabic
}

// ------------------------------------------------------------------ task

/** Next full hour from now: the default moment of a new reminder (never in the past). */
private fun nextHour(): LocalDateTime = LocalDateTime.now().plusHours(1).truncatedTo(ChronoUnit.HOURS)

@Composable
private fun PastLine(arabic: Boolean) {
    Text(DaydanText.t(arabic, "هذا الوقت مضى. اختر وقتًا قادمًا.", "That time has passed. Pick a time ahead."), color = MaterialTheme.colorScheme.error)
}

@Composable
fun TaskEditor(arabic: Boolean, initial: Task?, initialReminder: Reminder?, newId: (String) -> String,
               onSave: (Task, Reminder?) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var due by rememberSaveable { mutableStateOf(initial?.dueDate?.toString()) }
    var remind by rememberSaveable { mutableStateOf(initialReminder != null) }
    var time by rememberSaveable { mutableStateOf((initialReminder?.time ?: nextHour().toLocalTime()).toString()) }
    // a reminder without a due date fires on the next full hour's day
    val fallbackDay = initialReminder?.date ?: nextHour().toLocalDate()
    fun reminderFor(id: String, taskId: String) = Reminder(id, title.trim(), LocalTime.parse(time),
        due?.let(LocalDate::parse) ?: fallbackDay, ReminderRepeat.None, true, taskId)
    val past = remind && isPastOnce(reminderFor("", ""), LocalDateTime.now())
    EditorSheet(
        title = DaydanText.t(arabic, if (initial == null) "مهمة جديدة" else "تعديل المهمة", if (initial == null) "New task" else "Edit task"),
        onDismiss = onDismiss, primary = DaydanText.t(arabic, "حفظ", "Save"), primaryEnabled = title.isNotBlank() && !past,
        onPrimary = {
            val task = (initial ?: Task(newId("task"), "", false, null, null, Instant.now(), null))
                .copy(title = title.trim(), dueDate = due?.let(LocalDate::parse))
            val reminder = if (remind) reminderFor(initialReminder?.id ?: newId("rem"), task.id) else null
            onSave(task, reminder)
        },
        secondary = onDelete?.let { { TextButton(onClick = it) { Text(DaydanText.t(arabic, "حذف", "Delete"), color = MaterialTheme.colorScheme.error) } } }
    ) {
        TitleField(title, { title = it }, DaydanText.t(arabic, "المهمة", "Task"), initial == null)
        DateField(arabic, DaydanText.t(arabic, "تاريخ الاستحقاق (اختياري)", "Due date (optional)"), due?.let(LocalDate::parse), { due = it?.toString() })
        LabeledSwitch(DaydanText.t(arabic, "ذكّرني", "Remind me"), remind) { remind = it }
        if (remind) TimeField(arabic, LocalTime.parse(time)) { time = it.toString() }
        if (past) PastLine(arabic)
    }
}

// ------------------------------------------------------------------ reminder

private enum class RepeatKind { Once, Daily, Weekly, Monthly, HijriMonthly, HijriYearly }

@Composable
fun ReminderEditor(arabic: Boolean, initial: Reminder?, today: LocalDate, newId: (String) -> String,
                   onSave: (Reminder) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    val rep = initial?.repeat ?: ReminderRepeat.None
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var time by rememberSaveable { mutableStateOf((initial?.time ?: nextHour().toLocalTime()).toString()) }
    var date by rememberSaveable { mutableStateOf((initial?.date ?: nextHour().toLocalDate()).toString()) }
    var kind by rememberSaveable {
        mutableStateOf(when (rep) {
            ReminderRepeat.None -> RepeatKind.Once; ReminderRepeat.Daily -> RepeatKind.Daily
            is ReminderRepeat.Weekly -> RepeatKind.Weekly; is ReminderRepeat.Monthly -> RepeatKind.Monthly
            is ReminderRepeat.HijriMonthly -> RepeatKind.HijriMonthly; is ReminderRepeat.HijriYearly -> RepeatKind.HijriYearly
        })
    }
    var weekDays by rememberSaveable { mutableStateOf((rep as? ReminderRepeat.Weekly)?.days?.map { it.value } ?: listOf(today.dayOfWeek.value)) }
    var monthDay by rememberSaveable { mutableStateOf((rep as? ReminderRepeat.Monthly)?.dayOfMonth ?: today.dayOfMonth) }
    var hijriDays by rememberSaveable { mutableStateOf((rep as? ReminderRepeat.HijriMonthly)?.days?.toList() ?: listOf(1)) }
    var hMonth by rememberSaveable { mutableStateOf((rep as? ReminderRepeat.HijriYearly)?.month ?: 1) }
    var hDay by rememberSaveable { mutableStateOf((rep as? ReminderRepeat.HijriYearly)?.day ?: 1) }
    var enabled by rememberSaveable { mutableStateOf(initial?.enabled ?: true) }
    val past = kind == RepeatKind.Once && enabled && LocalDate.parse(date).atTime(LocalTime.parse(time)).let { !it.isAfter(LocalDateTime.now()) }

    EditorSheet(
        title = DaydanText.t(arabic, if (initial == null) "تذكير جديد" else "تعديل التذكير", if (initial == null) "New reminder" else "Edit reminder"),
        onDismiss = onDismiss, primary = DaydanText.t(arabic, "حفظ", "Save"),
        primaryEnabled = title.isNotBlank() && !(kind == RepeatKind.Weekly && weekDays.isEmpty()) && !(kind == RepeatKind.HijriMonthly && hijriDays.isEmpty()) && !past,
        onPrimary = {
            val repeat = when (kind) {
                RepeatKind.Once -> ReminderRepeat.None
                RepeatKind.Daily -> ReminderRepeat.Daily
                RepeatKind.Weekly -> ReminderRepeat.Weekly(weekDays.map(DayOfWeek::of).toSet())
                RepeatKind.Monthly -> ReminderRepeat.Monthly(monthDay)
                RepeatKind.HijriMonthly -> ReminderRepeat.HijriMonthly(hijriDays.toSet())
                RepeatKind.HijriYearly -> ReminderRepeat.HijriYearly(hMonth, hDay)
            }
            onSave(Reminder(initial?.id ?: newId("rem"), title.trim(), LocalTime.parse(time),
                if (kind == RepeatKind.Once) LocalDate.parse(date) else null, repeat, enabled, initial?.linkedTaskId))
        },
        secondary = onDelete?.let { { TextButton(onClick = it) { Text(DaydanText.t(arabic, "حذف", "Delete"), color = MaterialTheme.colorScheme.error) } } }
    ) {
        TitleField(title, { title = it }, DaydanText.t(arabic, "ذكّرني بـ", "Remind me to"), initial == null)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TimeField(arabic, LocalTime.parse(time)) { time = it.toString() }
            if (kind == RepeatKind.Once) DateField(arabic, "", LocalDate.parse(date), { it?.let { d -> date = d.toString() } }, allowClear = false)
        }
        if (past) PastLine(arabic)
        Text(DaydanText.t(arabic, "التكرار", "Repeat"), style = MaterialTheme.typography.labelLarge)
        com.abu3lhassan.daydan.ui.WrapRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                RepeatKind.Once to DaydanText.t(arabic, "مرة واحدة", "Once"),
                RepeatKind.Daily to DaydanText.t(arabic, "يوميًا", "Daily"),
                RepeatKind.Weekly to DaydanText.t(arabic, "أسبوعيًا", "Weekly"),
                RepeatKind.Monthly to DaydanText.t(arabic, "شهريًا", "Monthly"),
                RepeatKind.HijriMonthly to DaydanText.t(arabic, "كل شهر هجري", "Every Hijri month"),
                RepeatKind.HijriYearly to DaydanText.t(arabic, "كل سنة هجرية", "Every Hijri year"),
            ).forEach { (k, label) -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp)) }
        }
        when (kind) {
            RepeatKind.Weekly -> com.abu3lhassan.daydan.ui.WrapRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(6, 7, 1, 2, 3, 4, 5).forEach { v ->
                    val sel = v in weekDays
                    FilterChip(sel, { weekDays = if (sel) weekDays - v else weekDays + v },
                        label = { Text(DayOfWeek.of(v).getDisplayName(java.time.format.TextStyle.SHORT, DaydanText.locale(arabic))) },
                        modifier = Modifier.heightIn(min = 48.dp))
                }
            }
            RepeatKind.Monthly -> NumberStepper(arabic, DaydanText.t(arabic, "يوم الشهر", "Day of month"), monthDay, 1..31) { monthDay = it }
            RepeatKind.HijriMonthly -> {
                Text(DaydanText.t(arabic, "أيام الشهر الهجري (يُتخطّى اليوم ٣٠ إن كان الشهر ٢٩ يومًا)", "Days of the Hijri month (day 30 is skipped in a 29-day month)"),
                    style = MaterialTheme.typography.bodySmall)
                com.abu3lhassan.daydan.ui.WrapRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..30).forEach { d ->
                        val sel = d in hijriDays
                        FilterChip(sel, { hijriDays = if (sel) hijriDays - d else hijriDays + d }, label = { Text("$d") }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
            }
            RepeatKind.HijriYearly -> {
                NumberStepper(arabic, DaydanText.t(arabic, "الشهر", "Month"), hMonth, 1..12, { DaydanText.hijriMonth(it, arabic) }) { hMonth = it }
                NumberStepper(arabic, DaydanText.t(arabic, "اليوم", "Day"), hDay, 1..30) { hDay = it }
            }
            else -> {}
        }
        if (initial != null) LabeledSwitch(DaydanText.t(arabic, "مفعّل", "On"), enabled) { enabled = it }
    }
}

// ------------------------------------------------------------------ note

@Composable
fun NoteEditor(arabic: Boolean, initial: Note?, initialReminder: Reminder?, newId: (String) -> String,
               onSave: (Note, Reminder?) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var body by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial?.body ?: "")) }
    var color by rememberSaveable { mutableStateOf(initial?.colorKey ?: "paper") }
    var pinned by rememberSaveable { mutableStateOf(initial?.pinned ?: false) }
    var checklist by rememberSaveable { mutableStateOf(initial?.isChecklist == true) }
    // items are kept as "1text"/"0text" strings so they survive rotation
    var items by rememberSaveable { mutableStateOf(initial?.items.orEmpty().map { (if (it.done) "1" else "0") + it.text }) }
    var ink by remember { mutableStateOf(initial?.ink.orEmpty()) }
    var drawing by rememberSaveable { mutableStateOf(initial?.ink?.isNotEmpty() == true) }
    // a one-time reminder that already went off is not carried over: saving the note drops it
    var remind by rememberSaveable { mutableStateOf(NoteReminders.upcoming(initialReminder, LocalDateTime.now())) }
    var remTime by rememberSaveable { mutableStateOf((initialReminder?.time ?: nextHour().toLocalTime()).toString()) }
    var remDate by rememberSaveable { mutableStateOf((initialReminder?.date ?: nextHour().toLocalDate()).toString()) }
    val remPast = remind && !LocalDate.parse(remDate).atTime(LocalTime.parse(remTime)).isAfter(LocalDateTime.now())
    val checkItems = items.map { CheckItem(it.drop(1), it.startsWith("1")) }
    val hasContent = title.isNotBlank() || (if (checklist) checkItems.any { it.text.isNotBlank() } else body.text.isNotBlank()) || ink.isNotEmpty()
    fun apply(e: NoteFormat.Edit) { body = TextFieldValue(e.text, TextRange(e.cursor, e.selEnd)) }
    EditorSheet(
        title = DaydanText.t(arabic, if (initial == null) "ملاحظة جديدة" else "تعديل الملاحظة", if (initial == null) "New note" else "Edit note"),
        onDismiss = onDismiss, primary = DaydanText.t(arabic, "حفظ", "Save"), primaryEnabled = hasContent && !remPast,
        onPrimary = {
            val note = Note(initial?.id ?: newId("note"), title.trim(), if (checklist) "" else body.text.trimEnd(), color, pinned, Instant.now(),
                items = if (checklist) checkItems.filter { it.text.isNotBlank() }.map { it.copy(text = it.text.trim()) } else emptyList(),
                ink = ink, reminderId = initial?.reminderId)
            val reminder = if (!remind) null else Reminder(initialReminder?.id ?: newId("rem"), NoteReminders.title(note),
                LocalTime.parse(remTime), LocalDate.parse(remDate), ReminderRepeat.None, true, null)
            onSave(note, reminder)
        },
        secondary = onDelete?.let { { TextButton(onClick = it) { Text(DaydanText.t(arabic, "حذف", "Delete"), color = MaterialTheme.colorScheme.error) } } }
    ) {
        TitleField(title, { title = it }, DaydanText.t(arabic, "العنوان", "Title"), initial == null)
        // list tools: bullets and numbers apply to every selected line; the checklist turns lines into tick boxes
        com.abu3lhassan.daydan.ui.WrapRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!checklist) {
                FilterChip(false, { apply(NoteFormat.toggleBullets(body.text, body.selection.min, body.selection.max)) },
                    label = { Text(DaydanText.t(arabic, "• تنقيط", "• Bullets")) }, modifier = Modifier.heightIn(min = 48.dp))
                FilterChip(false, { apply(NoteFormat.toggleNumbers(body.text, body.selection.min, body.selection.max)) },
                    label = { Text(DaydanText.t(arabic, "١. ترقيم", "1. Numbers")) }, modifier = Modifier.heightIn(min = 48.dp))
            }
            FilterChip(checklist, {
                if (checklist) { body = TextFieldValue(NoteFormat.fromItems(checkItems.filter { it.text.isNotBlank() })); checklist = false }
                else { items = NoteFormat.toItems(body.text).map { (if (it.done) "1" else "0") + it.text }.ifEmpty { listOf("0") }; checklist = true }
            }, label = { IconLabel(DaydanIcons.Checklist, DaydanText.t(arabic, "قائمة صحّ", "Checklist"), iconSize = 16.dp) }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(drawing, { drawing = !drawing }, label = { IconLabel(DaydanIcons.Pen, DaydanText.t(arabic, "قلم", "Pen"), iconSize = 16.dp) }, modifier = Modifier.heightIn(min = 48.dp))
        }
        if (checklist) {
            items.forEachIndexed { i, raw ->
                val done = raw.startsWith("1")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(done, { v -> items = items.toMutableList().also { it[i] = (if (v) "1" else "0") + raw.drop(1) } })
                    OutlinedTextField(raw.drop(1), { v ->
                        // Enter splits the item: the rest of the line becomes a new item underneath
                        val parts = v.split('\n')
                        items = items.toMutableList().also { l -> l[i] = raw.take(1) + parts[0]; parts.drop(1).reversed().forEach { l.add(i + 1, "0$it") } }
                    }, Modifier.weight(1f), singleLine = false,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (done) TextDecoration.LineThrough else null))
                    TextButton(onClick = { items = items.toMutableList().also { it.removeAt(i) }.ifEmpty { listOf("0") } }, Modifier.heightIn(min = 48.dp)) {
                        Icon(DaydanIcons.Close, DaydanText.t(arabic, "حذف العنصر", "Remove item"), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            TextButton(onClick = { items = items + "0" }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "+ عنصر", "+ Item")) }
        } else {
            OutlinedTextField(body, { v -> val e = NoteFormat.afterEdit(body.text, v.text, v.selection.end)
                body = if (e.text == v.text) v else TextFieldValue(e.text, TextRange(e.cursor)) },
                Modifier.fillMaxWidth().heightIn(min = 140.dp), label = { Text(DaydanText.t(arabic, "الملاحظة", "Note")) })
        }
        if (drawing) InkPad(arabic, ink) { ink = it }
        LabeledSwitch(DaydanText.t(arabic, "ذكّرني بهذه الملاحظة", "Remind me of this note"), remind) { remind = it }
        if (remind) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TimeField(arabic, LocalTime.parse(remTime)) { remTime = it.toString() }
                DateField(arabic, "", LocalDate.parse(remDate), { it?.let { d -> remDate = d.toString() } }, allowClear = false)
            }
            if (remPast) PastLine(arabic)
        }
        SwatchPicker(Notes.colorKeys, color) { color = it }
        LabeledSwitch(DaydanText.t(arabic, "تثبيت في صفحة اليوم", "Pin to Today"), pinned) { pinned = it }
    }
}

// ------------------------------------------------------------------ countdown

@Composable
fun CountdownEditor(arabic: Boolean, initial: Countdown?, today: LocalDate, newId: (String) -> String,
                    onSave: (Countdown) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    val t = initial?.target
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var hijri by rememberSaveable { mutableStateOf(t is CountdownTarget.Hijri) }
    var date by rememberSaveable { mutableStateOf(((t as? CountdownTarget.Gregorian)?.date ?: today.plusDays(7)).toString()) }
    var hMonth by rememberSaveable { mutableStateOf((t as? CountdownTarget.Hijri)?.month ?: 9) }
    var hDay by rememberSaveable { mutableStateOf((t as? CountdownTarget.Hijri)?.day ?: 1) }
    var yearly by rememberSaveable { mutableStateOf(initial?.repeat == Repeat.YEARLY) }
    var emoji by rememberSaveable { mutableStateOf(initial?.emoji ?: "") }
    var color by rememberSaveable { mutableStateOf(initial?.colorKey ?: "gold") }
    EditorSheet(
        title = DaydanText.t(arabic, if (initial == null) "عدّ تنازلي جديد" else "تعديل العدّ التنازلي", if (initial == null) "New countdown" else "Edit countdown"),
        onDismiss = onDismiss, primary = DaydanText.t(arabic, "حفظ", "Save"), primaryEnabled = title.isNotBlank(),
        onPrimary = {
            val target = if (hijri) CountdownTarget.Hijri(hMonth, hDay, null) else CountdownTarget.Gregorian(LocalDate.parse(date))
            // a Hijri date without a year always means "the next time it comes"
            val repeat = if (yearly || hijri) Repeat.YEARLY else Repeat.NONE
            onSave(Countdown(initial?.id ?: newId("cd"), title.trim(), target, repeat, emoji.trim().ifBlank { null }, color, initial?.createdAt ?: Instant.now()))
        },
        secondary = onDelete?.let { { TextButton(onClick = it) { Text(DaydanText.t(arabic, "حذف", "Delete"), color = MaterialTheme.colorScheme.error) } } }
    ) {
        TitleField(title, { title = it }, DaydanText.t(arabic, "العنوان", "Title"), initial == null)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(!hijri, { hijri = false }, label = { Text(DaydanText.t(arabic, "ميلادي", "Gregorian")) }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(hijri, { hijri = true }, label = { Text(DaydanText.t(arabic, "هجري", "Hijri")) }, modifier = Modifier.heightIn(min = 48.dp))
        }
        if (hijri) {
            NumberStepper(arabic, DaydanText.t(arabic, "الشهر", "Month"), hMonth, 1..12, { DaydanText.hijriMonth(it, arabic) }) { hMonth = it }
            NumberStepper(arabic, DaydanText.t(arabic, "اليوم", "Day"), hDay, 1..30) { hDay = it }
            Text(DaydanText.t(arabic, "يتكرر كل سنة هجرية.", "Repeats every Hijri year."), style = MaterialTheme.typography.bodySmall)
        } else {
            DateField(arabic, "", LocalDate.parse(date), { it?.let { d -> date = d.toString() } }, allowClear = false)
            LabeledSwitch(DaydanText.t(arabic, "يتكرر كل سنة", "Repeats every year"), yearly) { yearly = it }
        }
        OutlinedTextField(emoji, { if (it.length <= 4) emoji = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(DaydanText.t(arabic, "رمز تعبيري (اختياري)", "Emoji (optional)")) })
        SwatchPicker(listOf("gold", "rose", "sage", "sky", "lavender"), color) { color = it }
        Spacer(Modifier.height(4.dp))
    }
}
