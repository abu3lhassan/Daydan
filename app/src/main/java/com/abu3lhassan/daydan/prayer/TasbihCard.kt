package com.abu3lhassan.daydan.prayer

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abu3lhassan.daydan.settings.DaydanPrefs
import com.abu3lhassan.daydan.ui.DaydanCard
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.WrapRow
import com.abu3lhassan.daydan.ui.goldInk
import com.abu3lhassan.daydan.ui.motion.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val MODES = listOf(TasbihMode.Single(33), TasbihMode.Single(34), TasbihMode.Single(100), TasbihMode.Zahra, TasbihMode.Free)

@Composable
internal fun TasbihCard(arabic: Boolean) {
    val context = LocalContext.current
    val prefs = remember { DaydanPrefs(context.applicationContext) }
    val view = LocalView.current
    val reduced = rememberReducedMotion()
    var t by remember { mutableStateOf(Tasbih.decode(prefs.tasbih)) }
    var beforeReset by remember { mutableStateOf<Tasbih?>(null) }
    fun save(n: Tasbih) { t = n; prefs.tasbih = n.encode() }
    val gold = goldInk()
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    val pop = remember { Animatable(1f) }
    LaunchedEffect(t.total, t.lastStep) {
        if (!reduced && t.lastStep in setOf(TasbihStep.RoundDone, TasbihStep.PhraseDone, TasbihStep.AllDone)) {
            pop.snapTo(1.05f); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 320f))
        }
    }
    val beads = t.limit.takeIf { it in 1..100 } ?: 33
    // free counting lights the ring round and round
    val lit = if (t.limit in 1..100) t.count.coerceAtMost(beads) else t.count % beads
    val finished = t.lastStep == TasbihStep.RoundDone || t.lastStep == TasbihStep.AllDone

    DaydanCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(DaydanText.t(arabic, "السبحة", "Tasbih"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (t.rounds > 0 && t.mode != TasbihMode.Free) Text(DaydanText.t(arabic, "الدورات ${t.rounds}", "Rounds ${t.rounds}"), style = MaterialTheme.typography.labelLarge, color = gold)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(272.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(CircleShape)
                    .clickable(role = Role.Button) {
                        beforeReset = null
                        val n = t.tap(); save(n)
                        view.performHapticFeedback(when (n.lastStep) {
                            TasbihStep.RoundDone, TasbihStep.PhraseDone -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
                            TasbihStep.AllDone -> HapticFeedbackConstants.LONG_PRESS
                            else -> HapticFeedbackConstants.CLOCK_TICK
                        })
                    }
                    .semantics { contentDescription = DaydanText.t(arabic, "سبّح. العدد ${t.count}", "Count. Now ${t.count}") },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = center
                    val r = size.minDimension / 2 - 18.dp.toPx()
                    val step = (2 * PI / beads).toFloat()
                    val bead = min(9.dp.toPx(), r * step * 0.36f)
                    if (finished) drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.22f), Color.Transparent), c, r), r, c)
                    drawCircle(faint.copy(alpha = 0.28f), r, c, style = Stroke(1.dp.toPx()))
                    // the head bead marks where a round starts
                    drawOval(gold, Offset(c.x - bead * 0.7f, c.y - r - bead * 2.6f), androidx.compose.ui.geometry.Size(bead * 1.4f, bead * 2.2f))
                    for (i in 0 until beads) {
                        val a = -PI / 2 + i * step
                        val p = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
                        when {
                            i < lit -> {
                                drawCircle(gold, bead, p)
                                drawCircle(Color.White.copy(alpha = 0.35f), bead * 0.35f, Offset(p.x - bead * 0.3f, p.y - bead * 0.3f))
                            }
                            i == lit -> drawCircle(gold, bead, p, style = Stroke(2.dp.toPx()))
                            else -> drawCircle(faint.copy(alpha = 0.3f), bead * 0.8f, p)
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (t.mode == TasbihMode.Zahra) {
                        val phrase = if (t.lastStep == TasbihStep.AllDone) Tasbih.ZAHRA.lastIndex else t.phrase
                        Text(if (arabic) Tasbih.ZAHRA[phrase].first else Tasbih.ZAHRA_EN[phrase], style = MaterialTheme.typography.titleMedium, color = gold)
                    }
                    Text("${t.count}", fontSize = 64.sp, fontWeight = FontWeight.Light, color = gold)
                    Text(
                        when {
                            t.mode == TasbihMode.Zahra && t.lastStep == TasbihStep.AllDone -> DaydanText.t(arabic, "تمّ تسبيح الزهراء", "Tasbih al-Zahra complete")
                            t.mode == TasbihMode.Zahra -> DaydanText.t(arabic, "من ${t.limit} · ${t.phrase + 1} من 3", "of ${t.limit} · ${t.phrase + 1} of 3")
                            t.limit > 0 -> DaydanText.t(arabic, "من ${t.limit}", "of ${t.limit}")
                            else -> DaydanText.t(arabic, "اضغط للعد", "Tap to count")
                        },
                        style = MaterialTheme.typography.bodyMedium, color = faint,
                    )
                }
            }
        }
        WrapRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MODES.forEach { m ->
                FilterChip(t.mode == m, { beforeReset = null; save(Tasbih(m)) }, modifier = Modifier.heightIn(min = 48.dp), label = {
                    Text(when (m) {
                        TasbihMode.Zahra -> DaydanText.t(arabic, "تسبيح الزهراء", "Tasbih al-Zahra")
                        TasbihMode.Free -> DaydanText.t(arabic, "بلا حدّ", "No limit")
                        is TasbihMode.Single -> "${m.target}"
                    })
                })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                val back = beforeReset
                if (back != null) { save(back); beforeReset = null } else save(t.undo())
            }, Modifier.heightIn(min = 48.dp), enabled = beforeReset != null || t.count > 0 || t.phrase > 0) {
                Text(DaydanText.t(arabic, "تراجع", "Undo"), color = gold)
            }
            TextButton(onClick = { if (t.total > 0 || t.count > 0) { beforeReset = t; save(t.reset()) } }, Modifier.heightIn(min = 48.dp)) {
                Text(DaydanText.t(arabic, "صفّر", "Reset"), color = gold)
            }
        }
    }
}
