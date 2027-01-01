package com.janreins.piso.util

import com.janreins.piso.data.models.RecurringRule
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Date maths for recurring schedules. Works on calendar days only, so it doesn't depend on the
 * time zone or the time of day.
 */
object RecurringSchedule {

    /**
     * The date after [day] for a schedule that repeats every [intervalCount] [frequency] units.
     * Monthly and yearly dates use [anchorDay], or the last day of a month that is too short,
     * so a schedule on the 31st falls on 30 April and goes back to 31 May.
     */
    fun nextDate(day: LocalDate, frequency: String, intervalCount: Int, anchorDay: Int): LocalDate {
        val step = intervalCount.coerceAtLeast(1).toLong()
        return when (frequency) {
            RecurringRule.DAILY -> day.plusDays(step)
            RecurringRule.WEEKLY -> day.plusWeeks(step)
            RecurringRule.YEARLY -> onAnchorDay(YearMonth.from(day).plusYears(step), anchorDay)
            else -> onAnchorDay(YearMonth.from(day).plusMonths(step), anchorDay)
        }
    }

    fun nextDate(rule: RecurringRule, day: LocalDate): LocalDate =
        nextDate(day, rule.frequency, rule.intervalCount, rule.anchorDay)

    /**
     * The date before [day] on the same schedule. Monthly and yearly dates use [anchorDay],
     * matching [nextDate], so 28 February on a 31st schedule goes back to 31 January.
     */
    fun previousDate(day: LocalDate, frequency: String, intervalCount: Int, anchorDay: Int): LocalDate {
        val step = intervalCount.coerceAtLeast(1).toLong()
        return when (frequency) {
            RecurringRule.DAILY -> day.minusDays(step)
            RecurringRule.WEEKLY -> day.minusWeeks(step)
            RecurringRule.YEARLY -> onAnchorDay(YearMonth.from(day).minusYears(step), anchorDay)
            else -> onAnchorDay(YearMonth.from(day).minusMonths(step), anchorDay)
        }
    }

    fun previousDate(rule: RecurringRule, day: LocalDate): LocalDate =
        previousDate(day, rule.frequency, rule.intervalCount, rule.anchorDay)

    private fun onAnchorDay(month: YearMonth, anchorDay: Int): LocalDate =
        month.atDay(anchorDay.coerceIn(1, month.lengthOfMonth()))

    /**
     * The dates of [rule] from its next due date up to and including [today], oldest first,
     * stopping at the end date. At most [limit] dates, so a schedule started long ago can't run
     * away.
     */
    fun dueDates(rule: RecurringRule, today: LocalDate, limit: Int = MAX_CATCH_UP): List<LocalDate> {
        val dates = mutableListOf<LocalDate>()
        var day = epochDayOrNull(rule.nextDueDay) ?: return emptyList()
        val end = rule.endDay?.let(::epochDayOrNull)
        if (rule.endDay != null && end == null) return emptyList()
        while (!day.isAfter(today) && (end == null || !day.isAfter(end)) && dates.size < limit) {
            dates.add(day)
            val next = nextDate(rule, day)
            if (!next.isAfter(day)) break
            day = next
        }
        return dates
    }

    /**
     * The most recent due dates of [rule] up to [today], oldest first, at most [limit].
     * A schedule far in the past records these and skips the older ones, so catch-up stays bounded.
     */
    fun recentDueDates(rule: RecurringRule, today: LocalDate, limit: Int = MAX_CATCH_UP): List<LocalDate> {
        val last = lastDueDate(rule, today) ?: return emptyList()
        val nextDue = epochDayOrNull(rule.nextDueDay) ?: return emptyList()
        val dates = ArrayDeque<LocalDate>()
        var day = last
        var guard = 0
        while (!day.isBefore(nextDue) && dates.size < limit && guard++ <= limit) {
            dates.addFirst(day)
            val prev = previousDate(rule, day)
            if (!prev.isBefore(day)) break
            day = prev
        }
        return dates.toList()
    }

    /** How many due dates sit before the first of [recorded], which catch-up skipped. */
    fun skippedDueCount(rule: RecurringRule, recorded: List<LocalDate>): Int {
        if (recorded.isEmpty()) return 0
        var day = epochDayOrNull(rule.nextDueDay) ?: return 0
        val first = recorded.first()
        var count = 0
        var guard = 0
        while (day.isBefore(first) && guard++ < 200_000) {
            count++
            val next = nextDate(rule, day)
            if (!next.isAfter(day)) break
            day = next
        }
        return count
    }

    /**
     * The next date to store after recording [lastRecorded] and skipping any older leftover
     * dates through [today].
     */
    fun nextDueAfterCatchUp(rule: RecurringRule, lastRecorded: LocalDate, today: LocalDate): Long {
        val after = nextDate(rule, lastRecorded)
        val end = rule.endDay?.let(::epochDayOrNull)
        if (end != null && after.isAfter(end)) return after.toEpochDay()
        val tomorrow = today.plusDays(1)
        return if (after.isAfter(today)) after.toEpochDay()
        else firstDateOnOrAfter(after, tomorrow, rule.frequency, rule.intervalCount, rule.anchorDay).toEpochDay()
    }

    private fun lastDueDate(rule: RecurringRule, today: LocalDate): LocalDate? {
        var day = epochDayOrNull(rule.nextDueDay) ?: return null
        val end = rule.endDay?.let(::epochDayOrNull)
        if (rule.endDay != null && end == null) return null
        val limit = if (end != null && end.isBefore(today)) end else today
        if (day.isAfter(limit)) return null
        day = jumpCloseTo(day, limit, rule)
        var guard = 0
        while (guard++ < 10_000) {
            val next = nextDate(rule, day)
            if (!next.isAfter(day) || next.isAfter(limit)) return day
            day = next
        }
        return day
    }

    /** Moves [day] close to [limit] so a far-past start doesn't walk every date. */
    private fun jumpCloseTo(day: LocalDate, limit: LocalDate, rule: RecurringRule): LocalDate {
        val step = rule.intervalCount.coerceAtLeast(1).toLong()
        val jumped = when (rule.frequency) {
            RecurringRule.DAILY -> {
                val n = ChronoUnit.DAYS.between(day, limit) / step
                if (n > 1) day.plusDays((n - 1) * step) else day
            }
            RecurringRule.WEEKLY -> {
                val n = ChronoUnit.WEEKS.between(day, limit) / step
                if (n > 1) day.plusWeeks((n - 1) * step) else day
            }
            else -> day
        }
        return if (jumped.isBefore(day) || jumped.isAfter(limit)) day else jumped
    }

    private fun epochDayOrNull(day: Long): LocalDate? = try {
        LocalDate.ofEpochDay(day)
    } catch (_: Exception) {
        null
    }

    /**
     * The first date of a schedule starting on [start] that is on or after [notBefore]. Used when
     * a schedule is edited, so dates that were already recorded or skipped aren't repeated.
     */
    fun firstDateOnOrAfter(
        start: LocalDate,
        notBefore: LocalDate,
        frequency: String,
        intervalCount: Int,
        anchorDay: Int
    ): LocalDate {
        var day = start
        var steps = 0
        while (day.isBefore(notBefore) && steps++ < 200_000) {
            val next = nextDate(day, frequency, intervalCount, anchorDay)
            if (!next.isAfter(day)) return notBefore
            day = next
        }
        return if (day.isBefore(notBefore)) notBefore else day
    }

    /** Plain words for how often a schedule repeats, e.g. "Monthly" or "Every 2 weeks". */
    fun describe(frequency: String, intervalCount: Int): String {
        val unit = when (frequency) {
            RecurringRule.DAILY -> "day"
            RecurringRule.WEEKLY -> "week"
            RecurringRule.YEARLY -> "year"
            else -> "month"
        }
        return if (intervalCount <= 1) {
            when (frequency) {
                RecurringRule.DAILY -> "Daily"
                RecurringRule.WEEKLY -> "Weekly"
                RecurringRule.YEARLY -> "Yearly"
                else -> "Monthly"
            }
        } else {
            "Every $intervalCount ${unit}s"
        }
    }

    /** A catch-up never records more than this many dates for one schedule at a time. */
    const val MAX_CATCH_UP = 400
}
