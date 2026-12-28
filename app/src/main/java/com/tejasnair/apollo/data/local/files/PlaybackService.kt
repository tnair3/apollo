package com.tejasnair.apollo.data.local.files

// 1. Android & Core
import android.app.PendingIntent
import android.content.Intent
import android.os.PowerManager
import androidx.annotation.OptIn

// 2. Media3
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

// 3. Local Project Imports
import com.tejasnair.apollo.MainActivity
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.local.database.MusicDatabase
import com.tejasnair.apollo.data.repository.PlaybackSessionRepository
import com.tejasnair.apollo.data.repository.VinylRepository

// 4. Coroutines
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    private val vinyls by lazy {
        VinylRepository(MusicDatabase.getDatabase(applicationContext).vinylDao(), applicationContext)
    }

    private val sessions by lazy {
        PlaybackSessionRepository(MusicDatabase.getDatabase(applicationContext).playbackSessionDao())
    }

    // Not cancelled with the service, so the last place is still saved when the app is closed
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val saving = Mutex()

    /** One at a time, so an older place can't replace a newer one. */
    private fun saveInOrder(save: suspend () -> Unit) {
        saveScope.launch { saving.withLock { save() } }
    }

    // This is where you'll link your existing ExoPlayer
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.notification) }
        )

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val player = ExoPlayer.Builder(this, audioDecoders(this)).apply {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()
            setAudioAttributes(audioAttributes, true)
            setHandleAudioBecomingNoisy(true)
            setWakeMode(PowerManager.PARTIAL_WAKE_LOCK)
        }.build()

        player.addListener(SideProgress(
            player = player,
            onProgress = { side, songId, position ->
                saveInOrder { vinyls.saveVinylProgress(side.vinylId, side.sideId, songId, position) }
            },
            onFinished = { side -> saveInOrder { vinyls.finishSide(side.vinylId, side.sideId) } }
        ))

        // For continue listening. The app saves the queue, but may be closed while this carries on
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = savePlace(player)

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) savePlace(player)
            }
        })

        mediaSession = MediaSession.Builder(this, SidePlayer(player))
            .setSessionActivity(pendingIntent)
            .build()
    }

    private fun savePlace(player: Player) {
        val songId = player.currentMediaItem?.mediaId ?: return
        val index = player.currentMediaItemIndex
        val positionMs = player.currentPosition
        saveInOrder { sessions.updatePlace(index, songId, positionMs) }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player

        if (player?.playWhenReady == false || player?.playbackState == Player.STATE_IDLE) {
            stopSelf()
        } else {
            player?.pause()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }
}