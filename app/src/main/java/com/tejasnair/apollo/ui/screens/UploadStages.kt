package com.tejasnair.apollo.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.local.files.ImportResult
import com.tejasnair.apollo.data.local.files.UploadBatch
import com.tejasnair.apollo.data.local.files.UploadFile
import com.tejasnair.apollo.ui.components.countOf
import com.tejasnair.apollo.ui.components.formatBytes
import kotlin.math.hypot

@Composable
internal fun Uploading(batch: UploadBatch, fileProgress: () -> Float, onBack: () -> Unit) {
    val current = batch.done.coerceAtMost(batch.files.lastIndex)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (current - 1).coerceAtLeast(0))

    // Follows the file being uploaded, unless the list has been scrolled away from it
    var followed by remember { mutableIntStateOf(current) }
    LaunchedEffect(current) {
        val wasShown = listState.layoutInfo.visibleItemsInfo.any { it.index == followed }
        followed = current
        if (wasShown && !listState.isScrollInProgress) listState.animateScrollToItem((current - 1).coerceAtLeast(0))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        UploadHeader("uploading", "${batch.done} of ${countOf(batch.files.size, "file")}", onBack, command = "start")
        ProgressRing(
            percent = batch.percent(fileProgress()),
            modifier = Modifier
                .padding(vertical = 22.dp)
                .align(Alignment.CenterHorizontally)
        )
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            itemsIndexed(batch.files, key = { _, file -> file.uri }) { index, file ->
                val isCurrent = index == current
                FileRow(
                    file = file,
                    details = formatBytes(file.size),
                    progress = if (isCurrent) fileProgress else null
                ) {
                    val colours = MaterialTheme.colorScheme
                    when {
                        file.result != null -> ResultLabel(file.result)
                        isCurrent -> StatusLabel("${(fileProgress() * 100).toInt()}%", colours.onBackground)
                        else -> StatusLabel("waiting", colours.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun UploadFinished(batch: UploadBatch, onOkay: () -> Unit, onBack: () -> Unit) {
    val notAdded = remember(batch) { batch.notAdded }
    val added = batch.files.size - notAdded.size
    val title = if (added > 0) "upload complete" else "nothing new added"
    val details = when {
        notAdded.isEmpty() -> "${countOf(added, "file")} · ${formatBytes(batch.size)}"
        else -> "$added added · ${notAdded.size} not added"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        UploadHeader(title, details, onBack, command = "done")
        if (notAdded.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .centreDots(MaterialTheme.colorScheme.primary)
            ) {
                FinishedBadge(R.drawable.tick, size = 176.dp)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .centreDots(MaterialTheme.colorScheme.primary)
                    ) {
                        FinishedBadge(if (added > 0) R.drawable.tick else R.drawable.info, size = 116.dp)
                    }
                    Text(
                        text = "not added",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .padding(start = 6.dp, bottom = 8.dp)
                            .semantics { heading() }
                    )
                }
                items(notAdded, key = { it.uri }) { file ->
                    val result = file.result
                    FileRow(
                        file = file,
                        details = if (result is ImportResult.Failed) result.reason.message else "Already in your library"
                    ) {
                        if (result != null) ResultLabel(result)
                    }
                }
            }
        }
        UploadFooter {
            UploadButton("Okay", onOkay, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FinishedBadge(iconRes: Int, size: Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.34f))
            .background(MaterialTheme.colorScheme.primary)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(size * 0.53f)
        )
    }
}

@Composable
private fun ProgressRing(percent: Int, modifier: Modifier = Modifier) {
    val colours = MaterialTheme.colorScheme
    val fraction by animateFloatAsState(targetValue = percent / 100f, label = "uploadRing")

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(190.dp)
            .clearAndSetSemantics {
                contentDescription = "$percent percent uploaded"
                progressBarRangeInfo = ProgressBarRangeInfo(percent / 100f, 0f..1f)
            }
            .drawBehind {
                val width = 16.dp.toPx()
                val topLeft = Offset(width / 2, width / 2)
                val arc = Size(size.width - width, size.height - width)
                drawArc(colours.primaryContainer, 0f, 360f, useCenter = false, topLeft, arc, style = Stroke(width))
                if (fraction > 0f) drawArc(
                    color = colours.primary,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arc,
                    style = Stroke(width, cap = StrokeCap.Round)
                )
            }
    ) {
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 42.sp, lineHeight = 48.sp),
            fontWeight = FontWeight.SemiBold,
            color = colours.onBackground
        )
    }
}

internal fun shownName(file: UploadFile): String = file.name.ifBlank { "Unnamed file" }

/** One file, with [end] on the right. The bottom edge fills up while there is [progress]. */
@Composable
internal fun FileRow(
    file: UploadFile,
    details: String,
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    end: @Composable () -> Unit
) {
    val colours = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(colours.surfaceContainer.copy(alpha = 0.9f))
            .border(1.dp, colours.outlineVariant, shape)
            .drawBehind {
                if (progress != null) {
                    val height = 3.dp.toPx()
                    drawRect(colours.primary, Offset(0f, size.height - height), Size(size.width * progress(), height))
                }
            }
            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = shownName(file),
                style = MaterialTheme.typography.labelLarge,
                color = colours.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = colours.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        end()
    }
}

@Composable
private fun ResultLabel(result: ImportResult) = when (result) {
    ImportResult.Added -> StatusLabel("done", MaterialTheme.colorScheme.primary)
    ImportResult.Duplicate -> StatusLabel("duplicate", MaterialTheme.colorScheme.secondary)
    is ImportResult.Failed -> StatusLabel("failed", MaterialTheme.colorScheme.error)
}

@Composable
private fun StatusLabel(text: String, colour: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = colour,
        maxLines = 1,
        modifier = Modifier.padding(end = 10.dp)
    )
}

@Composable
internal fun UploadButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isMain: Boolean = true
) {
    val colours = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = if (isMain) CircleShape else RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isMain) colours.primary else colours.secondaryContainer,
            contentColor = if (isMain) colours.onPrimary else colours.onSecondaryContainer
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 58.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun Modifier.dashedOutline(colour: Color, corner: Dp): Modifier = drawBehind {
    val width = 2.dp.toPx()
    drawRoundRect(
        color = colour,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(corner.toPx() - width / 2),
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
    )
}

/** Dots that fade out from the middle, like the ones in the corner of every page. */
internal fun Modifier.centreDots(colour: Color): Modifier = drawWithCache {
    val spacing = 18.dp.toPx()
    val reach = minOf(200.dp.toPx(), maxOf(size.width, size.height) / 2)
    val steps = (reach / spacing).toInt()
    val height = size.height
    val middle = Offset(size.width / 2, height / 2)
    val dots = buildList {
        for (column in -steps..steps) for (row in -steps..steps) {
            val x = column * spacing
            val y = row * spacing
            val alpha = 0.6f * (1f - hypot(x, y) / reach)
            val isInside = middle.y + y in 0f..height
            if (alpha > 0.02f && isInside) add(Offset(middle.x + x, middle.y + y) to alpha)
        }
    }
    onDrawBehind {
        dots.forEach { (centre, alpha) -> drawCircle(colour, 1.dp.toPx(), centre, alpha) }
    }
}
