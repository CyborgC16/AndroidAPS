package app.aaps.implementation.alerts

import app.aaps.implementation.alerts.PodChangePlanner.Plan
import app.aaps.implementation.alerts.PodChangePlanner.Reason
import app.aaps.implementation.alerts.PodChangePlanner.UsualHours
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 2026-01-05 is a Monday, so the day of the month minus 4 is the day of the week. */
class PodChangePlannerTest {

    private val zone = TimeZone.of("Europe/Rome")
    private val workDays = DayOfWeek.entries.toSet() - DayOfWeek.SATURDAY - DayOfWeek.SUNDAY
    private val nightOnly = UsualHours(nightFrom = 22, nightTo = 7, outDays = emptySet(), outFrom = 8, outTo = 18)
    private val nightAndWork = nightOnly.copy(outDays = workDays)

    private fun at(day: Int, hour: Int, minute: Int = 0, month: Int = 1): Long =
        LocalDateTime(2026, month, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun plan(expiresAt: Long, hours: UsualHours) = PodChangePlanner.plan(expiresAt, hours, zone)

    @Test
    fun an_expiry_in_the_day_needs_no_reminder() = assertNull(plan(at(6, 14), nightOnly))

    @Test
    fun an_expiry_at_night_is_told_in_the_evening_before() =
        assertEquals(Plan(at(5, 19), at(5, 22), Reason.NIGHT), plan(at(6, 3, 10), nightOnly))

    /** 21:30 leaves only half an hour before the night. */
    @Test
    fun an_expiry_just_before_the_night_counts_as_night() =
        assertEquals(Plan(at(5, 19), at(5, 22), Reason.NIGHT), plan(at(5, 21, 30), nightOnly))

    @Test
    fun an_expiry_more_than_an_hour_before_the_night_needs_no_reminder() = assertNull(plan(at(5, 20, 50), nightOnly))

    @Test
    fun an_expiry_when_the_night_is_over_needs_no_reminder() = assertNull(plan(at(6, 7), nightOnly))

    /** The hour between the night and work is too short, so the good time is the evening before. */
    @Test
    fun an_expiry_at_work_is_told_in_the_evening_before() =
        assertEquals(Plan(at(5, 19), at(5, 22), Reason.OUT), plan(at(6, 14), nightAndWork))

    @Test
    fun a_day_off_is_not_a_day_out() = assertNull(plan(at(10, 14), nightAndWork))

    /** From 07:00 to 09:00 there is less time than the usual notice, so the reminder comes when the night ends. */
    @Test
    fun a_short_free_time_is_used_from_its_start() =
        assertEquals(Plan(at(6, 7), at(6, 9), Reason.OUT), plan(at(6, 12), nightAndWork.copy(outFrom = 9)))

    /** Out from 20:00 to 04:00 on Friday: Saturday at 02:00 still belongs to Friday, Sunday at 02:00 does not. */
    @Test
    fun hours_out_past_midnight_belong_to_the_day_they_start() {
        val friday = UsualHours(nightFrom = 0, nightTo = 0, outDays = setOf(DayOfWeek.FRIDAY), outFrom = 20, outTo = 4)
        assertEquals(Plan(at(9, 17), at(9, 20), Reason.OUT), plan(at(10, 2), friday))
        assertNull(plan(at(11, 2), friday))
    }

    @Test
    fun no_good_time_means_no_reminder() =
        assertNull(plan(at(6, 3), UsualHours(nightFrom = 20, nightTo = 8, outDays = DayOfWeek.entries.toSet(), outFrom = 8, outTo = 20)))

    @Test
    fun equal_hours_mean_no_night() = assertNull(plan(at(6, 3), nightOnly.copy(nightFrom = 7)))

    /** The clock goes forward on 2026-03-29 at 02:00. The times stay right on the clock of the user. */
    @Test
    fun the_night_of_a_clock_change_keeps_the_local_hours() =
        assertEquals(Plan(at(28, 19, month = 3), at(28, 22, month = 3), Reason.NIGHT), plan(at(29, 5, month = 3), nightOnly))
}
