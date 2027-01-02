package com.tejasnair.apollo.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.local.files.UploadBatch
import com.tejasnair.apollo.ui.components.HeaderButton
import com.tejasnair.apollo.ui.components.PageHeader
import com.tejasnair.apollo.ui.components.StyledDropdownItem
import com.tejasnair.apollo.ui.components.countOf
import com.tejasnair.apollo.ui.components.formatBytes
import com.tejasnair.apollo.ui.theme.ThemedScreen
import com.tejasnair.apollo.ui.viewmodel.UploadViewModel

private const val PATH = "~/upload"

internal enum class UploadStage { EMPTY, BACKLOG, UPLOADING, FINISHED }

internal fun stageOf(batch: UploadBatch): UploadStage = when {
    batch.files.isEmpty() -> UploadStage.EMPTY
    batch.isWaiting -> UploadStage.BACKLOG
    batch.isUploading -> UploadStage.UPLOADING
    else -> UploadStage.FINISHED
}

/** Choosing songs, watching them upload, and what became of them, all on one page. */
@Composable
fun UploadScreen(navController: NavController, uploadViewModel: UploadViewModel) {
    val batch by uploadViewModel.batch.collectAsState()
    val isReading by uploadViewModel.isReading.collectAsState()
    val isFolderEmpty by uploadViewModel.isFolderEmpty.collectAsState()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uploadViewModel.addFiles(uris)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        if (folder != null) uploadViewModel.addFolder(folder)
    }
    val chooseFiles = { filePicker.launch(arrayOf("audio/*", "application/ogg")) }
    val chooseFolder = { folderPicker.launch(null) }
    val onBack: () -> Unit = { navController.navigateUp() }

    val notice = when {
        isReading -> "looking for songs…"
        isFolderEmpty -> "no songs in that folder"
        else -> null
    }

    ThemedScreen {
        AnimatedContent(
            targetState = batch,
            contentKey = ::stageOf,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "uploadStage",
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) { shown ->
            when (stageOf(shown)) {
                UploadStage.EMPTY -> ChooseSongs(notice, !isReading, chooseFiles, chooseFolder, onBack)
                UploadStage.BACKLOG -> Backlog(
                    batch = shown,
                    notice = notice,
                    isReady = !isReading,
                    onChooseFiles = chooseFiles,
                    onChooseFolder = chooseFolder,
                    onRemove = uploadViewModel::removeFile,
                    onRemoveAll = uploadViewModel::clear,
                    onStart = uploadViewModel::startUpload,
                    onBack = onBack
                )
                UploadStage.UPLOADING -> {
                    val fileProgress by uploadViewModel.fileProgress.collectAsState()
                    Uploading(shown, { fileProgress }, onBack)
                }
                UploadStage.FINISHED -> UploadFinished(shown, onOkay = uploadViewModel::clear, onBack = onBack)
            }
        }
    }
}

/** The header of each stage, with a line of [details] under the title. */
@Composable
internal fun UploadHeader(
    title: String,
    details: String,
    onBack: () -> Unit,
    command: String? = null,
    actions: @Composable () -> Unit = {}
) {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        PageHeader(
            path = PATH,
            title = title,
            command = command,
            onBack = onBack,
            iconRes = R.drawable.nav_upload,
            actions = { actions() }
        )
        Text(
            text = details,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, top = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
private fun ChooseSongs(
    notice: String?,
    isReady: Boolean,
    onChooseFiles: () -> Unit,
    onChooseFolder: () -> Unit,
    onBack: () -> Unit
) {
    val colours = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        UploadHeader("add your music", notice ?: "mp3, flac, m4a, wav, ogg, opus or aac", onBack)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 24.dp)
                .fillMaxWidth()
                .heightIn(min = 420.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(colours.primaryContainer.copy(alpha = 0.3f))
                .dashedOutline(colours.primary.copy(alpha = 0.45f), 34.dp)
                .centreDots(colours.primary)
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .size(92.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(colours.primary)
            ) {
                Icon(
                    painter = painterResource(R.drawable.nav_upload),
                    contentDescription = null,
                    tint = colours.onPrimary,
                    modifier = Modifier.size(40.dp)
                )
            }
            Text(
                text = "pick songs, or a whole folder at once",
                style = MaterialTheme.typography.bodyMedium,
                color = colours.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            UploadButton("Choose files", onChooseFiles, Modifier.fillMaxWidth(), enabled = isReady)
            UploadButton("Choose folder", onChooseFolder, Modifier.fillMaxWidth(), enabled = isReady, isMain = false)
        }
    }
}

@Composable
private fun Backlog(
    batch: UploadBatch,
    notice: String?,
    isReady: Boolean,
    onChooseFiles: () -> Unit,
    onChooseFolder: () -> Unit,
    onRemove: (uri: String) -> Unit,
    onRemoveAll: () -> Unit,
    onStart: () -> Unit,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        UploadHeader(
            title = "ready to upload",
            details = notice ?: "${countOf(batch.files.size, "file")} · ${formatBytes(batch.size)}",
            command = "ls",
            onBack = onBack,
            actions = { HeaderButton(R.drawable.options_delete, "Remove all", onClick = onRemoveAll) }
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(batch.files, key = { it.uri }) { file ->
                FileRow(file, details = formatBytes(file.size), modifier = Modifier.animateItem()) {
                    IconButton(onClick = { onRemove(file.uri) }) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = "Remove ${shownName(file)}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        UploadFooter {
            Box(modifier = Modifier.weight(1f)) {
                var showMenu by remember { mutableStateOf(false) }
                UploadButton(
                    text = "Add more",
                    onClick = { showMenu = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = isReady,
                    isMain = false
                )
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.width(200.dp)
                ) {
                    StyledDropdownItem(R.drawable.upload_file, "Files") {
                        showMenu = false
                        onChooseFiles()
                    }
                    StyledDropdownItem(R.drawable.upload_folder, "Folder") {
                        showMenu = false
                        onChooseFolder()
                    }
                }
            }
            UploadButton("Start upload", onStart, Modifier.weight(1.35f), enabled = isReady)
        }
    }
}

/** The buttons under a stage, side by side. */
@Composable
internal fun UploadFooter(buttons: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
        content = buttons
    )
}
