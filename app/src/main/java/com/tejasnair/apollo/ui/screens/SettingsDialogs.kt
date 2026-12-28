package com.tejasnair.apollo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.BuildConfig
import com.tejasnair.apollo.R
import com.tejasnair.apollo.ui.components.DeleteConfirmationDialog
import com.tejasnair.apollo.ui.components.DialogCard
import com.tejasnair.apollo.ui.components.countOf
import com.tejasnair.apollo.ui.components.formatBytes

private const val CLEAR_PATH = "~/settings> clear"

/** Asks twice, as this can't be undone and could take hours to upload again. */
@Composable
internal fun ClearLibraryDialog(songCount: Int, librarySize: Long, onClear: () -> Unit, onDismiss: () -> Unit) {
    var isSure by remember { mutableStateOf(false) }
    val songs = countOf(songCount, "song")

    if (!isSure) {
        DeleteConfirmationDialog(
            path = CLEAR_PATH,
            primaryText = "Clear library?",
            secondaryText = "This deletes $songs from the app, which is ${formatBytes(librarySize)} of audio. " +
                    "Your playlists and vinyls stay, but will be empty. The files you uploaded from aren't touched.",
            confirmLabel = "Continue",
            onConfirm = { isSure = true },
            onDismiss = onDismiss
        )
    } else {
        DeleteConfirmationDialog(
            path = CLEAR_PATH,
            primaryText = "Are you sure?",
            secondaryText = "There is no way to undo this. You would have to upload everything again.",
            confirmLabel = "Delete $songs",
            onConfirm = onClear,
            onDismiss = onDismiss
        )
    }
}

private val upcoming = listOf(
    "1.0-alpha4" to listOf("Recording and trimming audio", "Exporting your library", "Light mode and more ways to customise"),
    "later" to listOf("Lyrics", "Listening stats")
)

/** Which build of the app this is, for telling builds apart and reporting problems. */
@Composable
internal fun VersionDialog(onDismiss: () -> Unit) {
    DialogCard(path = "~/settings> version", title = stringResource(R.string.app_name), onDismiss = onDismiss) {
        Column(modifier = Modifier.padding(top = 12.dp)) {
            InfoRow(label = "Version", value = BuildConfig.VERSION_NAME)
            InfoRow(label = "Build number", value = "${BuildConfig.VERSION_CODE}")
            InfoRow(label = "Build type", value = BuildConfig.BUILD_TYPE)
            InfoRow(label = "Built on", value = BuildConfig.BUILD_DATE)
        }
        OkayButton(onDismiss)
    }
}

@Composable
internal fun UpcomingDialog(onDismiss: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    DialogCard(path = "~/settings> next", title = "What's coming next", onDismiss = onDismiss) {
        upcoming.forEach { (version, features) ->
            Text(
                text = version,
                style = MaterialTheme.typography.labelMedium,
                color = colours.primary,
                modifier = Modifier
                    .padding(top = 20.dp, bottom = 8.dp)
                    .semantics { heading() }
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                features.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = colours.onSurface) }
            }
        }
        OkayButton(onDismiss)
    }
}

@Composable
private fun OkayButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        modifier = Modifier
            .padding(top = 24.dp)
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    ) {
        Text("Okay")
    }
}
