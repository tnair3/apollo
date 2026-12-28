package com.tejasnair.apollo.data.repository

import com.tejasnair.apollo.data.local.dao.PlaybackSessionDao
import com.tejasnair.apollo.data.model.PlaybackSession
import kotlinx.coroutines.flow.Flow

class PlaybackSessionRepository(private val playbackSessionDao: PlaybackSessionDao) {

    val session: Flow<PlaybackSession?> = playbackSessionDao.getSession()

    suspend fun saveSession(session: PlaybackSession) = playbackSessionDao.saveSession(session)

    /** Updates how far the saved queue has got. */
    suspend fun updatePlace(index: Int, songId: String, positionMs: Long) =
        playbackSessionDao.updatePlace(index, songId, positionMs.coerceAtLeast(0L), System.currentTimeMillis())

    suspend fun clearSession() = playbackSessionDao.clearSession()
}
