package com.abu3lhassan.daydan.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.DaydanLogo
import com.abu3lhassan.daydan.settings.CityPickerDialog
import com.abu3lhassan.daydan.ui.DaydanText

/** First screen on a fresh install: restore a backup, or start new. */
@Composable
fun WelcomeScreen(arabic: Boolean, note: String, onRestore: () -> Unit, onNewUser: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        DaydanLogo(size = 96)
        Spacer(Modifier.height(16.dp))
        Text(DaydanText.t(arabic, "أهلًا بك في دَيْدَن", "Welcome to Daydan"), style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(8.dp))
        Text(DaydanText.t(arabic, "هل لديك نسخة احتياطية تريد استعادتها؟", "Do you have a backup to restore?"),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRestore, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(DaydanText.t(arabic, "لدي نسخة احتياطية", "I have a backup")) }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onNewUser, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(DaydanText.t(arabic, "مستخدم جديد", "New user")) }
        if (note.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(note, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** One screen: is today's Hijri date right (−1 / correct / +1), and the city for maghrib (skippable). */
@Composable
fun FirstLaunchScreen(arabic: Boolean, state: DaydanState, onDone: () -> Unit) {
    var delta by rememberSaveable { mutableIntStateOf(0) }
    var showCities by rememberSaveable { mutableStateOf(false) }
    val shown = state.engine.resolve(state.effective)
    val day = (shown.day + delta).coerceIn(1, 30)
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(24.dp))
        Text(
            DaydanText.t(arabic, "اليوم ${DaydanText.hijriDayMonth(day, shown.month, true)}، صحيح حسب تقويمك؟",
                "Is today ${DaydanText.hijriDayMonth(day, shown.month, false)} in your calendar?"),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // isolated so "−1" keeps its order in Arabic
            listOf(-1 to "⁦−1⁩", 0 to DaydanText.t(arabic, "صحيح", "Correct"), 1 to "⁦+1⁩").forEach { (d, label) ->
                if (d == delta) FilledTonalButton(onClick = { delta = d }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text(label) }
                else OutlinedButton(onClick = { delta = d }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text(label) }
            }
        }
        Text(DaydanText.t(arabic, "مدينتك", "Your city"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(state.city?.name ?: DaydanText.t(arabic, "ليبدأ اليوم الهجري من المغرب في مدينتك.", "So the Hijri day starts at maghrib in your city."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showCities = true }, Modifier.heightIn(min = 48.dp)) {
                Text(if (state.city == null) DaydanText.t(arabic, "حدّد موقعي أو مدينتي", "Set my location or city") else DaydanText.t(arabic, "غيّر المدينة", "Change city"))
            }
        }
        if (state.city == null) Text(DaydanText.t(arabic, "يمكنك تخطّيها الآن وتحديدها لاحقًا من الإعدادات.", "You can skip this now and set it later in Settings."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Button(onClick = { if (state.confirmFirstLaunch(delta)) onDone() }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(DaydanText.t(arabic, "ابدأ", "Start"))
        }
    }
    if (showCities) CityPickerDialog(arabic, state) { showCities = false }
}
