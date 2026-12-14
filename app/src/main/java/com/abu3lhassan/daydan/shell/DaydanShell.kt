package com.abu3lhassan.daydan.shell

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CalendarContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FloatingActionButton
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.abu3lhassan.daydan.ui.DaydanBackdrop
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import com.abu3lhassan.daydan.ui.isNight
import com.abu3lhassan.daydan.ui.theme.DaydanPalette
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.abu3lhassan.daydan.calendar.CalendarScreen
import com.abu3lhassan.daydan.gcal.GoogleCalendar
import com.abu3lhassan.daydan.calendar.FirstLaunch
import com.abu3lhassan.daydan.calendar.CalendarSegment
import com.abu3lhassan.daydan.countdown.CountdownScreen
import com.abu3lhassan.daydan.data.DaydanData
import com.abu3lhassan.daydan.events.ShareEvent
import com.abu3lhassan.daydan.notes.NotesScreen
import com.abu3lhassan.daydan.reminders.DaydanRuntime
import com.abu3lhassan.daydan.settings.AboutScreen
import com.abu3lhassan.daydan.settings.AutoBackup
import com.abu3lhassan.daydan.settings.DaydanPrefs
import com.abu3lhassan.daydan.settings.MonthStartsScreen
import com.abu3lhassan.daydan.settings.SettingsActions
import com.abu3lhassan.daydan.settings.SettingsScreen
import com.abu3lhassan.daydan.today.ExternalItem
import com.abu3lhassan.daydan.today.TodayScreen
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.motion.Motion
import com.abu3lhassan.daydan.ui.motion.MotionToken
import com.abu3lhassan.daydan.ui.motion.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

private val NavSaver = Saver<TabNavState, String>({ it.encode() }, { TabNavState.decode(it) })

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ABOUT = "about"
private const val ROUTE_MONTHS = "monthStarts"

/** Open editor sheet: "<kind>:<id>" or "<kind>:" for a new one. */
private fun editorKey(kind: QuickKind, id: String? = null) = kind.name + ":" + (id ?: "")

@Composable
fun DaydanShell(
    arabic: Boolean,
    darkMode: Boolean,
    relockAfterBackground: Boolean,
    lastExportAt: Long,
    state: DaydanState,
    /** places or invitations exist: not a fresh install, so no welcome */
    hasOtherData: Boolean,
    invitations: List<ShareEvent>,
    gcal: GoogleCalendar,
    externalFor: (LocalDate, LocalDate) -> List<ExternalItem>,
    message: String,
    settingsActions: SettingsActions,
    onNewInvitation: () -> Unit,
    onOpenInvitation: (String) -> Unit,
    /** the dock's + on the Places tab: a new place, or a new invitation on the Invitations segment */
    onPlacesAdd: () -> Unit,
    placesContent: @Composable (LazyListState) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val snackbar = remember { SnackbarHostState() }
    var nav by rememberSaveable(stateSaver = NavSaver) { mutableStateOf(TabNavState()) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var quickAdd by rememberSaveable { mutableStateOf(false) }
    var calendarSegment by rememberSaveable { mutableStateOf(CalendarSegment.Month) }
    val holder = rememberSaveableStateHolder()
    val lists = DaydanTab.entries.associateWith { rememberLazyListState() }

    // the Hijri date turns at maghrib and midnight while the app is open
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { DaydanRuntime.rearmIfNewInstall(context.applicationContext) }
        while (true) {
            val now = LocalDateTime.now()
            delay(ChronoUnit.MILLIS.between(now, now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)).coerceAtLeast(1_000))
            state.now = LocalDateTime.now()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) { state.now = LocalDateTime.now(); state.reload() }
            // Google calendars are watched only while the app is in front
            if (event == Lifecycle.Event.ON_START) gcal.start()
            if (event == Lifecycle.Event.ON_STOP) gcal.stop()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(message) {
        if (message.isNotBlank() && nav.current != DaydanTab.Places) snackbar.showSnackbar(message, duration = SnackbarDuration.Long)
    }

    val pickBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) { AutoBackup.setFile(context, uri); state.dismissBackupCard() }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotificationsOnce() {
        val prefs = DaydanPrefs(context)
        if (Build.VERSION.SDK_INT >= 33 && !prefs.notificationsAsked &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            prefs.notificationsAsked = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun deleted(before: DaydanData) {
        editor = null
        scope.launch {
            val r = snackbar.showSnackbar(DaydanText.t(arabic, "حُذف", "Deleted"), DaydanText.t(arabic, "تراجع", "Undo"), duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) state.undo(before)
        }
    }

    fun saved(ok: Boolean) {
        editor = null
        if (!ok) scope.launch {
            snackbar.showSnackbar(DaydanText.t(arabic, "تعذّر الحفظ: البيانات المحفوظة محمية الآن.", "Could not save: your saved data is protected right now."))
        }
    }

    /** A task's reminder opens the task (its title and time are edited there). */
    fun openReminder(id: String) {
        val task = state.data.reminders.firstOrNull { it.id == id }?.linkedTaskId
        val note = state.data.notes.firstOrNull { it.reminderId == id }?.id
        editor = when {
            task != null && state.data.tasks.any { it.id == task } -> editorKey(QuickKind.Task, task)
            note != null -> editorKey(QuickKind.Note, note)
            else -> editorKey(QuickKind.Reminder, id)
        }
    }

    fun openExternal(id: Long) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id))) }
    }

    fun selectTab(tab: DaydanTab) {
        if (tab == nav.current) scope.launch { lists.getValue(tab).animateScrollToItem(0) }
        nav = nav.select(tab)
    }

    BackHandler(enabled = nav.back() != null) { nav.back()?.let { nav = it } }

    // fresh install: welcome first; any data at all (Android's own restore included) skips it
    val prefs = remember { DaydanPrefs(context) }
    var welcomeDone by remember { mutableStateOf(prefs.welcomeDone) }
    val fresh = !hasOtherData && state.itemCount == 0 && state.data.monthStarts.isEmpty()
    LaunchedEffect(fresh) { if (!fresh && !welcomeDone) { prefs.welcomeDone = true; welcomeDone = true } }
    if (!welcomeDone && fresh) {
        // first screens sit on the same ground as the app, with themed text colour
        com.abu3lhassan.daydan.ui.DaydanBackdrop(null, Modifier.fillMaxSize()) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                WelcomeScreen(arabic, message, onRestore = settingsActions.onRestore, onNewUser = { prefs.welcomeDone = true; welcomeDone = true })
            }
        }
        return
    }
    if (FirstLaunch.needed(state.engine, state.effective)) {
        com.abu3lhassan.daydan.ui.DaydanBackdrop(null, Modifier.fillMaxSize()) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                FirstLaunchScreen(arabic, state) {}
            }
        }
        return
    }

    val route = nav.top
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val shellContext = androidx.compose.ui.platform.LocalContext.current
    val backdrop = remember { com.abu3lhassan.daydan.ui.BackdropPhoto(shellContext) }
    LaunchedEffect(backdrop) { backdrop.load() }
    DaydanBackdrop(backdrop.image, Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (route != null) Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.back()?.let { nav = it } }, modifier = Modifier.semantics { contentDescription = DaydanText.t(arabic, "رجوع", "Back") }) {
                    Icon(DaydanIcons.Back, contentDescription = null)
                }
                Text(
                    when (route) {
                        ROUTE_ABOUT -> DaydanText.t(arabic, "عن دَيْدَن", "About Daydan")
                        ROUTE_MONTHS -> DaydanText.t(arabic, "بدايات الشهور", "Month starts")
                        else -> DaydanText.t(arabic, "الإعدادات", "Settings")
                    },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() }
                )
            }
        },
        bottomBar = {
            if (route == null) MenuDock(arabic, nav.current, showAdd = nav.current != DaydanTab.Prayer, reduced = reduced,
                onMenu = { menuOpen = true }, onAdd = { if (nav.current == DaydanTab.Places) onPlacesAdd() else quickAdd = true })
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = nav.current.name + "/" + (route ?: ""),
                transitionSpec = { fadeIn(Motion.spec(MotionToken.Medium, reduced)) togetherWith fadeOut(Motion.spec(MotionToken.Exit, reduced)) },
                label = "tabs"
            ) { key ->
                holder.SaveableStateProvider(key) {
                    val tab = DaydanTab.valueOf(key.substringBefore('/'))
                    when (key.substringAfter('/').ifEmpty { null }) {
                        ROUTE_SETTINGS -> SettingsScreen(arabic, darkMode, relockAfterBackground, lastExportAt, state, gcal, backdrop,
                            SettingsActions(
                                settingsActions.onExport, settingsActions.onRestore, settingsActions.onChangePin, settingsActions.onCategories,
                                settingsActions.onLock, settingsActions.onToggleArabic, settingsActions.onToggleDark, settingsActions.onToggleRelock,
                                onAbout = { nav = nav.push(ROUTE_ABOUT) }, onMonthStarts = { nav = nav.push(ROUTE_MONTHS) },
                            ))
                        ROUTE_ABOUT -> AboutScreen(arabic)
                        ROUTE_MONTHS -> MonthStartsScreen(arabic, state)
                        else -> Column(Modifier.fillMaxSize()) {
                            if (!state.writable) Text(
                                DaydanText.t(arabic, "تعذّرت قراءة بعض بياناتك المحفوظة، فتوقّف الحفظ لحمايتها.", "Some saved data could not be read, so saving is paused to protect it."),
                                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error
                            )
                            if (tab != DaydanTab.Today) com.abu3lhassan.daydan.ui.ScreenTitle(tabLabel(tab, arabic))
                            when (tab) {
                                DaydanTab.Today -> TodayScreen(
                                    arabic, state, invitations, externalFor(state.today, state.today), lists.getValue(tab),
                                    showBackupCard = !state.backupCardDismissed && state.itemCount >= 5 && AutoBackup.uri(context) == null,
                                    onSettings = { nav = nav.push(ROUTE_SETTINGS) },
                                    onOpenCountdowns = { selectTab(DaydanTab.Countdowns) },
                                    onOpenPrayer = { selectTab(DaydanTab.Prayer) },
                                    onOpenTask = { editor = editorKey(QuickKind.Task, it) },
                                    onOpenReminder = ::openReminder,
                                    onOpenNote = { editor = editorKey(QuickKind.Note, it) },
                                    onOpenInvitation = { nav = nav.select(DaydanTab.Places); onOpenInvitation(it) },
                                    onOpenExternal = ::openExternal,
                                    onPickBackupFile = { pickBackupFile.launch("daydan-backup.daydan") },
                                    onSetCity = { nav = nav.push(ROUTE_SETTINGS) },
                                )
                                DaydanTab.Prayer -> com.abu3lhassan.daydan.prayer.PrayerScreen(arabic, state, lists.getValue(tab))
                                DaydanTab.Calendar -> CalendarScreen(
                                    arabic, state, calendarSegment, { calendarSegment = it }, invitations, externalFor, lists.getValue(tab),
                                    onOpenTask = { editor = editorKey(QuickKind.Task, it) },
                                    onOpenReminder = ::openReminder,
                                    onOpenInvitation = { nav = nav.select(DaydanTab.Places); onOpenInvitation(it) },
                                    onOpenExternal = ::openExternal,
                                )
                                DaydanTab.Countdowns -> CountdownScreen(arabic, state, lists.getValue(tab)) { editor = editorKey(QuickKind.Countdown, it) }
                                DaydanTab.Notes -> NotesScreen(arabic, state, lists.getValue(tab)) { editor = editorKey(QuickKind.Note, it) }
                                DaydanTab.Places -> placesContent(lists.getValue(tab))
                            }
                        }
                    }
                }
            }
        }
    }
    MenuPopup(menuOpen && route == null, arabic, nav.current, reduced,
        onSelect = { menuOpen = false; selectTab(it) },
        onSettings = { menuOpen = false; nav = nav.push(ROUTE_SETTINGS) },
        onDismiss = { menuOpen = false })
    }

    if (quickAdd) QuickAddSheet(arabic, onPick = { kind ->
        quickAdd = false
        if (kind == QuickKind.Invitation) { nav = nav.select(DaydanTab.Places); onNewInvitation() } else editor = editorKey(kind)
    }, onDismiss = { quickAdd = false })

    editor?.let { key ->
        val kind = QuickKind.valueOf(key.substringBefore(':'))
        val id = key.substringAfter(':').ifEmpty { null }
        val data = state.data
        val close = { editor = null }
        when (kind) {
            QuickKind.Task -> {
                val task = data.tasks.firstOrNull { it.id == id }
                TaskEditor(arabic, task, data.reminders.firstOrNull { it.id == task?.reminderId }, state::newId,
                    onSave = { t, r -> state.saveTask(t, r); if (r != null) askNotificationsOnce(); saved(state.writable) },
                    onDelete = task?.let { { deleted(state.deleteTask(it.id)) } }, onDismiss = close)
            }
            QuickKind.Reminder -> {
                val r = data.reminders.firstOrNull { it.id == id }
                ReminderEditor(arabic, r, state.today, state::newId,
                    onSave = { state.saveReminder(it); askNotificationsOnce(); saved(state.writable) },
                    onDelete = r?.let { { deleted(state.deleteReminder(it.id)) } }, onDismiss = close)
            }
            QuickKind.Note -> {
                val n = data.notes.firstOrNull { it.id == id }
                NoteEditor(arabic, n, data.reminders.firstOrNull { it.id == n?.reminderId }, state::newId,
                    onSave = { note, r -> state.saveNote(note, r); if (r != null) askNotificationsOnce(); saved(state.writable) },
                    onDelete = n?.let { { deleted(state.deleteNote(it.id)) } }, onDismiss = close)
            }
            QuickKind.Countdown -> {
                val c = data.countdowns.firstOrNull { it.id == id }
                CountdownEditor(arabic, c, state.today, state::newId, onSave = { state.saveCountdown(it); saved(state.writable) },
                    onDelete = c?.let { { deleted(state.deleteCountdown(it.id)) } }, onDismiss = close)
            }
            QuickKind.Invitation -> editor = null
        }
    }
}
