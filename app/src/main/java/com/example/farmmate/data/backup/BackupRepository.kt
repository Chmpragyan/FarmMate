package com.example.example.data.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.room.withTransaction
import com.example.farmmate.data.backup.BackupCodec
import com.example.farmmate.data.backup.BackupContents
import com.example.farmmate.data.backup.BackupException
import com.example.farmmate.data.local.FarmMateDatabase
import com.example.farmmate.data.prefs.AppPrefs
import com.example.farmmate.domain.Dates
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepository @Inject constructor(
    private val db: FarmMateDatabase,
    @ApplicationContext private val context: Context,
    private val prefs: AppPrefs,
) {

    /** One consistent copy of every table (including soft-deleted rows). */
    suspend fun snapshot(now: Long = System.currentTimeMillis()): BackupContents = db.withTransaction {
        BackupContents(
            exportedAt = now,
            farm = db.farmDao().getFarm(),
            customers = db.customerDao().getAllForBackup(),
            priceHistory = db.priceHistoryDao().getAllForBackup(),
            deliveries = db.deliveryDao().getAllForBackup(),
            payments = db.paymentDao().getAllForBackup(),
        )
    }

    /** Writes a backup to the file the user picked with the system file picker. */
    suspend fun writeTo(uri: Uri) {
        val bytes = BackupCodec.encode(snapshot()).toByteArray(Charsets.UTF_8)
        withContext(Dispatchers.IO) {
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw java.io.IOException("Could not open the backup file for writing")
            out.use { it.write(bytes) }
        }
        // Only after the file was fully written.
        prefs.markBackupDone()
    }

    /** Reads and fully validates a backup file. Nothing in the database is changed. */
    @RequiresApi(Build.VERSION_CODES.O)
    suspend fun read(uri: Uri): BackupContents {
        val text = withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw java.io.IOException("Could not open the backup file")
            input.use { String(readLimited(it), Charsets.UTF_8) }
        }
        return BackupCodec.decode(text)
    }

    /**
     * Replaces everything on this phone with [contents].
     * A copy of the current data is saved first (see [latestSafetyCopy]), and the replacement happens in a single
     * transaction, so a failure leaves the existing data untouched.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    suspend fun restore(contents: BackupContents) {
        withContext(Dispatchers.IO) { writeSafetyCopy(BackupCodec.encode(snapshot())) }
        db.withTransaction {
            // Children first, because of the foreign keys.
            db.deliveryDao().deleteAll()
            db.paymentDao().deleteAll()
            db.priceHistoryDao().deleteAll()
            db.customerDao().deleteAll()
            db.farmDao().deleteAll()
            db.syncQueueDao().deleteAll()

            contents.farm?.let { db.farmDao().upsert(it) }
            contents.customers.forEach { db.customerDao().upsert(it.copy(syncStatus = "PENDING")) }
            contents.priceHistory.forEach { db.priceHistoryDao().upsert(it.copy(syncStatus = "PENDING")) }
            contents.deliveries.forEach { db.deliveryDao().upsert(it.copy(syncStatus = "PENDING")) }
            contents.payments.forEach { db.paymentDao().upsert(it.copy(syncStatus = "PENDING")) }
        }
    }

    // ---------------------------------------------------------------- safety copy ("undo last restore")

    private fun safetyDir() = File(context.filesDir, "backups").apply { mkdirs() }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun writeSafetyCopy(json: String) {
        val stamp = LocalDateTime.now(Dates.zone).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        File(safetyDir(), "pre-restore-$stamp.json").writeText(json, Charsets.UTF_8)
        // Keep only the three most recent.
        safetyDir().listFiles()?.sortedByDescending { it.name }?.drop(3)?.forEach { it.delete() }
    }

    /** The data as it was just before the most recent restore, if there is one. */
    @RequiresApi(Build.VERSION_CODES.O)
    suspend fun latestSafetyCopy(): BackupContents? = withContext(Dispatchers.IO) {
        val file = safetyDir().listFiles()?.maxByOrNull { it.name } ?: return@withContext null
        try {
            BackupCodec.decode(file.readText(Charsets.UTF_8))
        } catch (e: BackupException) {
            null
        }
    }

    private fun readLimited(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_BACKUP_BYTES) throw BackupException(BackupException.Reason.INVALID)
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private companion object {
        /** A farm's records are a few hundred KB at most; anything near this size is not a FarmMate backup. */
        const val MAX_BACKUP_BYTES = 50 * 1024 * 1024
    }
}