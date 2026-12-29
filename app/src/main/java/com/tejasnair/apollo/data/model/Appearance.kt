package com.tejasnair.apollo.data.model

/** Where the app's accent colours come from. */
enum class AppColours { DEFAULT, WALLPAPER, REACTIVE }

/** Whether the full player follows the current song or matches the rest of the app. */
enum class PlayerColours { REACTIVE, MATCH_APP }

/** Dark has colour glows and filled cards. Black is pure black, with outlined cards and no glows. */
enum class AppTheme { DARK, BLACK }

/** How the player shows the time. */
enum class ClockFormat { HOURS_24, HOURS_12 }

data class Appearance(
    val appColours: AppColours = AppColours.DEFAULT,
    val playerColours: PlayerColours = PlayerColours.REACTIVE,
    val theme: AppTheme = AppTheme.DARK,
    val clockFormat: ClockFormat = ClockFormat.HOURS_24
) {
    /** Reactive app colours take the player with them. [playerColours] is kept for when they are turned off. */
    val shownPlayerColours: PlayerColours
        get() = if (appColours == AppColours.REACTIVE) PlayerColours.REACTIVE else playerColours
}

/** Reads a saved enum name, falling back to [default] if it is missing or no longer exists. */
internal inline fun <reified T : Enum<T>> savedEnum(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
