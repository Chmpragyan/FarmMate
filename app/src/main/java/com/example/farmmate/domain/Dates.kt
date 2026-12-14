package com.example.farmmate.domain

import android.os.Build
import androidx.annotation.RequiresApi
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Business dates use the farm's local calendar (Nepal), stored as ISO yyyy-MM-dd. */
object Dates {
    @RequiresApi(Build.VERSION_CODES.O)
    val zone: ZoneId = ZoneId.of("Asia/Kathmandu")

    @RequiresApi(Build.VERSION_CODES.O)
    fun today(): LocalDate = LocalDate.now(zone)

    /** Morning before noon, otherwise evening. Used to pre-select the delivery period. */
    @RequiresApi(Build.VERSION_CODES.O)
    fun defaultPeriod(): String = if (LocalTime.now(zone).hour < 12) "MORNING" else "EVENING"
}