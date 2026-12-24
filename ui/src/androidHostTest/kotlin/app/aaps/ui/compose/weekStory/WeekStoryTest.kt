package app.aaps.ui.compose.weekStory

import app.aaps.core.data.model.GV
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.data.time.T
import app.aaps.ui.compose.overview.KOALA_CURVE_STEPS
import com.google.common.truth.Truth.assertThat
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Test

internal class WeekStoryTest {

    private val zone = TimeZone.of("Europe/Rome")

    // Sunday 6 December to Saturday 12 December 2026
    private val week = StoryWeek(from = time("2026-12-06T00:00"), to = time("2026-12-13T00:00"))

    private fun time(text: String): Long = LocalDateTime.parse(text).toInstant(zone).toEpochMilliseconds()

    private fun reading(timestamp: Long, value: Double) =
        GV(timestamp = timestamp, raw = value, value = value, trendArrow = TrendArrow.FLAT, noise = null, sourceSensor = SourceSensor.UNKNOWN)

    /** One reading every five minutes from [from] to [to]. */
    private fun readings(from: Long, to: Long, value: (Long) -> Double): List<GV> =
        (from until to step T.mins(5).msecs()).map { reading(it, value(it)) }

    private fun story(value: (Long) -> Double) = weekStory(readings(week.from, week.to, value), week, zone)!!

    private inline fun <reified M : WeekMoment> WeekStory.moment(): M? = moments.filterIsInstance<M>().singleOrNull()

    @Test
    fun `the week ends at the start of the last Sunday`() {
        assertThat(lastStoryWeek(time("2026-12-13T00:00"), zone)).isEqualTo(week)
        assertThat(lastStoryWeek(time("2026-12-13T21:00"), zone)).isEqualTo(week)
        assertThat(lastStoryWeek(time("2026-12-19T23:59"), zone)).isEqualTo(week)
        assertThat(lastStoryWeek(time("2026-12-12T23:59"), zone)).isEqualTo(weekBefore(week, zone))
    }

    @Test
    fun `a week with a clock change is still seven calendar days`() {
        val october = lastStoryWeek(time("2026-10-28T12:00"), zone)
        val november = lastStoryWeek(time("2026-11-01T12:00"), zone)

        assertThat(october.to).isEqualTo(time("2026-10-25T00:00"))
        assertThat(november).isEqualTo(StoryWeek(time("2026-10-25T00:00"), time("2026-11-01T00:00")))
        assertThat(november.to - november.from).isEqualTo(T.days(7).msecs() + T.hours(1).msecs())
        val story = weekStory(readings(november.from, november.to) { 120.0 }, november, zone)!!
        assertThat(story.measured).isWithin(0.001).of(1.0)
        assertThat(story.moment<WeekMoment.CalmNights>()).isEqualTo(WeekMoment.CalmNights(7, 7))
        assertThat(story.moment<WeekMoment.DaysWithoutLows>()).isEqualTo(WeekMoment.DaysWithoutLows(7, 7))
    }

    @Test
    fun `announced on Sunday and Monday only`() {
        assertThat(isStoryDay(time("2026-12-12T23:59"), zone)).isFalse()
        assertThat(isStoryDay(time("2026-12-13T00:00"), zone)).isTrue()
        assertThat(isStoryDay(time("2026-12-14T23:59"), zone)).isTrue()
        assertThat(isStoryDay(time("2026-12-15T00:00"), zone)).isFalse()
    }

    @Test
    fun `the limits of the range count as in range`() {
        val story = story { if (it < week.from + T.days(7).msecs() / 2) 70.3 else 180.0 }

        assertThat(story.shares.inRange).isEqualTo(1.0)
        assertThat(story.tone).isEqualTo(WeekTone.CALM)
    }

    @Test
    fun `finds the best day, the calm nights and the longest time in range`() {
        val wednesday = time("2026-12-09T00:00")
        // High every day from noon to 18, but not on Wednesday
        val story = story { time ->
            val hour = (time - week.from) / T.hours(1).msecs() % 24
            if (hour in 12..17 && time !in wednesday until wednesday + T.days(1).msecs()) 250.0 else 120.0
        }

        assertThat(story.shares.above).isWithin(0.001).of(6 * 6 / 168.0)
        assertThat(story.moment<WeekMoment.BestDay>()).isEqualTo(WeekMoment.BestDay(wednesday, 1.0))
        assertThat(story.moment<WeekMoment.CalmNights>()).isEqualTo(WeekMoment.CalmNights(7, 7))
        assertThat(story.moment<WeekMoment.LongestInRange>())
            .isEqualTo(WeekMoment.LongestInRange(time("2026-12-08T18:00"), time("2026-12-10T12:00")))
        assertThat(story.moment<WeekMoment.BestPartOfDay>()!!.part).isNotEqualTo(DayPart.AFTERNOON)
    }

    /** Lows raise no alarm here, but they must never be told as something good. */
    @Test
    fun `days with lows are not praised`() {
        // An hour below the range every night: 96 percent in range, and still not a good day
        val story = story { time -> if ((time - week.from) / T.hours(1).msecs() % 24 == 3L) 60.0 else 120.0 }

        assertThat(story.shares.inRange).isGreaterThan(0.9)
        assertThat(story.tone).isEqualTo(WeekTone.MIXED)
        assertThat(story.moment<WeekMoment.BestDay>()).isNull()
        assertThat(story.moment<WeekMoment.CalmNights>()).isNull()
        assertThat(story.moment<WeekMoment.DaysWithoutLows>()).isNull()
    }

    @Test
    fun `a gap in the readings ends the time in range`() {
        val gap = time("2026-12-09T10:00")
        val readings = readings(week.from, week.to) { 120.0 }.filter { it.timestamp !in gap until gap + T.hours(2).msecs() }

        val longest = weekStory(readings, week, zone)!!.moment<WeekMoment.LongestInRange>()!!

        assertThat(longest.start).isEqualTo(gap + T.hours(2).msecs())
        assertThat(longest.end).isEqualTo(week.to)
    }

    @Test
    fun `a hard week has no made up moments`() {
        val story = story { 260.0 }

        assertThat(story.tone).isEqualTo(WeekTone.HARD)
        assertThat(story.moments).containsExactly(WeekMoment.DaysWithoutLows(7, 7))
    }

    @Test
    fun `no story from too few readings`() {
        assertThat(weekStory(emptyList(), week, zone)).isNull()
        assertThat(weekStory(readings(week.from, week.from + T.days(3).msecs()) { 120.0 }, week, zone)).isNull()
        // Error codes and deleted readings are not readings
        assertThat(weekStory(readings(week.from, week.to) { 20.0 }, week, zone)).isNull()
        assertThat(weekStory(readings(week.from, week.to) { 120.0 }.onEach { it.isValid = false }, week, zone)).isNull()
    }

    @Test
    fun `days without enough readings are not counted`() {
        val story = weekStory(readings(week.from, week.from + T.days(5).msecs()) { 120.0 }, week, zone)!!

        assertThat(story.measured).isWithin(0.001).of(5 / 7.0)
        assertThat(story.moment<WeekMoment.CalmNights>()).isEqualTo(WeekMoment.CalmNights(5, 5))
        assertThat(story.curve.measured.last()).isFalse()
        assertThat(story.curve.mgdl).hasSize(KOALA_CURVE_STEPS + 1)
    }

    @Test
    fun `compares with the week before only when that one has readings`() {
        val before = weekBefore(week, zone)
        val now = readings(week.from, week.to) { 120.0 }

        assertThat(weekStory(now, week, zone)!!.previousInRange).isNull()
        assertThat(weekStory(now + readings(before.from, before.to) { 250.0 }, week, zone)!!.previousInRange).isEqualTo(0.0)
    }

    /** A sensor with a reading every minute must not weigh more than one with a reading every five. */
    @Test
    fun `time counts, not the number of readings`() {
        val half = week.from + (week.to - week.from) / 2
        val everyMinute = (week.from until half step T.mins(1).msecs()).map { reading(it, 250.0) }
        val story = weekStory(everyMinute + readings(half, week.to) { 120.0 }, week, zone)!!

        assertThat(story.shares.inRange).isWithin(0.001).of(0.5)
    }

    @Test
    fun `rounding hides neither a short low nor a missing part`() {
        assertThat(percentNumber(0.0)).isEqualTo("0")
        assertThat(percentNumber(0.002)).isEqualTo("<1")
        assertThat(percentNumber(0.714)).isEqualTo("71")
        assertThat(percentNumber(0.998)).isEqualTo("99")
        assertThat(percentNumber(1.0)).isEqualTo("100")
    }
}
