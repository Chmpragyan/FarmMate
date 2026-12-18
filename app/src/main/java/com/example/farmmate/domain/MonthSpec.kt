package com.example.farmmate.domain

import android.os.Build
import androidx.annotation.RequiresApi
import java.time.LocalDate

enum class CalendarMode { AD, BS }

/**
 * One calendar month in either the Gregorian (AD) or Bikram Sambat (BS) calendar.
 * Used to choose the period of a customer statement. Records are always stored in Gregorian
 * dates, so a BS month is converted to the Gregorian date range it covers.
 */
data class MonthSpec(val mode: CalendarMode, val year: Int, val month: Int) {

    fun plusMonths(n: Int): MonthSpec {
        val index = year * 12 + (month - 1) + n
        return copy(year = Math.floorDiv(index, 12), month = Math.floorMod(index, 12) + 1)
    }

    /** First and last Gregorian day of this month, or null if the month is outside the supported range. */
    @RequiresApi(Build.VERSION_CODES.O)
    fun range(): Pair<LocalDate, LocalDate>? {
        if (month !in 1..12) return null
        return when (mode) {
            CalendarMode.AD -> {
                if (year !in 1..9999) return null
                val start = LocalDate.of(year, month, 1)
                start to start.withDayOfMonth(start.lengthOfMonth())
            }
            CalendarMode.BS -> {
                val days = BsCalendar.daysInMonth(year, month) ?: return null
                val start = BsCalendar.toAd(BsDate(year, month, 1)) ?: return null
                val end = BsCalendar.toAd(BsDate(year, month, days)) ?: return null
                start to end
            }
        }
    }

    companion object {
        /** The month of [mode] that contains [date], or null if [date] is outside the supported BS range. */
        @RequiresApi(Build.VERSION_CODES.O)
        fun containing(mode: CalendarMode, date: LocalDate): MonthSpec? = when (mode) {
            CalendarMode.AD -> MonthSpec(CalendarMode.AD, date.year, date.monthValue)
            CalendarMode.BS -> BsCalendar.fromAd(date)?.let { MonthSpec(CalendarMode.BS, it.year, it.month) }
        }
    }
}