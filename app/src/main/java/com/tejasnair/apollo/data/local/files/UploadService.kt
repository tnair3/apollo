package com.tejasnair.apollo.data.local.files

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import com.tejasnair.apollo.MainActivity
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.local.database.MusicDatabase
import com.tejasnair.apollo.data.repository.SongRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Imports the files of an upload, and carries on when the app is closed. It has one notification, which
 * shows the progress and then stays to say that the upload is complete.
 */
class UploadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val store by lazy { UploadStore.get(this) }
    private val notificationManager by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private val wakeLock by lazy {
        (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "apollo:upload")
            .apply { setReferenceCounted(false) }
    }

    private var upload: Job? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        // One that is still going finds any new files by itself
        if (upload?.isActive != true) {
            createChannel()
            showInForeground(progressNotification(store.batch.value, store.fileProgress.value))
            upload = scope.launch { importAndReport() }
        }
        // If Android has to close it, the upload carries on the next time the app is opened
        return START_NOT_STICKY
    }

    // Android 15 only lets an upload go on for six hours a day
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        wakeLock.release()
        super.onDestroy()
    }

    /** Shows [notification] as the service's own, which is what stops Android closing it with the app. */
    private fun showInForeground(notification: Notification) {
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } catch (e: IllegalStateException) {
            // Android can refuse. The files can still be imported while the app is open
            Log.w(TAG, "Could not stay in the foreground", e)
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private suspend fun importAndReport() = store.working.withLock {
        val progress = scope.launch { showProgress() }
        try {
            importAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // What is left is tried again the next time the app is opened
            Log.e(TAG, "The upload stopped early", e)
        } finally {
            progress.cancel()
        }
        finish()
    }

    /** Goes through the files until there are none left, starting from wherever the upload got to. */
    private suspend fun importAll() {
        var next = store.next() ?: return
        val songs = SongRepository(MusicDatabase.getDatabase(applicationContext).songDao(), applicationContext)
        val scanner = MediaScanner(applicationContext, songs)
        scanner.deleteLeftovers()

        while (true) {
            // Keeps the phone awake with the screen off, but not forever if a file gets stuck
            wakeLock.acquire(WAKE_LIMIT_MS)
            // A file that has been started is always finished, so its song and its result can't disagree
            withContext(NonCancellable) {
                val result = scanner.importFile(next.value) { store.fileProgress.value = it }
                store.finish(next.index, result)
                releasePermission(next.value.uri.toUri())
            }
            next = store.next() ?: break
        }
    }

    /** Keeps the notification up to date. Android ignores updates that come too quickly, so they are spaced out. */
    private suspend fun showProgress() {
        combine(store.batch, store.fileProgress) { batch, fileProgress -> batch to batch.percent(fileProgress) }
            .distinctUntilChanged { old, new -> old.second == new.second && old.first.done == new.first.done }
            .conflate()
            .collect { (batch, _) ->
                // Stays away if it has been swiped away
                val isShown = notificationManager.activeNotifications.any { it.id == NOTIFICATION_ID }
                if (batch.isUploading && isShown) {
                    notificationManager.notify(NOTIFICATION_ID, progressNotification(batch, store.fileProgress.value))
                }
                delay(UPDATE_EVERY_MS)
            }
    }

    /** Leaves the notification where it is and changes it to say that the upload is complete. */
    private fun finish() {
        val batch = store.batch.value
        if (batch.isFinished) {
            // Android shows the service's last notification again as it is let go, so this has to be that one
            showInForeground(completeNotification(batch))
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        } else {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        // Does nothing if another upload has just been started
        stopSelf(lastStartId)
    }

    private fun progressNotification(batch: UploadBatch, fileProgress: Float): Notification {
        val percent = batch.percent(fileProgress)
        return notification()
            .setContentTitle("Uploading songs")
            .setContentText("$percent%  ·  ${batch.done} of ${batch.files.size}")
            .setProgress(100, percent, false)
            .setOngoing(true)
            // Android waits 10 seconds before showing it otherwise
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun completeNotification(batch: UploadBatch): Notification = notification()
        .setContentTitle("Upload complete")
        .setContentText(if (batch.done == 1) "1 file processed" else "${batch.done} files processed")
        .build()

    private fun notification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.notification)
        .addExtras(bundleOf(PREFER_SMALL_ICON to true))
        .setContentIntent(openUploads())
        .setOnlyAlertOnce(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)

    private fun openUploads(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_UPLOADS
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Uploads", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Shows progress while uploading songs" }
        notificationManager.createNotificationChannel(channel)
    }

    private fun releasePermission(uri: Uri) {
        try {
            contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {}
    }

    companion object {
        /** What the notification asks for when it is tapped. */
        const val ACTION_OPEN_UPLOADS = "com.tejasnair.apollo.OPEN_UPLOADS"

        /** Asks Android 17 for the simple icon, as it shows the app icon otherwise. Older versions ignore it. */
        private const val PREFER_SMALL_ICON = "android.app.preferSmallIcon"

        private const val TAG = "UploadService"
        private const val CHANNEL_ID = "upload_channel"
        private const val NOTIFICATION_ID = 201
        private const val UPDATE_EVERY_MS = 500L
        private const val WAKE_LIMIT_MS = 10 * 60_000L

        /** Goes through the files that are waiting, unless that is already happening. */
        fun start(context: Context) {
            try {
                context.startService(Intent(context, UploadService::class.java))
            } catch (e: IllegalStateException) {
                // Only allowed while the app is open. It is tried again the next time it is
                Log.w(TAG, "Could not start the upload", e)
            }
        }

        /** Takes away the notification of a finished upload, once its results have been seen. */
        fun hideResults(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(NOTIFICATION_ID)
        }
    }
}
