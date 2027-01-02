package com.tejasnair.apollo.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// A sheet that slides up from the bottom, drawn by the app itself. Material's own sheet opens in another
// window, which can't grow into the player or have a cover fly out of it smoothly.

/** How dark a sheet makes the app behind it. */
internal const val SHEET_SCRIM = 0.32f

private const val HIDE_MILLIS = 240
private const val FLING_DP_PER_SECOND = 700f

/** Draws sheets over the whole app, including the dock, for pages that are further down. */
@Stable
class SheetHost {
    private val sheets = mutableStateListOf<@Composable () -> Unit>()

    /** Screen readers should leave the rest of the app alone while there is one. */
    val isOpen: Boolean get() = sheets.isNotEmpty()

    /** Goes on top of everything else in the app. */
    @Composable
    fun Sheets() {
        sheets.forEach { sheet -> key(sheet) { sheet() } }
    }

    internal fun add(sheet: @Composable () -> Unit) {
        sheets.add(sheet)
    }

    internal fun remove(sheet: @Composable () -> Unit) {
        sheets.remove(sheet)
    }
}

val LocalSheetHost = staticCompositionLocalOf<SheetHost?> { null }

/** Shows [content] over the whole app for as long as this is here, with the theme it has here. */
@Composable
internal fun OverApp(content: @Composable () -> Unit) {
    val host = LocalSheetHost.current ?: return
    val locals by rememberUpdatedState(currentCompositionLocalContext)
    val current by rememberUpdatedState(content)
    DisposableEffect(host) {
        val sheet: @Composable () -> Unit = { CompositionLocalProvider(locals) { current() } }
        host.add(sheet)
        onDispose { host.remove(sheet) }
    }
}

@Stable
internal class AppSheetState {
    /** How far down the sheet is, from 0 when it is open to 1 when it is out of sight. */
    var hidden by mutableFloatStateOf(1f)
        private set
    var heightPx = 1f

    private val mutex = MutatorMutex()

    val draggable = DraggableState { delta -> hidden = (hidden + delta / heightPx).coerceIn(0f, 1f) }

    suspend fun show() = mutex.mutate {
        val slide = spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, 0.0005f)
        animate(hidden, 0f, animationSpec = slide) { value, _ -> hidden = value }
    }

    suspend fun hide() = mutex.mutate {
        animate(hidden, 1f, animationSpec = tween(HIDE_MILLIS, easing = FastOutLinearInEasing)) { value, _ -> hidden = value }
    }

    /** Stops where it is, for a finger to take over. */
    suspend fun hold() = mutex.mutate { }

    /** Follows a back gesture down a little. */
    suspend fun previewBack(progress: Float) = mutex.mutate { hidden = progress * 0.12f }
}

/** Whether a sheet that is let go here closes. */
internal fun shouldHideSheet(hidden: Float, velocityDpPerSecond: Float): Boolean =
    velocityDpPerSecond > FLING_DP_PER_SECOND || hidden > 0.4f && velocityDpPerSecond > -FLING_DP_PER_SECOND

/**
 * The sheet. [onClose] is asked for when it is swiped down, or for a tap outside or going back, unless
 * [isClosing]. While [isAway], it leaves taps to whatever has opened behind it. [title] is for screen readers.
 */
@Composable
internal fun AppSheet(
    state: AppSheetState,
    title: String,
    colour: Color,
    contentColour: Color,
    corner: Dp,
    isClosing: Boolean,
    isAway: Boolean,
    onClose: () -> Unit,
    background: @Composable BoxScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val close by rememberUpdatedState(onClose)

    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(state) {
        focusManager.clearFocus()
        keyboard?.hide()
        state.show()
    }

    PredictiveBackHandler(enabled = !isClosing) { gesture ->
        try {
            gesture.collect { event -> state.previewBack(event.progress) }
            close()
        } catch (e: CancellationException) {
            scope.launch { state.show() }
            throw e
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val scrim = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = SHEET_SCRIM * (1f - state.hidden)) }
        Spacer(
            if (isAway) scrim else scrim
                .pointerInput(Unit) { detectTapGestures { close() } }
                .semantics {
                    contentDescription = "Close"
                    onClick { close(); true }
                }
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .graphicsLayer { translationY = state.hidden * size.height }
                .onSizeChanged { state.heightPx = it.height.toFloat().coerceAtLeast(1f) }
                .semantics { paneTitle = title }
                .draggable(
                    state = state.draggable,
                    orientation = Orientation.Vertical,
                    enabled = !isClosing,
                    onDragStarted = { state.hold() },
                    onDragStopped = { velocity ->
                        if (shouldHideSheet(state.hidden, velocity / density)) close() else state.show()
                    }
                )
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                        clip = true
                    }
                    .drawBehind { drawRect(colour) },
                content = background
            )
            CompositionLocalProvider(LocalContentColor provides contentColour) {
                Column(modifier = Modifier.navigationBarsPadding(), content = content)
            }
        }
    }
}
