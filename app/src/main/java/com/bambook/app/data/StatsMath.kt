package com.bambook.app.data

import java.time.LocalDate

/** Sums over daily times. Pure Kotlin, so it can be tested without Android. */
object StatsMath {
    /** Days in a row that met the goal, up to today. Today only adds to it: an unfinished day does not break the chain. */
    fun streak(byDay: Map<Long, Long>, goalMs: Long, today: Long): Int {
        var day = if ((byDay[today] ?: 0) >= goalMs) today else today - 1
        var n = 0
        while ((byDay[day] ?: 0) >= goalMs) { n++; day-- }
        return n
    }

    fun longestStreak(byDay: Map<Long, Long>, goalMs: Long): Int {
        var best = 0
        for (d in byDay.keys) if ((byDay[d] ?: 0) >= goalMs && (byDay[d - 1] ?: 0) < goalMs) {
            var n = 0
            while ((byDay[d + n] ?: 0) >= goalMs) n++
            best = maxOf(best, n)
        }
        return best
    }

    /** Reading and listening time of each month of a year. */
    fun months(all: List<DailyTime>, year: Int): List<Pair<Long, Long>> {
        val read = LongArray(12)
        val heard = LongArray(12)
        for (t in all) {
            val d = LocalDate.ofEpochDay(t.day)
            if (d.year == year) (if (t.kind == ReadingStats.READ) read else heard)[d.monthValue - 1] += t.ms
        }
        return List(12) { read[it] to heard[it] }
    }
}
