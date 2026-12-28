package com.tejasnair.apollo.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.tejasnair.apollo.data.model.AppColours
import com.tejasnair.apollo.data.model.AppTheme
import com.tejasnair.apollo.data.model.Appearance
import com.tejasnair.apollo.data.model.ClockFormat
import com.tejasnair.apollo.data.model.PlayerColours
import com.tejasnair.apollo.data.model.savedEnum

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object PreferencesKeys {
        val APP_COLOURS = stringPreferencesKey("app_colours")
        val PLAYER_COLOURS = stringPreferencesKey("player_colours")
        val THEME = stringPreferencesKey("theme")
        val CLOCK_FORMAT = stringPreferencesKey("clock_format")
        val FEATURED_VINYL = stringPreferencesKey("featured_vinyl")
    }

    val appearance: Flow<Appearance> = context.dataStore.data.map { preferences ->
        val defaults = Appearance()
        Appearance(
            appColours = savedEnum(preferences[PreferencesKeys.APP_COLOURS], defaults.appColours),
            playerColours = savedEnum(preferences[PreferencesKeys.PLAYER_COLOURS], defaults.playerColours),
            theme = savedEnum(preferences[PreferencesKeys.THEME], defaults.theme),
            clockFormat = savedEnum(preferences[PreferencesKeys.CLOCK_FORMAT], defaults.clockFormat)
        )
    }

    /** The ID of the vinyl at the top of the library's vinyls, which may have been deleted since. */
    val featuredVinylId: Flow<String?> = context.dataStore.data.map { it[PreferencesKeys.FEATURED_VINYL] }

    suspend fun setFeaturedVinyl(vinylId: String?) {
        context.dataStore.edit {
            if (vinylId == null) it.remove(PreferencesKeys.FEATURED_VINYL)
            else it[PreferencesKeys.FEATURED_VINYL] = vinylId
        }
    }

    suspend fun setAppColours(value: AppColours) {
        context.dataStore.edit { it[PreferencesKeys.APP_COLOURS] = value.name }
    }

    suspend fun setPlayerColours(value: PlayerColours) {
        context.dataStore.edit { it[PreferencesKeys.PLAYER_COLOURS] = value.name }
    }

    suspend fun setTheme(value: AppTheme) {
        context.dataStore.edit { it[PreferencesKeys.THEME] = value.name }
    }

    suspend fun setClockFormat(value: ClockFormat) {
        context.dataStore.edit { it[PreferencesKeys.CLOCK_FORMAT] = value.name }
    }
}
