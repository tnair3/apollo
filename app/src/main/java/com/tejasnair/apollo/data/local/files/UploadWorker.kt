package com.tejasnair.apollo.data.local.files

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tejasnair.apollo.MainActivity
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.local.database.MusicDatabase
import com.tejasnair.apollo.data.repository.SongRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class UploadWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        /** What a notification asks for when it is tapped. */
        const val ACTION_OPEN_UPLOADS = "com.tejasnair.apollo.OPEN_UPLOADS"

        /** Asks Android 17 for the simple icon, as it shows the app icon otherwise. Older versions ignore it. */
        private const val PREFER_SMALL_ICON = "android.app.preferSmallIcon"

        private const val WORK_NAME = "upload"
        const val CHANNEL_ID = "upload_channel"
        const val NOTIFICATION_ID_PROGRESS = 201
        const val NOTIFICATION_ID_DONE = 202

        /**
         * Goes through the files that are waiting. [policy] is what to do if a worker is already running.
         * Appending starts another after it, for files that were added just as it was finishing.
         */
        fun start(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, policy, OneTimeWorkRequestBuilder<UploadWorker>().build())
        }

        /** Takes away the notification of a finished upload, once its results have been seen. */
        fun hideResults(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_DONE)
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @RequiresApi(Build.VERSION_CODES.Q)
    override suspend fun doWork(): Result {
        val store = UploadStore.get(context)
        store.working.withLock { importAll(store) }
        return Result.success()
    }

    /** Goes through the files until there are none left, starting from wherever the upload got to. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun importAll(store: UploadStore) {
        var next = store.next() ?: return
        val scanner = MediaScanner(context, SongRepository(MusicDatabase.getDatabase(context).songDao(), context))
        scanner.deleteLeftovers()

        while (true) {
            val batch = store.batch.value
            showProgress(batch.done, batch.files.size)

            // A file that has been started is always finished, so its song and its result can't disagree
            withContext(NonCancellable) {
                val result = scanner.importFile(next.value) { store.fileProgress.value = it }
                store.finish(next.index, result)
                releasePermission(next.value.uri.toUri())
            }
            next = store.next() ?: break
        }
        cancelProgressNotification()
        showDoneNotification(store.batch.value.counts())
    }

    // Android can refuse this while the app is in the background. The file is still worth importing without it
    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun showProgress(completed: Int, total: Int) {
        try {
            setForeground(buildForegroundInfo(completed, total))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.w("UploadWorker", "Could not show progress", e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun buildForegroundInfo(completed: Int, total: Int): ForegroundInfo {
        createChannel()
        val percent = if (total > 0) ((completed.toFloat() / total) * 100).toInt() else 0
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Uploading songs")
            .setContentText("$percent%  ·  $completed of $total")
            .setSmallIcon(R.drawable.notification)
            .addExtras(bundleOf(PREFER_SMALL_ICON to true))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total, completed, false)
            .setContentIntent(openUploads())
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
            .setContentTitle(if (counts.added > 0) "Upload complete" else "Nothing new added")
            .setContentText(counts.summary())
            .setSmallIcon(R.drawable.notification)
            .addExtras(bundleOf(PREFER_SMALL_ICON to true))
            .setAutoCancel(true)
            .setContentIntent(openUploads())
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        notificationManager.notify(NOTIFICATION_ID_DONE, notification)
    }

    private fun openUploads(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_UPLOADS
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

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
            "Uploads",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Shows progress while uploading songs" }
        notificationManager.createNotificationChannel(channel)
    }
}
