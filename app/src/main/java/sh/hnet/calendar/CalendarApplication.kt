package sh.hnet.calendar

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import sh.hnet.calendar.backup.BackupManager
import sh.hnet.calendar.data.CalendarChoiceStore
import sh.hnet.calendar.data.CalendarSource
import sh.hnet.calendar.data.DeleteQueue
import sh.hnet.calendar.data.EventWriter
import sh.hnet.calendar.data.GuestContacts
import sh.hnet.calendar.data.LocalCalendars
import sh.hnet.calendar.model.CalendarView
import sh.hnet.calendar.reminders.ReminderNotifications
import sh.hnet.calendar.reminders.ReminderScheduler

/** The Julian [day] the main screen is asked to show, in [view]. */
data class GoTo(val day: Int, val view: CalendarView = CalendarView.DAY)

class CalendarApplication : Application() {
    /** Work that outlives a screen; lives as long as the process. */
    val appScope = CoroutineScope(SupervisorJob())

    val preferences: Preferences by lazy { Preferences(this) }

    /** The system's calendar provider. */
    val calendars: CalendarSource by lazy { CalendarSource(this) }

    /** Everything the app writes to the provider. */
    val writer: EventWriter by lazy { EventWriter(this) }

    /** Events' guests among the phone's contacts, with the contacts permission. */
    val guestContacts: GuestContacts by lazy { GuestContacts(this) }

    /** Deletes waiting for their Undo snackbar to go. */
    val deletes: DeleteQueue by lazy { DeleteQueue(appScope, writer) }

    /** Creating, renaming and deleting the calendars that live only on the phone. */
    val localCalendars: LocalCalendars by lazy { LocalCalendars(this) }

    /** The user's color and visibility per calendar. */
    val calendarChoices: CalendarChoiceStore by lazy { CalendarChoiceStore(this) }

    /** Backup and restore of the settings and the calendars' colors. */
    val backup: BackupManager by lazy { BackupManager(this, getSharedPreferences("stamps", MODE_PRIVATE)) }

    /** A day the main screen is asked to show – in Day after an import of several events (SPEC §13.9), or where a widget's tap points; taken once. */
    val goTo = MutableStateFlow<GoTo?>(null)

    /** Works out and posts the reminders of events. */
    val reminders: ReminderScheduler by lazy { ReminderScheduler(this) }

    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.ensureChannel(this)
        // Every start of the process, whatever started it, leaves the next reminder set
        reminders.request()
    }
}
