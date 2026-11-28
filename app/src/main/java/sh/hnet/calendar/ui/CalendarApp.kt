@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sh.hnet.calendar.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import sh.hnet.calendar.CalendarApplication
import sh.hnet.calendar.R
import sh.hnet.calendar.about.WhatsNew
import sh.hnet.calendar.ui.calendar.CalendarScreen
import sh.hnet.calendar.ui.calendar.SearchScreen
import sh.hnet.calendar.ui.calendars.CalendarsScreen
import sh.hnet.calendar.ui.calendars.LocalCalendarScreen
import sh.hnet.calendar.ui.components.CalendarAccess
import sh.hnet.calendar.ui.components.ContactsAccess
import sh.hnet.calendar.ui.components.ErrorDetails
import sh.hnet.calendar.ui.components.ErrorDetailsDialog
import sh.hnet.calendar.ui.event.EditorPartScreen
import sh.hnet.calendar.ui.event.EditorScreen
import sh.hnet.calendar.ui.importing.ImportScreen
import sh.hnet.calendar.ui.event.EventScreen
import sh.hnet.calendar.ui.settings.AboutScreen
import sh.hnet.calendar.ui.settings.AppLicenseScreen
import sh.hnet.calendar.ui.settings.BackupScreen
import sh.hnet.calendar.ui.settings.LanguageScreen
import sh.hnet.calendar.ui.settings.LicensesScreen
import sh.hnet.calendar.ui.settings.ResetScreen
import sh.hnet.calendar.ui.settings.SettingsRootScreen
import sh.hnet.calendar.ui.settings.WhatsNewScreen
import sh.hnet.calendar.data.EventDelete
import sh.hnet.calendar.reminders.ReminderNotifications
import sh.hnet.calendar.ui.components.NotificationAccess
import sh.hnet.calendar.ui.components.FORM_PAGE_SNACKBAR_LIFT
import sh.hnet.calendar.ui.components.LocalAvatarColors
import sh.hnet.calendar.ui.components.LocalFormPages
import sh.hnet.calendar.ui.components.LocalSnackbarLift
import sh.hnet.calendar.ui.settings.EventsSettingsScreen
import sh.hnet.calendar.ui.settings.RemindersSettingsScreen
import sh.hnet.calendar.ui.settings.ViewSettingsScreen
import sh.hnet.calendar.ui.welcome.AccessScreen
import sh.hnet.calendar.ui.welcome.ContactsScreen
import sh.hnet.calendar.ui.welcome.FoundScreen
import sh.hnet.calendar.ui.welcome.RemindersScreen

/**
 * The app's shell: one back stack with the calendar at its root; Settings and everything else
 * open over it as pages, with Back. On the first start the page asking for calendar access lies over it all.
 */
@Composable
fun CalendarApp(asked: Screen? = null, onOpened: () -> Unit = {}) {
    val context = LocalContext.current
    val stack = rememberNavBackStack(Screen.Calendar)
    val snackbars = remember { SnackbarHostState() }

    val appContext = context.applicationContext
    val app = appContext as CalendarApplication
    // A tapped reminder or widget, or a file handed over by another app: its page over the calendar, whatever was open;
    // the calendar itself (a widget's day) is the root
    LaunchedEffect(asked) {
        if (asked != null) {
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            if (asked != Screen.Calendar) stack.add(asked)
            onOpened()
        }
    }
    val messages = rememberCoroutineScope()
    val deleted = stringResource(R.string.msg_event_deleted)
    val undo = stringResource(R.string.button_undo)
    val saved = stringResource(R.string.msg_event_saved)
    var error by remember { mutableStateOf<ErrorDetails?>(null) }
    var welcome by rememberSaveable { mutableStateOf(!CalendarAccess.welcomeSeen(appContext) && !app.calendars.hasAccess()) }
    // The second first-run page (SPEC §15.1): once, also for who started before the app reminded of anything, unless notifications are on already
    // The last first-run page, "Calendars found" (SPEC §15.1): only in the run that began with the access page
    var showFound by rememberSaveable { mutableStateOf(!CalendarAccess.welcomeSeen(appContext) && !app.calendars.hasAccess()) }
    var askReminders by rememberSaveable { mutableStateOf(!NotificationAccess.pageSeen(appContext) && !ReminderNotifications.manager(appContext).areNotificationsEnabled()) }
    // The contacts page (the owner, 28 Nov 2026): once, also for who started before it existed, unless the access is there already
    var askContacts by rememberSaveable { mutableStateOf(!ContactsAccess.pageSeen(appContext) && !ContactsAccess.granted(appContext)) }
    val inWizard = welcome || askReminders || askContacts || showFound

    // After an update, once: "Updated to x.y.z" with What's new (as ComfyChair, Music, Clock and News). Only on the
    // main screen, after the first-run pages (the owner, 28 Nov 2026): over them it hid their button, and its action
    // opened What's new before the wizard was through; the notice stays due until then
    val updatedTo = stringResource(R.string.whats_new_updated_snackbar)
    val whatsNew = stringResource(R.string.whats_new_title)
    LaunchedEffect(inWizard) {
        if (inWizard) return@LaunchedEffect
        val version = WhatsNew.takeUpdateNotice(appContext) ?: return@LaunchedEffect
        if (snackbars.showSnackbar(updatedTo.format(version), actionLabel = whatsNew, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            stack.add(Screen.Settings)
            stack.add(Screen.SettingsAbout)
            stack.add(Screen.SettingsWhatsNew)
        }
    }
    val formPages = remember { mutableIntStateOf(0) }
    // A showing snackbar's height, which the calendar's FAB rises by (the owner, 28 Nov 2026: snackbars covered it)
    val density = LocalDensity.current
    var snackbarHeight by remember { mutableStateOf(0.dp) }
    val snackbarLift = if (snackbars.currentSnackbarData != null) snackbarHeight else 0.dp
    val formPageLift by animateDpAsState(if (formPages.intValue > 0) FORM_PAGE_SNACKBAR_LIFT else 0.dp, MaterialTheme.motionScheme.defaultSpatialSpec())

    // An event leaves every view at once; the provider hears of it when the snackbar has gone (SPEC §2.5)
    val deleteWithUndo: (EventDelete) -> Unit = { delete ->
        app.deletes.delete(delete)
        messages.launch {
            snackbars.currentSnackbarData?.dismiss()
            // Carried out elsewhere meanwhile (the app left the screen, another delete): Undo has nothing left to offer
            val watch = launch {
                app.deletes.waiting.first { it != delete }
                snackbars.currentSnackbarData?.dismiss()
            }
            val result = snackbars.showSnackbar(deleted, actionLabel = undo, duration = SnackbarDuration.Short)
            watch.cancel()
            if (app.deletes.waiting.value == delete) {
                if (result == SnackbarResult.ActionPerformed) app.deletes.undo() else app.deletes.commit()
            }
        }
    }

    val motion = MaterialTheme.motionScheme
    val spatial: FiniteAnimationSpec<IntOffset> = motion.defaultSpatialSpec()
    val effects: FiniteAnimationSpec<Float> = motion.defaultEffectsSpec()
    val fastEffects: FiniteAnimationSpec<Float> = motion.fastEffectsSpec()
    val shift = with(LocalDensity.current) { 30.dp.roundToPx() }

    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val open: (Screen) -> Unit = { stack.add(it) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        // Guests' letter avatars in many colors or the theme's (Settings › View), as Dialer's and Contacts'
        val avatarColors = remember { app.preferences.viewSettings }.collectAsStateWithLifecycle(null).value?.avatarColors ?: true
        CompositionLocalProvider(LocalFormPages provides formPages, LocalSnackbarLift provides snackbarLift, LocalAvatarColors provides avatarColors) {
        Box(Modifier.fillMaxSize()) {
            NavDisplay(
                backStack = stack,
                onBack = back,
                // Shared axis X between the calendar and the pages over it
                transitionSpec = {
                    (slideInHorizontally(spatial) { shift } + fadeIn(effects)) togetherWith
                        (slideOutHorizontally(spatial) { -shift } + fadeOut(fastEffects))
                },
                popTransitionSpec = {
                    (slideInHorizontally(spatial) { -shift } + fadeIn(effects)) togetherWith
                        (slideOutHorizontally(spatial) { shift } + fadeOut(fastEffects))
                },
                predictivePopTransitionSpec = {
                    (slideInHorizontally(spatial) { -shift } + fadeIn(effects)) togetherWith
                        (slideOutHorizontally(spatial) { shift } + fadeOut(fastEffects))
                },
                entryProvider = entryProvider<NavKey> {
                    entry<Screen.Calendar> {
                        CalendarScreen(
                            onOpenEvent = { open(Screen.Event(it.eventId, it.begin, it.end)) },
                            onNewEvent = { day, minute -> open(Screen.Editor(day = day, minute = minute, session = System.nanoTime())) },
                            onOpenSearch = { open(Screen.Search) },
                            onOpenCalendars = { open(Screen.Calendars) },
                            onOpenSettings = { open(Screen.Settings) },
                        )
                    }
                    entry<Screen.Import> { import ->
                        ImportScreen(import, snackbars, messages, onClose = { while (stack.lastOrNull() is Screen.Import) back() }, onOpenEvent = { open(it) }, onDelete = deleteWithUndo)
                    }
                    entry<Screen.Search> { SearchScreen(onBack = back, onOpenEvent = { open(Screen.Event(it.eventId, it.begin, it.end)) }) }
                    entry<Screen.Event> { event ->
                        EventScreen(
                            event.eventId, event.begin, event.end, snackbars,
                            onBack = back,
                            onEdit = { open(Screen.Editor(event.eventId, event.begin, event.end, session = System.nanoTime())) },
                            onDuplicate = { open(Screen.Editor(event.eventId, event.begin, event.end, copy = true, session = System.nanoTime())) },
                            onDelete = { delete ->
                                back()
                                deleteWithUndo(delete)
                            },
                        )
                    }
                    entry<Screen.Editor> { editor ->
                        EditorScreen(
                            editor, snackbars,
                            // Only from the form on top: a second tap while the page slides in doesn't stack another
                            onOpenPart = { part -> if (stack.lastOrNull() == editor) open(Screen.EditorPart(editor, part)) },
                            // Only the form on top: a second tap on Close or Save while it slides out must not take the page under it too (code review, 28 Nov 2026)
                            onClose = { if (stack.lastOrNull() == editor) back() },
                            onSaved = { edited ->
                                if (stack.lastOrNull() != editor) return@EditorScreen
                                back()
                                // The page of an event that was changed shows an occurrence that may be no more
                                if (edited) while (stack.lastOrNull() is Screen.Event) back()
                                messages.launch {
                                    snackbars.currentSnackbarData?.dismiss()
                                    snackbars.showSnackbar(saved, duration = SnackbarDuration.Short)
                                }
                            },
                            onShowError = { error = it },
                        )
                    }
                    entry<Screen.EditorPart> { part ->
                        // Only this page: a second tap on Done or a zone while it slides out must not close the form under it without asking
                        EditorPartScreen(part, onClose = { if (stack.lastOrNull() == part) back() })
                    }
                    entry<Screen.Settings> {
                        SettingsRootScreen(
                            onBack = back,
                            onOpenCalendars = { open(Screen.Calendars) },
                            onOpenView = { open(Screen.SettingsView) },
                            onOpenEvents = { open(Screen.SettingsEvents) },
                            onOpenReminders = { open(Screen.SettingsReminders) },
                            onOpenLanguage = { open(Screen.SettingsLanguage) },
                            onImport = { open(Screen.Import(it.toString(), System.nanoTime())) },
                            onOpenBackup = { open(Screen.SettingsBackup) },
                            onOpenReset = { open(Screen.SettingsReset) },
                            onOpenAbout = { open(Screen.SettingsAbout) },
                        )
                    }
                    entry<Screen.Calendars> { CalendarsScreen(onBack = back, onOpenLocal = { open(Screen.LocalCalendar(it)) }) }
                    entry<Screen.LocalCalendar> { local -> LocalCalendarScreen(local.id, snackbars, messages, onBack = back, onShowError = { error = it }) }
                    entry<Screen.SettingsView> { ViewSettingsScreen(onBack = back) }
                    entry<Screen.SettingsEvents> { EventsSettingsScreen(onBack = back) }
                    entry<Screen.SettingsReminders> { RemindersSettingsScreen(onBack = back) }
                    entry<Screen.SettingsLanguage> { LanguageScreen(onBack = back) }
                    entry<Screen.SettingsBackup> { BackupScreen(onBack = back, snackbars = snackbars, messageScope = messages) }
                    entry<Screen.SettingsReset> { ResetScreen(onBack = back) }
                    entry<Screen.SettingsAbout> {
                        AboutScreen(
                            onBack = back,
                            onOpenWhatsNew = { open(Screen.SettingsWhatsNew) },
                            onOpenLicense = { open(Screen.SettingsLicense) },
                            onOpenLicenses = { open(Screen.SettingsLicenses) },
                        )
                    }
                    entry<Screen.SettingsWhatsNew> { WhatsNewScreen(onBack = back) }
                    entry<Screen.SettingsLicense> { AppLicenseScreen(onBack = back) }
                    entry<Screen.SettingsLicenses> { LicensesScreen(onBack = back) }
                },
            )
            // The first start (SPEC §15.1): the page asking for access lies over the calendar until it is answered
            if (welcome) {
                AccessScreen(onAnswer = {
                    CalendarAccess.markWelcomeSeen(appContext)
                    welcome = false
                    // With access the reminders have something to read
                    app.reminders.request()
                })
            } else if (askReminders) {
                RemindersScreen(onAnswer = {
                    NotificationAccess.markPageSeen(appContext)
                    askReminders = false
                })
            } else if (askContacts) {
                ContactsScreen(onAnswer = {
                    ContactsAccess.markPageSeen(appContext)
                    askContacts = false
                })
            } else if (showFound) {
                // Without access there is nothing to list: the main screen says so
                if (app.calendars.hasAccess()) FoundScreen(snackbars, messages, onDone = { showFound = false }) else SideEffect { showFound = false }
            }
            error?.let { ErrorDetailsDialog(it, onDismiss = { error = null }) }
            // One host for every page, above the system's navigation area; on a form page above its button (the owner,
            // 28 Nov 2026: "Settings restored" lay over the wizard's Start, as Import's messages over Add to calendar)
            // An offset, not padding: the spatial spring overshoots below zero on its way down, which padding doesn't accept
            SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().offset { IntOffset(0, -formPageLift.coerceAtLeast(0.dp).roundToPx()) }) { data ->
                Snackbar(data, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.padding(horizontal = 12.dp).onSizeChanged { snackbarHeight = with(density) { it.height.toDp() } })
            }
        }
        }
    }
}
