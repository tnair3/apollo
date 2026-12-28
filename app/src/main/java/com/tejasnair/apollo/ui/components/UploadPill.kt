package com.tejasnair.apollo.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.local.files.UploadBatch

/**
 * The button on Home that opens the upload page. It widens to show how many files are waiting to be
 * uploaded, then how far the upload is, and turns into a tick until the results have been seen.
 */
@Composable
fun UploadPill(batch: UploadBatch, fileProgress: () -> Float, onClick: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    val percent by remember(batch) { derivedStateOf { batch.percent(fileProgress()) } }
    val fraction by animateFloatAsState(targetValue = percent / 100f, label = "uploadPillRing")

    val isWide = batch.isWaiting || batch.isUploading

    val fill by animateColorAsState(
        targetValue = when {
            batch.isUploading -> colours.primaryContainer
            batch.isFinished -> colours.primary
            else -> colours.surface.copy(alpha = 0.8f)
        },
        label = "uploadPillFill"
    )
    val outline by animateColorAsState(
        targetValue = when {
            batch.isWaiting || batch.isUploading -> colours.primary.copy(alpha = 0.4f)
            batch.isFinished -> colours.primary
            else -> colours.outlineVariant
        },
        label = "uploadPillOutline"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .growsIntoPage(GrowButton.UPLOAD, outline)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, outline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = when {
                    batch.isWaiting -> "Upload music, ${batch.files.size} waiting to start"
                    batch.isUploading -> "Uploading, $percent percent"
                    batch.isFinished -> "Upload finished, see results"
                    else -> "Upload music"
                }
            }
            .animateContentSize()
            .height(48.dp)
            .widthIn(min = 48.dp)
            .padding(start = if (isWide) 11.dp else 0.dp, end = if (isWide) 16.dp else 0.dp)
    ) {
        if (batch.isUploading) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .progressRing({ fraction }, width = 4.dp, colour = colours.primary, track = colours.primary.copy(alpha = 0.25f))
            )
            PillText("$percent%", colours.onPrimaryContainer)
        } else {
            val tint = when {
                batch.isWaiting -> colours.primary
                batch.isFinished -> colours.onPrimary
                else -> colours.onBackground
            }
            Icon(
                painter = painterResource(if (batch.isFinished) R.drawable.tick else R.drawable.nav_upload),
                contentDescription = null,
                tint = tint,
                modifier = if (batch.isFinished) Modifier.size(24.dp)
                else Modifier.travelsToTitle(GrowButton.UPLOAD, tint).size(20.dp)
            )
            if (batch.isWaiting) PillText("${batch.files.size}", colours.onBackground)
        }
    }
}

@Composable
private fun PillText(text: String, colour: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
        fontWeight = FontWeight.SemiBold,
        color = colour,
        maxLines = 1,
        // The button already says this
        modifier = Modifier.clearAndSetSemantics { }
    )
}

/** A ring that fills up clockwise from the top. */
internal fun Modifier.progressRing(fraction: () -> Float, width: Dp, colour: Color, track: Color): Modifier =
    drawBehind {
        val stroke = width.toPx()
        val topLeft = Offset(stroke / 2, stroke / 2)
        val arc = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = track,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arc,
            style = Stroke(stroke)
        )
        val filled = fraction()
        if (filled > 0f) drawArc(
            color = colour,
            startAngle = -90f,
            sweepAngle = 360f * filled,
            useCenter = false,
            topLeft = topLeft,
            size = arc,
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
    }
