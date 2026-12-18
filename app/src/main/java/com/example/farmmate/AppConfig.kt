package com.example.farmmate


/** Switches that change what the app shows. */
object AppConfig {
    /**
     * Server synchronisation is not built yet, so the "pending sync" labels and the sync counter are hidden.
     * Changes are still queued in the database, ready for when the backend exists.
     * Set to true when the sync worker and backend are in place.
     */
    const val SYNC_ENABLED = false

    /** The dashboard asks for a backup when the last one is at least this many days old. */
    const val BACKUP_REMINDER_DAYS = 7
}