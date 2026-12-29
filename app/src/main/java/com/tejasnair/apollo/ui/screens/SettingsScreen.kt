package com.tejasnair.apollo.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.navigation.NavController
import com.google.android.gms.oss.licenses.v2.OssLicensesMenuActivity
import com.tejasnair.apollo.BuildConfig
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.AppColours
import com.tejasnair.apollo.data.model.AppTheme
import com.tejasnair.apollo.data.model.Appearance
import com.tejasnair.apollo.data.model.ClockFormat
import com.tejasnair.apollo.data.model.PlayerColours
import com.tejasnair.apollo.ui.components.PageHeader
import com.tejasnair.apollo.ui.components.PillGroup
import com.tejasnair.apollo.ui.components.formatBytes
import com.tejasnair.apollo.ui.theme.LocalAppearance
import com.tejasnair.apollo.ui.theme.ThemedScreen
import com.tejasnair.apollo.ui.theme.isWallpaperColourSupported
import com.tejasnair.apollo.ui.viewmodel.LibraryViewModel
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import com.tejasnair.apollo.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    libraryViewModel: LibraryViewModel,
    playbackViewModel: PlaybackViewModel,
    navController: NavController
) {
    val context = LocalContext.current

    var showClear by remember { mutableStateOf(false) }
    var showVersion by remember { mutableStateOf(false) }
    var showUpcoming by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { libraryViewModel.loadLibrarySize() }
    val librarySize = libraryViewModel.librarySize

    val appearance = viewModel.appearance.collectAsState().value ?: Appearance()
    val songCount = libraryViewModel.allSongs.collectAsState().value.size

    if (showClear) {
        ClearLibraryDialog(
            songCount = songCount,
            librarySize = librarySize,
            onClear = {
                showClear = false
                // The queue would be left with songs that are gone, and nothing to bring back
                playbackViewModel.dismissQueue()
                playbackViewModel.forgetDismissedQueue()
                libraryViewModel.clearLibrary()
            },
            onDismiss = { showClear = false }
        )
    }
    if (showVersion) VersionDialog(onDismiss = { showVersion = false })
    if (showUpcoming) UpcomingDialog(onDismiss = { showUpcoming = false })

    ThemedScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 32.dp)
        ) {
            PageHeader(
                path = "~/settings",
                title = "make it yours",
                onBack = { navController.navigateUp() },
                iconRes = R.drawable.nav_settings
            )

            SettingsSection(title = "appearance") {
                AppearanceControls(appearance = appearance, viewModel = viewModel)
            }

            SettingsSection(title = "library") {
                InfoRow(label = "Songs", value = "$songCount")
                InfoRow(label = "Storage used", value = formatBytes(librarySize))
                LinkRow(
                    label = "Clear library",
                    colour = MaterialTheme.colorScheme.error,
                    enabled = songCount > 0,
                    onClick = { showClear = true }
                )
            }

            SettingsSection(title = "about") {
                InfoRow(label = "Version", value = BuildConfig.VERSION_NAME, onClick = { showVersion = true })
                LinkRow(label = "What's coming next", onClick = { showUpcoming = true })
                LinkRow(
                    label = "Third-party licences",
                    onClick = { context.startActivity(Intent(context, OssLicensesMenuActivity::class.java)) }
                )
                LinkRow(
                    label = "GitHub",
                    detail = "tnair3",
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, "https://github.com/tnair3/apollo".toUri()))
                    }
                )
                LinkRow(
                    label = "Portfolio",
                    detail = "byt3",
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, "https://byt3.uk/".toUri()))
                    }
                )
            }
        }
    }
}

@Composable
private fun AppearanceControls(appearance: Appearance, viewModel: SettingsViewModel) {
    val appColourChoices = AppColours.entries.filter {
        it != AppColours.WALLPAPER || isWallpaperColourSupported
    }

    AppearanceOption(
        label = "Theme",
        options = listOf("Dark", "Black"),
        selectedIndex = appearance.theme.ordinal,
        onSelected = { viewModel.setTheme(AppTheme.entries[it]) },
        description = when (appearance.theme) {
            AppTheme.DARK -> "Near-black with colour glows and filled cards"
            AppTheme.BLACK -> "Pure black with outlined cards and no glows"
        }
    )

    Spacer(Modifier.height(22.dp))

    AppearanceOption(
        label = "App colours",
        options = appColourChoices.map {
            when (it) {
                AppColours.DEFAULT -> "Default"
                AppColours.WALLPAPER -> "Wallpaper"
                AppColours.REACTIVE -> "Reactive"
            }
        },
        selectedIndex = appColourChoices.indexOf(appearance.appColours),
        onSelected = { viewModel.setAppColours(appColourChoices[it]) },
        description = when (appearance.appColours) {
            AppColours.DEFAULT -> "Lilac accents"
            AppColours.WALLPAPER -> "Colours from your wallpaper"
            AppColours.REACTIVE -> "Follows the current song, grey when nothing plays"
        }
    )

    Spacer(Modifier.height(22.dp))

    AppearanceOption(
        label = "Player colours",
        options = listOf("Reactive", "Match app"),
        selectedIndex = appearance.shownPlayerColours.ordinal,
        onSelected = { viewModel.setPlayerColours(PlayerColours.entries[it]) },
        enabled = appearance.appColours != AppColours.REACTIVE,
        description = when {
            appearance.appColours == AppColours.REACTIVE -> "Always reactive while app colours are reactive"
            appearance.playerColours == PlayerColours.REACTIVE -> "The player follows the current song"
            else -> "The player matches the rest of the app"
        }
    )

    Spacer(Modifier.height(22.dp))

    AppearanceOption(
        label = "Player clock",
        options = listOf("24-hour", "12-hour"),
        selectedIndex = appearance.clockFormat.ordinal,
        onSelected = { viewModel.setClockFormat(ClockFormat.entries[it]) },
        description = when (appearance.clockFormat) {
            ClockFormat.HOURS_24 -> "Shows times like 14:05"
            ClockFormat.HOURS_12 -> "Shows times like 2:05 pm"
        }
    )
}

@Composable
private fun AppearanceOption(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    description: String,
    enabled: Boolean = true
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onBackground
    )
    PillGroup(
        options = options,
        selectedIndex = selectedIndex,
        onSelected = onSelected,
        enabled = enabled,
        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp)
    )
    Text(
        text = description,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val isBlack = LocalAppearance.current.theme == AppTheme.BLACK
    val shape = RoundedCornerShape(26.dp)

    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 12.dp)
            .semantics { heading() }
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(shape)
            .background(if (isBlack) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
internal fun InfoRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (onClick == null) 40.dp else 48.dp)
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A row that opens something. [detail] goes next to the label, in grey. */
@Composable
private fun LinkRow(
    label: String,
    onClick: () -> Unit,
    detail: String? = null,
    colour: Color = MaterialTheme.colorScheme.onBackground,
    enabled: Boolean = true
) {
    val shownColour = if (enabled) colour else colour.copy(alpha = 0.4f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = shownColour)
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.weight(1f))
        Icon(
            painter = painterResource(R.drawable.chevron_right),
            contentDescription = null,
            tint = shownColour,
            modifier = Modifier.size(18.dp)
        )
    }
}
