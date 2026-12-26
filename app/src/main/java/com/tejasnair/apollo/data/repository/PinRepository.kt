package com.tejasnair.apollo.data.repository

import com.tejasnair.apollo.data.local.dao.PinDao
import com.tejasnair.apollo.data.model.Pin
import com.tejasnair.apollo.data.model.PinType
import kotlinx.coroutines.flow.Flow

class PinRepository(private val pinDao: PinDao) {

    val pins: Flow<List<Pin>> = pinDao.getPins()

    /** For albums, [itemId] is the album name and [albumArtist] is needed too. */
    fun isPinned(type: PinType, itemId: String, albumArtist: String = ""): Flow<Boolean> =
        pinDao.isPinned(type, itemId, albumArtist)

    suspend fun togglePin(type: PinType, itemId: String, albumArtist: String = "") =
        pinDao.togglePin(type, itemId, albumArtist)

    suspend fun reorderPins(orderedPins: List<Pin>) = pinDao.reorderPins(orderedPins)
}
