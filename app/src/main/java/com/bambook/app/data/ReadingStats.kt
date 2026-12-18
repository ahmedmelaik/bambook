package com.bambook.app.data

import java.time.LocalDate

/** Counts the minutes spent reading and listening, per day. */
class ReadingStats(private val dao: StatsDao) {
    fun observe() = dao.observe()

    suspend fun add(kind: String, ms: Long) {
        if (ms <= 0) return
        val day = LocalDate.now().toEpochDay()
        dao.open(day, kind)
        dao.plus(day, kind, ms)
    }

    companion object {
        const val READ = "read"
        const val LISTEN = "listen"
    }
}
