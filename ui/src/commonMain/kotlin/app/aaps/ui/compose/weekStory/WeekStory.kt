package app.aaps.ui.compose.weekStory

import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.GV
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.utils.MidnightTime
import app.aaps.ui.compose.overview.KOALA_CURVE_STEPS
import app.aaps.ui.compose.overview.KoalaCurve
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Seven whole days, from a Sunday to the next one. [to] is the midnight after the last day. */
internal data class StoryWeek(val from: Long, val to: Long) {

    /** Some moment of the last day, to show its date. */
    val lastDay: Long get() = to - 1
}

/** How the time was split between the ranges. The three shares add up to 1. */
internal data class RangeShares(val below: Double, val inRange: Double, val above: Double)

internal enum class WeekTone { CALM, MIXED, HARD }

/** Something that went well. Each one is a fact read from the glucose values, never advice. */
internal sealed interface WeekMoment {

    /** The day with the most time in range. */
    data class BestDay(val day: Long, val inRange: Double) : WeekMoment

    /** The longest time in range without a break. */
    data class LongestInRange(val start: Long, val end: Long) : WeekMoment

    /** Nights that were in range all the time in [NIGHT_HOURS]. */
    data class CalmNights(val nights: Int, val measured: Int) : WeekMoment

    data class DaysWithoutLows(val days: Int, val measured: Int) : WeekMoment

    data class BestPartOfDay(val part: DayPart, val inRange: Double) : WeekMoment
}

internal enum class DayPart(val hours: IntRange) {
    MORNING(6..11),
    AFTERNOON(12..17),
    EVENING(18..23)
}

/**
 * What the koala tells about one week.
 *
 * It only looks back at the glucose values. It knows nothing about insulin, and nothing reads it to
 * decide about therapy.
 *
 * @property measured Part of the week with readings, 0 to 1
 * @property previousInRange Share in range of the week before, or null when it has too few readings
 */
internal data class WeekStory(
    val week: StoryWeek,
    val shares: RangeShares,
    val measured: Double,
    val previousInRange: Double?,
    val tone: WeekTone,
    val moments: List<WeekMoment>,
    val curve: KoalaCurve
)

/** The last week that is over: it ends at the start of the last Sunday, which is today on a Sunday. */
internal fun lastStoryWeek(now: Long, zone: TimeZone): StoryWeek {
    val daysSinceSunday = dayNumber(now, zone) % DAYS
    return StoryWeek(
        from = MidnightTime.daysBack(now, daysSinceSunday + DAYS, zone),
        to = MidnightTime.daysBack(now, daysSinceSunday, zone)
    )
}

internal fun weekBefore(week: StoryWeek, zone: TimeZone): StoryWeek =
    StoryWeek(from = MidnightTime.daysBack(week.from, DAYS, zone), to = week.from)

/** The story is announced on Sunday, and on Monday for whoever missed it. */
internal fun isStoryDay(now: Long, zone: TimeZone): Boolean = dayNumber(now, zone) % DAYS <= 1L

private fun dayNumber(time: Long, zone: TimeZone): Long =
    Instant.fromEpochMilliseconds(time).toLocalDateTime(zone).dayOfWeek.isoDayNumber.toLong()

/**
 * Tells the story of [week], or null when more than half of the week has no readings.
 *
 * @param readings Readings of [week] and of the week before it, in any order
 */
internal fun weekStory(readings: List<GV>, week: StoryWeek, zone: TimeZone): WeekStory? {
    val pieces = pieces(readings, week)
    val measured = measuredPart(pieces, week.to - week.from)
    if (measured < ENOUGH_OF_WEEK) return null

    val before = weekBefore(week, zone)
    val piecesBefore = pieces(readings, before)
    val previous = if (measuredPart(piecesBefore, before.to - before.from) >= ENOUGH_OF_WEEK) shares(piecesBefore).inRange else null

    val shares = shares(pieces)
    return WeekStory(
        week = week,
        shares = shares,
        measured = measured,
        previousInRange = previous,
        tone = when {
            shares.inRange >= CALM_WEEK && shares.below < FEW_LOWS -> WeekTone.CALM
            shares.inRange >= MIXED_WEEK                           -> WeekTone.MIXED
            else                                                   -> WeekTone.HARD
        },
        moments = moments(pieces, week, zone),
        curve = weekCurve(pieces, week)
    )
}

private enum class Range { BELOW, IN_RANGE, ABOVE }

/** The time one reading stands for: until the next one, or [ALONE] when the next one is far away. */
private data class Piece(val start: Long, val end: Long, val mgdl: Double) {

    val length: Long get() = end - start

    // The same limits as the Statistics screen
    val range: Range = when {
        mgdl < LOW_MGDL  -> Range.BELOW
        mgdl > HIGH_MGDL -> Range.ABOVE
        else             -> Range.IN_RANGE
    }
}

private class Day(val start: Long, val end: Long, val pieces: List<Piece>)

private fun pieces(readings: List<GV>, week: StoryWeek): List<Piece> {
    val valid = readings
        .filter { it.isValid && it.value >= MIN_VALID_BG && it.timestamp >= week.from && it.timestamp < week.to }
        .distinctBy { it.timestamp }
        .sortedBy { it.timestamp }
    return valid.mapIndexed { index, reading ->
        val next = valid.getOrNull(index + 1)?.timestamp
        val end = if (next != null && next - reading.timestamp <= MAX_GAP) next else reading.timestamp + ALONE
        Piece(start = reading.timestamp, end = end.coerceAtMost(week.to), mgdl = reading.value)
    }
}

private fun measuredPart(pieces: List<Piece>, length: Long): Double = pieces.sumOf { it.length }.toDouble() / length

private fun shares(pieces: List<Piece>): RangeShares {
    val total = pieces.sumOf { it.length }.toDouble()
    fun share(range: Range) = pieces.filter { it.range == range }.sumOf { it.length } / total
    return RangeShares(below = share(Range.BELOW), inRange = share(Range.IN_RANGE), above = share(Range.ABOVE))
}

private fun moments(pieces: List<Piece>, week: StoryWeek, zone: TimeZone): List<WeekMoment> {
    // Whole calendar days, so a day with a clock change keeps its real length
    val starts = (0..DAYS).map { MidnightTime.daysBack(week.to, DAYS - it, zone) }
    val allDays = starts.zipWithNext { start, end -> Day(start, end, pieces.filter { it.start >= start && it.start < end }) }
    val days = allDays.filter { measuredPart(it.pieces, it.end - it.start) >= ENOUGH_OF_DAY }
    val nights = allDays.map { day -> day.pieces.filter { hour(it.start, zone) in NIGHT_HOURS } }
        .filter { measuredPart(it, T.hours(NIGHT_HOURS.count().toLong()).msecs()) >= ENOUGH_OF_DAY }

    return listOfNotNull(
        days.map { it.start to shares(it.pieces) }
            .filter { (_, shares) -> shares.isGood() }
            .maxByOrNull { (_, shares) -> shares.inRange }
            ?.let { (day, shares) -> WeekMoment.BestDay(day, shares.inRange) },
        nights.count { night -> night.all { it.range == Range.IN_RANGE } }
            .takeIf { it > 0 }
            ?.let { WeekMoment.CalmNights(it, nights.size) },
        longestInRange(pieces),
        bestPartOfDay(pieces, week, zone),
        days.count { day -> day.pieces.none { it.range == Range.BELOW } }
            .takeIf { it > 0 }
            ?.let { WeekMoment.DaysWithoutLows(it, days.size) }
    )
}

private fun longestInRange(pieces: List<Piece>): WeekMoment.LongestInRange? {
    var best: WeekMoment.LongestInRange? = null
    var start: Long? = null
    pieces.forEachIndexed { index, piece ->
        if (piece.range != Range.IN_RANGE) {
            start = null
            return@forEachIndexed
        }
        // A gap in the readings ends the time in range: nobody knows what happened there
        val from = start?.takeIf { pieces[index - 1].end == piece.start } ?: piece.start
        start = from
        val longest = best
        if (longest == null || piece.end - from > longest.end - longest.start) best = WeekMoment.LongestInRange(from, piece.end)
    }
    return best?.takeIf { it.end - it.start >= LONG_TIME }
}

private fun bestPartOfDay(pieces: List<Piece>, week: StoryWeek, zone: TimeZone): WeekMoment.BestPartOfDay? {
    val byHour = pieces.groupBy { hour(it.start, zone) }
    return DayPart.entries
        .associateWith { part -> part.hours.flatMap { byHour[it].orEmpty() } }
        .filter { (part, partPieces) -> measuredPart(partPieces, (week.to - week.from) * part.hours.count() / 24) >= ENOUGH_OF_WEEK }
        .mapValues { (_, partPieces) -> shares(partPieces) }
        .filterValues { it.isGood() }
        .maxByOrNull { (_, shares) -> shares.inRange }
        ?.let { (part, shares) -> WeekMoment.BestPartOfDay(part, shares.inRange) }
}

/** Much time in range counts as good only with few lows, so a day of lows is never praised. */
private fun RangeShares.isGood(): Boolean = inRange >= GOOD_TIME && below < FEW_LOWS

private fun hour(time: Long, zone: TimeZone): Int = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone).hour

/** The whole week as the branch the koala walks on: the average of each step, about seven hours long. */
private fun weekCurve(pieces: List<Piece>, week: StoryWeek): KoalaCurve {
    val steps = KOALA_CURVE_STEPS + 1
    val byStep = pieces.groupBy { ((it.start - week.from) * steps / (week.to - week.from)).toInt() }
    val averages = (0 until steps).map { step -> byStep[step]?.map { it.mgdl }?.average()?.toFloat() }
    // The hill stays flat over a step without readings, and has no line there
    var last = averages.firstNotNullOf { it }
    val heights = averages.map { average -> (average ?: last).also { last = it } }
    return KoalaCurve(mgdl = heights, measured = averages.map { it != null }, predictions = emptyList())
}

internal val NIGHT_HOURS = 0..5

private const val DAYS = 7L

private const val LOW_MGDL = Constants.STATS_RANGE_LOW_MMOL * Constants.MMOLL_TO_MGDL
private const val HIGH_MGDL = Constants.STATS_RANGE_HIGH_MMOL * Constants.MMOLL_TO_MGDL

/** Lower values are error codes of the sensor, as in the Statistics screen. */
private const val MIN_VALID_BG = 39.0

/** Readings further apart than this have a gap between them. */
private val MAX_GAP = T.mins(15).msecs()

/** The time a reading stands for when no other one follows soon. */
private val ALONE = T.mins(5).msecs()

private const val ENOUGH_OF_WEEK = 0.5
private const val ENOUGH_OF_DAY = 0.7

private const val CALM_WEEK = 0.7
private const val MIXED_WEEK = 0.5
private const val GOOD_TIME = 0.5
private const val FEW_LOWS = 0.04
private val LONG_TIME = T.hours(6).msecs()
