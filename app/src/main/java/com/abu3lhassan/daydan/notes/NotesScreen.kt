package com.abu3lhassan.daydan.notes

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import com.abu3lhassan.daydan.ui.IconLabel
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import com.abu3lhassan.daydan.ui.swatchGlass
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.shell.DaydanState
import com.abu3lhassan.daydan.ui.CardShape
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.EmptyLine
import com.abu3lhassan.daydan.ui.swatch
import java.time.LocalDateTime

@Composable
fun NotesScreen(arabic: Boolean, state: DaydanState, listState: LazyListState, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val notes = Notes.search(state.data.notes, query)
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.data.notes.isNotEmpty()) item(key = "search") {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(20.dp),
                label = { Text(DaydanText.t(arabic, "ابحث في الملاحظات", "Search notes")) })
        }
        if (state.data.notes.isEmpty()) item { EmptyLine(DaydanText.t(arabic, "لا ملاحظات. اضغط + لكتابة ملاحظة.", "No notes. Tap + to write one.")) }
        else if (notes.isEmpty()) item { EmptyLine(DaydanText.t(arabic, "لا نتائج.", "No results.")) }
        items(notes, key = { it.id }) { n ->
            Column(Modifier.fillMaxWidth().animateItem().swatchGlass(n.colorKey).clip(CardShape).clickable { onOpen(n.id) }.padding(16.dp)) {
                if (n.title.isNotBlank()) { if (n.pinned) IconLabel(DaydanIcons.Pin, n.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, iconSize = 16.dp)
                    else Text(n.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium) }
                if (n.title.isBlank() && n.pinned) Icon(DaydanIcons.Pin, DaydanText.t(arabic, "مثبّتة", "Pinned"), Modifier.size(16.dp), tint = goldInk())
                if (n.isChecklist) ChecklistPreview(n.items)
                else if (n.body.isNotBlank()) Text(n.body, maxLines = 6, overflow = TextOverflow.Ellipsis)
                if (n.ink.isNotEmpty()) InkView(n.ink, Modifier.padding(top = 8.dp).fillMaxWidth(0.4f))
                state.data.reminders.firstOrNull { it.id == n.reminderId }?.takeIf { NoteReminders.upcoming(it, LocalDateTime.now()) }?.let { r ->
                    IconLabel(DaydanIcons.Clock, DaydanText.time(r.time, arabic) + (r.date?.let { " · " + DaydanText.weekday(it, arabic) + " " + DaydanText.gregorian(it, arabic) } ?: ""),
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, iconSize = 16.dp)
                }
            }
        }
    }
}
