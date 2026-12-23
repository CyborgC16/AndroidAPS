package app.aaps.implementation.alerts

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Finds a good time to change the pod when it expires at a bad one.
 *
 * Pure calculation on a clock and the usual hours of the user. It knows nothing about the pump.
 */
object PodChangePlanner {

    enum class Reason { NIGHT, OUT }

    /**
     * The hours when a pod change is not welcome. A range goes from its first hour up to, but not
     * including, its last hour, and it may pass midnight. Equal hours mean an empty range.
     *
     * @param outDays the days when the "out" range starts
     */
    data class UsualHours(
        val nightFrom: Int,
        val nightTo: Int,
        val outDays: Set<DayOfWeek>,
        val outFrom: Int,
        val outTo: Int
    )

    /**
     * @param remindAt when to tell the user
     * @param changeBy end of the last good time before the bad hours
     */
    data class Plan(val remindAt: Long, val changeBy: Long, val reason: Reason)

    /** The bad hours can start this long after the expiry and still count: there is no time left to change the pod. */
    private val TIME_TO_CHANGE = 1.hours

    /** A shorter gap, such as the hour between waking up and leaving, is not a good time for a change. */
    private val MIN_FREE_TIME = 2.hours

    /** How long before the end of the good time the user is told. */
    private val NOTICE = 3.hours

    /** Never ask for a change earlier than this before the expiry. That would waste too much of the pod. */
    private val MAX_EARLY = 36.hours

    /** All UTC offsets are a multiple of 15 minutes, so local hours always start on such a step. */
    private val STEP = 15.minutes.inWholeMilliseconds

    /** @return null when the expiry is at a good time, or when there is no good time before it */
    fun plan(expiresAt: Long, hours: UsualHours, zone: TimeZone): Plan? {
        val expiryStep = expiresAt - expiresAt.mod(STEP)
        val badStart = (expiryStep until expiresAt + TIME_TO_CHANGE.inWholeMilliseconds step STEP)
            .firstOrNull { reasonAt(it, hours, zone) != null } ?: return null
        val reason = reasonAt(badStart, hours, zone) ?: return null

        val earliest = expiryStep - MAX_EARLY.inWholeMilliseconds
        var freeEnd = badStart
        while (freeEnd > earliest) {
            // Go back over the bad hours, then over the free time before them
            while (freeEnd > earliest && reasonAt(freeEnd - STEP, hours, zone) != null) freeEnd -= STEP
            var freeStart = freeEnd
            while (freeStart > earliest && reasonAt(freeStart - STEP, hours, zone) == null) freeStart -= STEP
            if (freeEnd - freeStart >= MIN_FREE_TIME.inWholeMilliseconds)
                return Plan(remindAt = maxOf(freeStart, freeEnd - NOTICE.inWholeMilliseconds), changeBy = freeEnd, reason = reason)
            freeEnd = freeStart
        }
        return null
    }

    private fun reasonAt(time: Long, hours: UsualHours, zone: TimeZone): Reason? {
        val local = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone)
        return when {
            inRange(local.hour, hours.nightFrom, hours.nightTo) -> Reason.NIGHT
            isOut(local, hours)                                 -> Reason.OUT
            else                                                -> null
        }
    }

    private fun isOut(local: LocalDateTime, hours: UsualHours): Boolean {
        if (!inRange(local.hour, hours.outFrom, hours.outTo)) return false
        // After midnight, a range that passes midnight belongs to the day before
        val startedYesterday = hours.outFrom > hours.outTo && local.hour < hours.outTo
        val startDate = if (startedYesterday) local.date.minus(1, DateTimeUnit.DAY) else local.date
        return startDate.dayOfWeek in hours.outDays
    }

    private fun inRange(hour: Int, from: Int, to: Int): Boolean =
        if (from <= to) hour in from until to else hour >= from || hour < to
}
