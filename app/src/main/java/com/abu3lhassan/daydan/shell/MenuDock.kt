package com.abu3lhassan.daydan.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.EaseOutExpo
import com.abu3lhassan.daydan.ui.Jewel
import com.abu3lhassan.daydan.ui.glass
import com.abu3lhassan.daydan.ui.goldInk
import com.abu3lhassan.daydan.ui.isNight
import com.abu3lhassan.daydan.ui.pressScale
import com.abu3lhassan.daydan.ui.theme.DaydanPalette

private fun tabIcon(tab: DaydanTab): ImageVector = when (tab) {
    DaydanTab.Today -> DaydanIcons.Today
    DaydanTab.Prayer -> DaydanIcons.Prayer
    DaydanTab.Calendar -> DaydanIcons.Calendar
    DaydanTab.Countdowns -> DaydanIcons.Countdown
    DaydanTab.Notes -> DaydanIcons.Notes
    DaydanTab.Places -> DaydanIcons.Places
}

internal fun tabLabel(tab: DaydanTab, arabic: Boolean): String = when (tab) {
    DaydanTab.Today -> DaydanText.t(arabic, "اليوم", "Today")
    DaydanTab.Prayer -> DaydanText.t(arabic, "الصلاة والقبلة", "Prayer and qibla")
    DaydanTab.Calendar -> DaydanText.t(arabic, "التقويم", "Calendar")
    DaydanTab.Countdowns -> DaydanText.t(arabic, "العدّ التنازلي", "Countdowns")
    DaydanTab.Notes -> DaydanText.t(arabic, "الملاحظات", "Notes")
    DaydanTab.Places -> DaydanText.t(arabic, "الأماكن والدعوات", "Places and invitations")
}

/**
 * The floating dock that replaces the tab bar: one glass pill that names where you are and opens the menu,
 * and the gold add button beside it.
 */
@Composable
internal fun MenuDock(arabic: Boolean, current: DaydanTab, showAdd: Boolean, reduced: Boolean, onMenu: () -> Unit, onAdd: () -> Unit) {
    val pill = RoundedCornerShape(30.dp)
    val menuPress = remember { MutableInteractionSource() }
    val addPress = remember { MutableInteractionSource() }
    val gold = Color(DaydanPalette.gold)
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 60.dp)
                .pressScale(menuPress, reduced)
                .glass(pill, emphasis = true)
                .background(Brush.linearGradient(Jewel.wash(isNight())), pill)
                .clip(pill)
                .clickable(menuPress, ripple(color = goldInk()), role = Role.Button, onClick = onMenu)
                .semantics { contentDescription = DaydanText.t(arabic, "القائمة، أنت في ", "Menu, you are in ") + tabLabel(current, arabic) }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(DaydanIcons.Menu, null, tint = goldInk())
            Spacer(Modifier.width(14.dp))
            Icon(tabIcon(current), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.width(8.dp))
            Text(tabLabel(current, arabic), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        if (showAdd) Box(
            Modifier.size(60.dp)
                .pressScale(addPress, reduced)
                .shadow(18.dp, CircleShape, ambientColor = gold.copy(alpha = 0.7f), spotColor = gold.copy(alpha = 0.7f))
                .background(Brush.linearGradient(listOf(Color(0xFFF0D9A0), gold, Color(0xFFB08A3E))), CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clip(CircleShape)
                .clickable(addPress, ripple(color = Color(DaydanPalette.ink)), role = Role.Button, onClick = onAdd)
                .semantics { contentDescription = DaydanText.t(arabic, "إضافة", "Add") },
            contentAlignment = Alignment.Center,
        ) { Icon(DaydanIcons.Add, null, Modifier.size(28.dp), tint = Color(DaydanPalette.ink)) }
    }
}

/**
 * The menu: a glass sheet that rises from the dock, every destination a pill; the current one carries the
 * jewel gradient. Items arrive one after another; with animations off they are simply there.
 */
@Composable
internal fun MenuPopup(
    visible: Boolean, arabic: Boolean, current: DaydanTab, reduced: Boolean,
    onSelect: (DaydanTab) -> Unit, onSettings: () -> Unit, onDismiss: () -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(if (reduced) 0 else 220)), exit = fadeOut(tween(if (reduced) 0 else 180))) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                    .clickable(remember { MutableInteractionSource() }, null, onClickLabel = DaydanText.t(arabic, "إغلاق", "Close"), onClick = onDismiss)
            )
        }
        AnimatedVisibility(
            visible, Modifier.align(Alignment.BottomCenter),
            enter = if (reduced) fadeIn(tween(0)) else slideInVertically(tween(420, easing = EaseOutExpo)) { it / 3 } +
                scaleIn(tween(420, easing = EaseOutExpo), initialScale = 0.92f) + fadeIn(tween(220)),
            exit = if (reduced) fadeOut(tween(0)) else slideOutVertically(tween(200)) { it / 4 } + scaleOut(tween(200), targetScale = 0.96f) + fadeOut(tween(160)),
        ) {
            val shape = RoundedCornerShape(32.dp)
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp)
                    .glass(shape, emphasis = true)
                    // solid under the glass: the menu must read cleanly over any screen
                    .background(if (isNight()) Color(0xFF15183A).copy(alpha = 0.97f) else Color(0xFFFFFBF2).copy(alpha = 0.97f), shape)
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(Jewel.violet.copy(alpha = if (isNight()) 0.16f else 0.10f), Color.Transparent)))
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(DaydanText.t(arabic, "دَيْدَن", "Daydan"), style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp),
                    fontWeight = FontWeight.Bold, color = goldInk(), modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
                val items = DaydanTab.entries.map { Triple(tabIcon(it), tabLabel(it, arabic), it) }
                items.forEachIndexed { i, (icon, label, tab) ->
                    MenuPill(icon, label, tab == current, i, reduced) { onSelect(tab) }
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color(DaydanPalette.gold).copy(alpha = 0.45f), Color.Transparent))))
                MenuPill(DaydanIcons.Settings, DaydanText.t(arabic, "الإعدادات", "Settings"), false, items.size, reduced, onSettings)
            }
        }
    }
}

@Composable
private fun MenuPill(icon: ImageVector, label: String, selected: Boolean, index: Int, reduced: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val press = remember { MutableInteractionSource() }
    val arrive = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (arrive.value < 1f) { kotlinx.coroutines.delay(40L * index + 60); arrive.animateTo(1f, tween(380, easing = EaseOutExpo)) } }
    val night = isNight()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .graphicsLayer { alpha = arrive.value; translationY = (1f - arrive.value) * 18.dp.toPx() }
            .pressScale(press, reduced)
            .clip(shape)
            .background(if (selected) Brush.linearGradient(Jewel.selected(night)) else Brush.linearGradient(listOf(Color.White.copy(alpha = if (night) 0.04f else 0.55f), Color.White.copy(alpha = if (night) 0.02f else 0.35f))), shape)
            .border(1.dp, if (selected) Color(DaydanPalette.gold).copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), shape)
            .clickable(press, ripple(color = goldInk()), role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) goldInk() else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
