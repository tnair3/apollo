package com.tejasnair.apollo.data.repository

import com.tejasnair.apollo.data.local.dao.PlaybackSessionDao
import com.tejasnair.apollo.data.model.PlaybackSession
import kotlinx.coroutines.flow.Flow

class PlaybackSessionRepository(private val playbackSessionDao: PlaybackSessionDao) {

    val session: Flow<PlaybackSession?> = playbackSessionDao.getSession()

    suspend fun saveSession(session: PlaybackSession) = playbackSessionDao.saveSession(session)

    suspend fun clearSession() = playbackSessionDao.clearSession()
}
