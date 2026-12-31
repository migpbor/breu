package dev.migpbor.breu.data.calendar

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Instances
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.data.DataResult
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** The source on top of a made up calendar provider. Its results arrive at once, on the main thread. */
@RunWith(AndroidJUnit4::class)
class CalendarSourceTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val calendars = FakeCalendars()
    private val source = CalendarSource(app, UiTestSources.dispatcher)
    private val originalZone = TimeZone.getDefault()
    private val collecting: CoroutineScope = UiTestSources.scope()
    private val seen = mutableListOf<DataResult<CalendarDays>>()

    @Before
    fun prepare() {
        phoneIn("America/Sao_Paulo")
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        calendars.install()
    }

    @After
    fun restore() {
        collecting.cancel()
        TimeZone.setDefault(originalZone)
    }

    private fun phoneIn(zone: String) = TimeZone.setDefault(TimeZone.getTimeZone(zone))

    private fun day(text: String) = LocalDate.parse(text)

    /** Collects until [restore], and gives what was seen so far in [seen]. */
    private fun collect(first: String = DECEMBER.first, last: String = DECEMBER.second) = collecting.launch {
        source.events(day(first), day(last)).collect(seen::add)
    }

    private fun read(first: String = DECEMBER.first, last: String = DECEMBER.second): DataResult<CalendarDays> {
        val results = mutableListOf<DataResult<CalendarDays>>()
        collecting.launch { results += source.events(day(first), day(last)).first() }
        shadowOf(Looper.getMainLooper()).idle()
        return results.single()
    }

    /** The titles of each day with events. */
    private fun titles(first: String = DECEMBER.first, last: String = DECEMBER.second): Map<String, List<String>> =
        titlesIn(read(first, last))

    private fun titlesIn(result: DataResult<CalendarDays>): Map<String, List<String>> {
        val events = (result as DataResult.Ok).value as CalendarDays.Events
        return events.byDay.map { (day, events) -> day.toString() to events.map { it.title } }.toMap()
    }

    private fun changeCalendars() {
        app.contentResolver.notifyChange(CalendarContract.CONTENT_URI, null)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun observers() = shadowOf(app.contentResolver).getContentObservers(CalendarContract.CONTENT_URI).size

    private fun receivers() =
        shadowOf(app).registeredReceivers.count { it.intentFilter.hasAction(Intent.ACTION_TIMEZONE_CHANGED) }

    @Test
    fun givesAnEventWithAllThatIsShownOfIt() {
        calendars.events = listOf(timed(7, "Dentista", "2026-12-28T09:30-03:00", "2026-12-28T10:30-03:00"))
        val event = CalendarEvent(
            eventId = 7,
            title = "Dentista",
            isAllDay = false,
            begin = millis("2026-12-28T12:30Z"),
            end = millis("2026-12-28T13:30Z"),
            firstDay = day("2026-12-28"),
            lastDay = day("2026-12-28"),
            color = CALENDAR_BLUE
        )
        assertEquals(DataResult.Ok(CalendarDays.Events(mapOf(day("2026-12-28") to listOf(event)))), read())
    }

    @Test
    fun aDayFollowsTheTimeZoneOfThePhone() {
        calendars.events = listOf(timed(1, "Call", "2026-12-10T23:30Z", "2026-12-10T23:45Z"))
        val days = listOf("Pacific/Honolulu", "America/Sao_Paulo", "UTC", "Asia/Tokyo", "Pacific/Kiritimati")
            .associateWith { zone ->
                phoneIn(zone)
                titles().keys.single()
            }
        assertEquals(
            mapOf(
                "Pacific/Honolulu" to "2026-12-10",
                "America/Sao_Paulo" to "2026-12-10",
                "UTC" to "2026-12-10",
                "Asia/Tokyo" to "2026-12-11",
                "Pacific/Kiritimati" to "2026-12-11"
            ),
            days
        )
    }

    /** Also on the first and the last day of the range, whose ends in UTC are not those of the phone. */
    @Test
    fun anAllDayEventStaysOnItsDayInEveryTimeZone() {
        calendars.events = listOf(
            allDay(1, "Before", "2026-11-28"),
            allDay(2, "First", "2026-11-29"),
            allDay(3, "Christmas", "2026-12-25"),
            allDay(4, "Last", "2027-01-02"),
            allDay(5, "After", "2027-01-03")
        )
        for (zone in listOf("Etc/GMT+12", "Pacific/Honolulu", "America/Sao_Paulo", "UTC", "Pacific/Kiritimati")) {
            phoneIn(zone)
            val expected = mapOf(
                "2026-11-29" to listOf("First"),
                "2026-12-25" to listOf("Christmas"),
                "2027-01-02" to listOf("Last")
            )
            assertEquals(zone, expected, titles())
        }
    }

    /** New York loses an hour on 8 March 2026 and gains one on 1 November 2026. */
    @Test
    fun aDayWhenTheClockChangesHasAllOfItsHours() {
        phoneIn("America/New_York")
        calendars.events = listOf(
            timed(1, "Before", "2026-03-07T23:00-05:00", "2026-03-07T23:59-05:00"),
            timed(2, "Early", "2026-03-08T00:00-05:00", "2026-03-08T01:00-05:00"),
            timed(3, "Late", "2026-03-08T23:30-04:00", "2026-03-09T00:00-04:00"),
            timed(4, "After", "2026-03-09T00:00-04:00", "2026-03-09T01:00-04:00"),
            allDay(5, "Holiday", "2026-03-08"),
            timed(6, "First 1:30", "2026-11-01T01:30-04:00", "2026-11-01T01:45-04:00"),
            timed(7, "Second 1:30", "2026-11-01T01:30-05:00", "2026-11-01T01:45-05:00"),
            timed(8, "Night", "2026-11-01T23:30-05:00", "2026-11-02T00:00-05:00")
        )
        assertEquals(
            mapOf("2026-03-08" to listOf("Holiday", "Early", "Late")),
            titles("2026-03-08", "2026-03-08")
        )
        assertEquals(
            mapOf("2026-11-01" to listOf("First 1:30", "Second 1:30", "Night")),
            titles("2026-11-01", "2026-11-01")
        )
        assertEquals(
            listOf(
                Instant.parse("2026-03-08T05:00:00Z") to Instant.parse("2026-03-09T04:00:00Z"),
                Instant.parse("2026-11-01T04:00:00Z") to Instant.parse("2026-11-02T05:00:00Z")
            ),
            calendars.ranges
        )
    }

    /** Midnight itself is skipped in São Paulo on 4 November 2018, so that day starts at 1:00. */
    @Test
    fun aDayCanStartAfterMidnight() {
        calendars.events = listOf(
            timed(1, "Saturday", "2018-11-03T23:00-03:00", "2018-11-04T01:00-02:00"),
            timed(2, "Sunday", "2018-11-04T01:00-02:00", "2018-11-04T02:00-02:00")
        )
        assertEquals(
            mapOf("2018-11-03" to listOf("Saturday"), "2018-11-04" to listOf("Sunday")),
            titles("2018-11-03", "2018-11-04")
        )
    }

    @Test
    fun aRepeatedEventIsOnEachDayThatAndroidGives() {
        calendars.events = listOf("08", "01", "15").map { day ->
            timed(4, "Class", "2026-12-${day}T19:00-03:00", "2026-12-${day}T20:00-03:00")
        }
        val result = (read() as DataResult.Ok).value as CalendarDays.Events
        assertEquals(listOf("2026-12-01", "2026-12-08", "2026-12-15").map(::day), result.byDay.keys.toList())
        assertEquals(setOf(4L), result.byDay.values.flatten().map { it.eventId }.toSet())
        assertEquals(millis("2026-12-08T19:00-03:00"), result.on(day("2026-12-08")).single().begin)
        assertEquals(emptyList<CalendarEvent>(), result.on(day("2026-12-02")))
    }

    @Test
    fun anEventPastMidnightIsOnBothDaysAndOneThatEndsAtMidnightIsNot() {
        calendars.events = listOf(
            timed(1, "Party", "2026-12-18T22:00-03:00", "2026-12-19T02:00-03:00"),
            timed(2, "Film", "2026-12-21T22:00-03:00", "2026-12-22T00:00-03:00"),
            timed(3, "Midnight", "2026-12-24T00:00-03:00", "2026-12-24T00:00-03:00")
        )
        assertEquals(
            mapOf(
                "2026-12-18" to listOf("Party"),
                "2026-12-19" to listOf("Party"),
                "2026-12-21" to listOf("Film"),
                "2026-12-24" to listOf("Midnight")
            ),
            titles()
        )
    }

    @Test
    fun anEventOfSeveralDaysIsOnEachOfThemInsideTheRange() {
        calendars.events = listOf(
            timed(1, "Trip", "2026-12-07T15:00-03:00", "2026-12-09T11:00-03:00"),
            allDay(2, "Holidays", "2026-12-08", "2027-02-10"),
            allDay(3, "Course", "2026-11-01", "2026-12-07"),
            // The provider gives these two because they only touch the range.
            timed(4, "Ends before", "2026-12-06T23:00-03:00", "2026-12-07T00:00-03:00"),
            timed(5, "Starts after", "2026-12-11T00:00-03:00", "2026-12-11T01:00-03:00")
        )
        assertEquals(
            mapOf(
                "2026-12-07" to listOf("Course", "Trip"),
                "2026-12-08" to listOf("Holidays", "Trip"),
                "2026-12-09" to listOf("Holidays", "Trip"),
                "2026-12-10" to listOf("Holidays")
            ),
            titles("2026-12-07", "2026-12-10")
        )
    }

    @Test
    fun hiddenCancelledAndDeclinedEventsAreLeftOut() {
        val answer = Instances.SELF_ATTENDEE_STATUS
        calendars.events = listOf(
            allDay(1, "Hidden", "2026-12-01", other = arrayOf(Instances.VISIBLE to 0)),
            allDay(2, "Cancelled", "2026-12-01", other = arrayOf(Instances.STATUS to Instances.STATUS_CANCELED)),
            allDay(3, "Declined", "2026-12-01", other = arrayOf(answer to Attendees.ATTENDEE_STATUS_DECLINED)),
            allDay(4, "Tentative", "2026-12-01", other = arrayOf(Instances.STATUS to Instances.STATUS_TENTATIVE)),
            allDay(5, "Not answered", "2026-12-01", other = arrayOf(answer to Attendees.ATTENDEE_STATUS_INVITED)),
            allDay(6, "Nothing known", "2026-12-01", other = arrayOf(Instances.STATUS to null, answer to null))
        )
        assertEquals(mapOf("2026-12-01" to listOf("Tentative", "Not answered", "Nothing known")), titles())
    }

    @Test
    fun anEventHasItsOwnColorOrElseTheOneOfItsCalendar() {
        val red = 0xFFD50000.toInt()
        calendars.events = listOf(
            allDay(1, "Own", "2026-12-01", other = arrayOf(Instances.EVENT_COLOR to red)),
            allDay(2, "Calendar", "2026-12-01"),
            allDay(3, "Without opacity", "2026-12-01", other = arrayOf(Instances.EVENT_COLOR to 0x00D50000)),
            allDay(4, "Black", "2026-12-01", other = arrayOf(Instances.EVENT_COLOR to 0))
        )
        val events = (read() as DataResult.Ok).value as CalendarDays.Events
        assertEquals(
            listOf(red, CALENDAR_BLUE, red, 0xFF000000.toInt()),
            events.on(day("2026-12-01")).map { it.color }
        )
    }

    @Test
    fun anEventWithoutATitleHasAnEmptyOne() {
        calendars.events = listOf(timed(1, null, "2026-12-28T09:30-03:00", "2026-12-28T10:30-03:00"))
        assertEquals(mapOf("2026-12-28" to listOf("")), titles())
    }

    /** May 2026 starts on a Friday and has 31 days, so with weeks from Sunday it takes six rows. */
    @Test
    fun aMonthOfSixRowsTakesOneQuery() {
        calendars.events = (0L until 42).map { allDay(it, "Day $it", day("2026-04-26").plusDays(it).toString()) }
        assertEquals(42, titles("2026-04-26", "2026-06-06").size)
        assertEquals(1, calendars.queries.size)
        assertEquals(
            listOf(Instant.parse("2026-04-26T03:00:00Z") to Instant.parse("2026-06-07T03:00:00Z")),
            calendars.ranges
        )
    }

    @Test
    fun withoutThePermissionNothingIsReadUntilItIsGiven() {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
        val before = receivers()
        collect()
        assertEquals(listOf(DataResult.Ok(CalendarDays.NotAllowed)), seen)
        assertEquals(0, calendars.queries.size)
        assertEquals(0, observers())
        assertEquals(before, receivers())

        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        assertEquals(DataResult.Ok(CalendarDays.Events(emptyMap())), read())
    }

    @Test
    fun aPhoneWithoutAVisibleCalendarIsMissing() {
        calendars.calendars = emptyList()
        assertEquals(DataResult.Missing, read())
        calendars.calendars = listOf(false, false)
        assertEquals(DataResult.Missing, read())
        calendars.calendars = listOf(false, true)
        assertEquals(DataResult.Ok(CalendarDays.Events(emptyMap())), read())
    }

    /** Nobody to ask. Android then refuses the listener too. */
    @Test
    fun aPhoneThatKeepsNoCalendarsIsMissing() {
        ShadowContentResolver.reset()
        collect()
        assertEquals(listOf(DataResult.Missing), seen)
    }

    @Test
    fun aCalendarThatFailsIsInvalidAndIsReadAgainOnTheNextChange() {
        calendars.events = listOf(allDay(1, "Christmas", "2026-12-25"))
        calendars.onQuery = { throw IllegalStateException("The database is damaged") }
        collect()
        assertEquals(listOf(DataResult.Invalid), seen)

        calendars.onQuery = {}
        changeCalendars()
        assertEquals(mapOf("2026-12-25" to listOf("Christmas")), titlesIn(seen.last()))

        calendars.isSilent = true
        changeCalendars()
        assertEquals(DataResult.Invalid, seen.last())
        assertEquals(3, seen.size)
    }

    /** No events, and then the question whether there is a calendar fails. */
    @Test
    fun calendarsThatCannotBeListedAreInvalid() {
        calendars.onQuery = { check(it != CalendarContract.Calendars.CONTENT_URI) }
        assertEquals(DataResult.Invalid, read())
    }

    @Test
    fun aChangeInTheCalendarsReadsAgain() {
        collect()
        calendars.events = listOf(allDay(1, "Christmas", "2026-12-25"))
        changeCalendars()
        assertEquals(DataResult.Ok(CalendarDays.Events(emptyMap())), seen.first())
        assertEquals(mapOf("2026-12-25" to listOf("Christmas")), titlesIn(seen.last()))
        assertEquals(2, seen.size)

        // The same answer again is no news.
        changeCalendars()
        assertEquals(2, seen.size)
    }

    /** The message has the new time zone before the app knows it. */
    @Test
    fun aNewTimeZoneMovesTheEventsToTheirNewDay() {
        calendars.events = listOf(timed(1, "Call", "2026-12-10T23:30Z", "2026-12-10T23:45Z"))
        collect()
        app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED).putExtra("time-zone", "Asia/Tokyo"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(setOf("2026-12-10"), setOf("2026-12-11")), seen.map { titlesIn(it).keys })
    }

    /** As a module shows it. */
    @Test
    fun nothingIsReadAndNothingListensWhileBreuIsNotOnScreen() {
        val before = receivers()
        val shown = LastKnown(source.events(day(DECEMBER.first), day(DECEMBER.second)))
        assertEquals(0, observers())
        assertEquals(0, calendars.queries.size)

        compose.setContent { shown.value() }
        compose.waitForIdle()
        assertEquals(1, observers())
        assertEquals(before + 1, receivers())
        assertEquals(1, calendars.ranges.size)

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, observers())
        assertEquals(before, receivers())
        calendars.events = listOf(allDay(1, "Christmas", "2026-12-25"))
        changeCalendars()
        app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED).putExtra("time-zone", "Asia/Tokyo"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, calendars.ranges.size)

        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(1, observers())
        assertEquals(2, calendars.ranges.size)
        assertTrue("2026-12-25" in titlesIn(checkNotNull(shown.last)))
    }

    /** Which one of an event that repeats is only in the times. */
    @Test
    fun anEventIsOpenedInTheCalendarApp() {
        calendars.events = listOf(timed(7, "Class", "2026-12-10T10:00-03:00", "2026-12-10T11:00-03:00"))
        val event = ((read() as DataResult.Ok).value as CalendarDays.Events).on(day("2026-12-10")).single()
        assertEquals(DataResult.Ok(Unit), source.open(event))
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("content://com.android.calendar/events/7", intent.dataString)
        assertEquals(event.begin, intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals(event.end, intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0))

        shadowOf(app).checkActivities(true)
        assertEquals("No app opens it", DataResult.Missing, source.open(event))
    }

    /** Only the start: how long it is, and saving it, is for the calendar app. */
    @Test
    fun aNewEventIsAskedOfTheCalendarApp() {
        val begin = millis("2026-12-31T09:00-03:00")
        assertEquals(DataResult.Ok(Unit), source.create(begin))
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_INSERT, intent.action)
        assertEquals("content://com.android.calendar/events", intent.dataString)
        assertEquals(setOf(CalendarContract.EXTRA_EVENT_BEGIN_TIME), intent.extras?.keySet())
        assertEquals(begin, intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals(
            "Never the one of another day that was left open",
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
            intent.flags
        )

        shadowOf(app).checkActivities(true)
        assertEquals("No app makes it", DataResult.Missing, source.create(begin))
    }

    private companion object {
        /** December 2026 with the days that complete its rows, in weeks from Sunday. */
        val DECEMBER = "2026-11-29" to "2027-01-02"
    }
}
