package com.tejasnair.apollo.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.tejasnair.apollo.data.model.PlaybackSession
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackSessionDao {

    @Query("SELECT * FROM playbackSession LIMIT 1")
    fun getSession(): Flow<PlaybackSession?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSession(session: PlaybackSession)

    // Does nothing if a queue without this song has been saved in the meantime
    @Query("""
        UPDATE playbackSession SET queueIndex = :index, songId = :songId, positionMs = :positionMs, dateUpdated = :now
        WHERE ',' || queueSongIds || ',' LIKE '%,' || :songId || ',%'
    """)
    suspend fun updatePlace(index: Int, songId: String, positionMs: Long, now: Long)

    @Query("DELETE FROM playbackSession")
    suspend fun clearSession()
}
