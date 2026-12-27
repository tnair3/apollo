package com.tejasnair.apollo.data.local.files

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.local.database.MusicDatabase
import com.tejasnair.apollo.data.repository.SongRepository
import kotlinx.coroutines.CancellationException

class UploadWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_URI = "upload_uri"
        const val KEY_INDEX = "upload_index"
        const val KEY_TOTAL = "upload_total"
        private const val KEY_ADDED = "upload_added"
        private const val KEY_DUPLICATES = "upload_duplicates"
        private const val KEY_FAILED = "upload_failed"
        const val CHANNEL_ID = "upload_channel"
        const val NOTIFICATION_ID_PROGRESS = 201
        const val NOTIFICATION_ID_DONE = 202
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @RequiresApi(Build.VERSION_CODES.Q)
    override suspend fun doWork(): Result {
        val index = inputData.getInt(KEY_INDEX, 0)
        val total = inputData.getInt(KEY_TOTAL, 1)

        val result = try {
            showProgress(index, total)
            importFile()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("UploadWorker", "Worker failed at index $index", e)
            ImportResult.Failed(ImportFailure.UNKNOWN)
        }

        // Each file is its own job, and what one gives out is added to what the next is given
        val counts = ImportCounts(
            added = inputData.getInt(KEY_ADDED, 0),
            duplicates = inputData.getInt(KEY_DUPLICATES, 0),
            failed = inputData.getInt(KEY_FAILED, 0)
        ) + result

        if (index == total - 1) {
            cancelProgressNotification()
            showDoneNotification(counts)
        }

        // A file that wasn't added still counts as finished, or the ones after it would never start
        return Result.success(
            workDataOf(
                KEY_ADDED to counts.added,
                KEY_DUPLICATES to counts.duplicates,
                KEY_FAILED to counts.failed
            )
        )
    }

    // Android can refuse this while the app is in the background. The file is still worth importing without it
    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun showProgress(index: Int, total: Int) {
        try {
            setForeground(buildForegroundInfo(index, total))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.w("UploadWorker", "Could not show progress", e)
        }
    }

    private suspend fun importFile(): ImportResult {
        val uri = inputData.getString(KEY_URI)?.toUri() ?: return ImportResult.Failed(ImportFailure.NO_ACCESS)
        val songRepository = SongRepository(MusicDatabase.getDatabase(context).songDao(), context)
        return MediaScanner(context, songRepository).importFile(uri).also { releasePermission(uri) }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun buildForegroundInfo(completed: Int, total: Int): ForegroundInfo {
        createChannel()
        val percent = if (total > 0) ((completed.toFloat() / total) * 100).toInt() else 0
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Importing songs")
            .setContentText("$percent%  ·  $completed of $total")
            .setSmallIcon(R.drawable.nav_upload)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total, completed, false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return ForegroundInfo(
            NOTIFICATION_ID_PROGRESS,
            notification,
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun cancelProgressNotification() {
        notificationManager.cancel(NOTIFICATION_ID_PROGRESS)
    }

    private fun showDoneNotification(counts: ImportCounts) {
        createChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Import complete")
            .setContentText(counts.summary())
            .setSmallIcon(R.drawable.nav_upload)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        notificationManager.notify(NOTIFICATION_ID_DONE, notification)
    }

    private fun releasePermission(uri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {}
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Song imports",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Shows progress while importing songs" }
        notificationManager.createNotificationChannel(channel)
    }
}
