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

    @Query("DELETE FROM playbackSession")
    suspend fun clearSession()
}
