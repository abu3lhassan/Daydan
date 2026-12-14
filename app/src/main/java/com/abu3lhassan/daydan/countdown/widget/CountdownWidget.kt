package com.abu3lhassan.daydan.countdown.widget

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.R
import com.abu3lhassan.daydan.countdown.CountdownMath
import com.abu3lhassan.daydan.countdown.UpcomingCountdown
import com.abu3lhassan.daydan.data.DaydanStore
import com.abu3lhassan.daydan.reminders.DaydanRuntime
import com.abu3lhassan.daydan.settings.DaydanPrefs
import com.abu3lhassan.daydan.today.TodayData
import com.abu3lhassan.daydan.ui.theme.daydanDarkScheme
import com.abu3lhassan.daydan.ui.theme.daydanLightScheme
import java.time.LocalDate

/** Home-screen widget: one countdown per widget, chosen once in [CountdownWidgetConfigure]. */
class CountdownWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        render(context, manager, id) // resized: older launchers need the layout picked again
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = DaydanPrefs(context).device.edit()
        ids.forEach { edit.remove("widget_$it") }
        edit.apply()
    }

    companion object {
        fun upcoming(context: Context): List<UpcomingCountdown> {
            val data = DaydanStore.load(context)
            val engine = DaydanRuntime.engine(data)
            val today = LocalDate.now()
            return CountdownMath.upcoming(data.countdowns, TodayData.starredCountdowns(context), today, DaydanRuntime.effective(context), engine)
        }

        fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val arabic = DaydanRuntime.arabic(context)
            val countdownId = DaydanPrefs(context).device.getString("widget_$id", null)
            val item = countdownId?.let { cid -> upcoming(context).firstOrNull { it.id == cid } }
            val hideTitle = DaydanPrefs(context).hideDetailsLocked
            fun build(layout: Int) = RemoteViews(context.packageName, layout).also { fill(context, it, item, arabic, hideTitle, id) }
            val views = if (Build.VERSION.SDK_INT >= 31) {
                // the launcher picks the layout that fits as the person resizes the widget
                RemoteViews(mapOf(
                    SizeF(40f, 40f) to build(R.layout.widget_countdown_small),
                    SizeF(150f, 40f) to build(R.layout.widget_countdown_row),
                    SizeF(110f, 130f) to build(R.layout.widget_countdown),
                ))
            } else {
                val o = manager.getAppWidgetOptions(id)
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                build(layoutFor(w, h))
            }
            manager.updateAppWidget(id, views)
        }

        /** Older launchers: pick the layout from the widget's size in dp. */
        fun layoutFor(widthDp: Int, heightDp: Int): Int = when {
            widthDp >= 110 && heightDp >= 130 -> R.layout.widget_countdown
            widthDp >= 150 -> R.layout.widget_countdown_row
            else -> R.layout.widget_countdown_small
        }

        private fun fill(context: Context, views: RemoteViews, item: UpcomingCountdown?, arabic: Boolean, hideTitle: Boolean, widgetId: Int) {
            // follow the app's language, not the phone's: Arabic lays out right to left
            views.setInt(R.id.widget_root, "setLayoutDirection", if (arabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)
            if (item == null) {
                views.setTextViewText(R.id.widget_days, "—")
                views.setTextViewText(R.id.widget_unit, if (arabic) "اختر" else "Choose")
                views.setTextViewText(R.id.widget_title, if (arabic) "اختر عدًّا تنازليًّا" else "Choose a countdown")
            } else {
                val today = item.daysLeft == 0L
                views.setTextViewText(R.id.widget_days, if (today) (if (arabic) "اليوم" else "Today") else formatNumber(item.daysLeft, arabic))
                views.setTextViewText(R.id.widget_unit, if (today) "" else dayUnit(item.daysLeft, arabic))
                // with "hide details while locked" the title is left out (the widget shows on the lock screen)
                views.setTextViewText(R.id.widget_title, if (hideTitle) "" else item.title)
            }
            if (item == null) {
                // nothing to show (passed or deleted): a tap lets the person choose again
                val pick = Intent(context, CountdownWidgetConfigure::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .setData(android.net.Uri.parse("daydan://widget/$widgetId"))
                views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, widgetId, pick, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            } else context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 7003, it, PendingIntent.FLAG_IMMUTABLE))
            }
        }

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            manager.getAppWidgetIds(ComponentName(context, CountdownWidget::class.java)).forEach { render(context, manager, it) }
        }
    }
}

fun formatNumber(n: Long, arabic: Boolean): String =
    n.toString() // the app shows Latin digits in Arabic too (ar-u-nu-latn)

fun dayUnit(n: Long, arabic: Boolean): String = when {
    !arabic -> if (n == 1L) "day left" else "days left"
    n == 1L -> "يوم"
    n == 2L -> "يومان"
    n in 3..10 -> "أيام"
    else -> "يومًا"
}

/** Picks the countdown a new widget shows. */
class CountdownWidgetConfigure : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val arabic = DaydanRuntime.arabic(this)
        val dark = getSharedPreferences("daydan_settings", MODE_PRIVATE).getBoolean("darkMode", true)
        val items = CountdownWidget.upcoming(this)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                MaterialTheme(colorScheme = if (dark) daydanDarkScheme() else daydanLightScheme(), shapes = com.abu3lhassan.daydan.ui.theme.DaydanShapes, typography = com.abu3lhassan.daydan.ui.theme.DaydanTypography) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(if (arabic) "اختر العدّ التنازلي" else "Choose a countdown", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            if (items.isEmpty()) {
                                Text(
                                    if (arabic) "لا يوجد عدّ تنازلي بعد. أضفه من تبويب العدّ التنازلي في دَيْدَن." else "No countdowns yet. Add one in Daydan's Countdowns tab.",
                                    Modifier.padding(top = 16.dp)
                                )
                            }
                            LazyColumn {
                                items(items, key = { it.id }) { c ->
                                    Text(
                                        "${c.title} · ${formatNumber(c.daysLeft, arabic)} ${dayUnit(c.daysLeft, arabic)}",
                                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { pick(widgetId, c.id) }.padding(vertical = 16.dp)
                                    )
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun pick(widgetId: Int, countdownId: String) {
        DaydanPrefs(this).device.edit().putString("widget_$widgetId", countdownId).commit()
        CountdownWidget.render(this, AppWidgetManager.getInstance(this), widgetId)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}
