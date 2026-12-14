package com.example.farmmate.domain

import android.os.Build
import androidx.annotation.RequiresApi
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A Bikram Sambat date. [month] is 1 (Baisakh) to 12 (Chaitra). */
data class BsDate(val year: Int, val month: Int, val day: Int)

/**
 * Converts between Gregorian (AD) and Bikram Sambat (BS).
 *
 * Records are always stored and synced as Gregorian ISO dates. BS is for display and entry only,
 * so a conversion problem can never corrupt stored data. Outside the supported range the
 * functions return null and the UI simply shows the Gregorian date alone.
 */
object BsCalendar {
    val FIRST_YEAR: Int = BsCalendarData.FIRST_YEAR
    val LAST_YEAR: Int = BsCalendarData.LAST_YEAR

    /** 1 Baisakh 1970 BS. */
    @RequiresApi(Build.VERSION_CODES.O)
    private val EPOCH_AD: LocalDate = LocalDate.of(1913, 4, 13)

    private val monthDays: Array<IntArray> = Array(BsCalendarData.ENCODED.size) { i ->
        val row = BsCalendarData.ENCODED[i]
        require(row.length == 12) { "BS data row ${FIRST_YEAR + i} must have 12 months" }
        IntArray(12) { m -> row[m] - '0' + 29 }
    }

    /** Days from [EPOCH_AD] to 1 Baisakh of each year; the last entry is the total span. */
    private val yearOffsets: IntArray = IntArray(monthDays.size + 1).also { offsets ->
        for (i in monthDays.indices) offsets[i + 1] = offsets[i] + monthDays[i].sum()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    val lastSupportedAd: LocalDate = EPOCH_AD.plusDays((yearOffsets.last() - 1).toLong())

    fun daysInMonth(year: Int, month: Int): Int? {
        if (year !in FIRST_YEAR..LAST_YEAR || month !in 1..12) return null
        return monthDays[year - FIRST_YEAR][month - 1]
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun fromAd(date: LocalDate): BsDate? {
        var offset = ChronoUnit.DAYS.between(EPOCH_AD, date)
        if (offset < 0 || offset >= yearOffsets.last()) return null
        var yearIndex = 0
        while (offset >= monthDays[yearIndex].sum()) {
            offset -= monthDays[yearIndex].sum()
            yearIndex++
        }
        var month = 0
        while (offset >= monthDays[yearIndex][month]) {
            offset -= monthDays[yearIndex][month]
            month++
        }
        return BsDate(FIRST_YEAR + yearIndex, month + 1, offset.toInt() + 1)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun toAd(bs: BsDate): LocalDate? {
        val dim = daysInMonth(bs.year, bs.month) ?: return null
        if (bs.day !in 1..dim) return null
        val yearIndex = bs.year - FIRST_YEAR
        var offset = yearOffsets[yearIndex]
        for (m in 0 until bs.month - 1) offset += monthDays[yearIndex][m]
        offset += bs.day - 1
        return EPOCH_AD.plusDays(offset.toLong())
    }
}
