package com.example.farmmate.data.prefs

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Small device-only settings that are not farm records (so they are not part of backups). */
@Singleton
class AppPrefs @Inject constructor(@ApplicationContext context: Context) {

    private val prefs = context.getSharedPreferences("farmmate_prefs", Context.MODE_PRIVATE)

    private val _lastBackupAt = MutableStateFlow(prefs.getLong(KEY_LAST_BACKUP, 0L).takeIf { it > 0L })

    /** Epoch millis of the last successful backup file written from this phone, or null if never. */
    val lastBackupAt: StateFlow<Long?> = _lastBackupAt.asStateFlow()

    fun markBackupDone(now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_BACKUP, now).apply()
        _lastBackupAt.value = now
    }

    private companion object {
        const val KEY_LAST_BACKUP = "last_backup_at"
    }
}