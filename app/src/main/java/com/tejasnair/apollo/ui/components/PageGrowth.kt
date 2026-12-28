package com.tejasnair.apollo.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.tejasnair.apollo.ui.navigation.BACK_DELAY_MILLIS
import com.tejasnair.apollo.ui.navigation.GROW_DELAY_MILLIS
import com.tejasnair.apollo.ui.navigation.GROW_MILLIS
import com.tejasnair.apollo.ui.navigation.SETTINGS_ROUTE
import com.tejasnair.apollo.ui.navigation.UPLOAD_ROUTE
import kotlin.math.pow

// Upload and Settings open by growing out of their buttons on Home, and shrink back into them. The page
// is always at its full size, and only the part of it inside the growing outline is drawn. That way it
// isn't laid out again with every frame.

/** The buttons on Home that grow into a page. */
internal enum class GrowButton(val route: String) {
    UPLOAD(UPLOAD_ROUTE),
    UPLOAD_WHEN_EMPTY(UPLOAD_ROUTE),
    SETTINGS(SETTINGS_ROUTE)
}

/** Where an icon is on the screen. */
private class IconPlace(val bounds: Rect, val tint: Color)

/** Where a button is on the screen. Both are kept up to date, as the upload button changes shape. */
private class ButtonPlace {
    var bounds: Rect? = null
    var outline by mutableStateOf(Color.Transparent)
    var isOnScreen = false

    /** Null while the button has no icon that the page has too. */
    var icon by mutableStateOf<IconPlace?>(null)
}

/** Which page was opened by which button, and how far it has grown. */
@Stable
internal class PageGrowth {
    private val places = GrowButton.entries.associateWith { ButtonPlace() }
    private val openedBy = mutableStateMapOf<String, GrowButton>()
    private val pages = mutableStateMapOf<String, State<Float>>()

    fun openFrom(button: GrowButton) {
        openedBy[button.route] = button
    }

    /**
     * For opening a page without its button, such as from a notification. Any others that are open slide
     * from then on too, because it isn't Home that they move to or from.
     */
    fun forgetButtons() = openedBy.clear()

    fun isFromButton(route: String?): Boolean = route in openedBy

    fun register(route: String, grown: State<Float>) {
        pages[route] = grown
    }

    fun unregister(route: String, grown: State<Float>) {
        if (pages[route] === grown) pages.remove(route)
    }

    fun isMoving(route: String): Boolean =
        isFromButton(route) && pages[route]?.value.let { it != null && it > 0f && it < 1f }

    private fun placeOf(button: GrowButton) = places.getValue(button)

    private fun startOf(route: String): ButtonPlace? {
        val opener = placeOf(openedBy[route] ?: return null)
        if (opener.isOnScreen) return opener
        // The first upload fills Home, so its button may be gone. The one in the header is still there
        return GrowButton.entries.filter { it.route == route }.map(::placeOf).find { it.isOnScreen } ?: opener
    }

    fun boundsOf(route: String): Rect? = startOf(route)?.bounds
    fun outlineOf(route: String): Color = startOf(route)?.outline ?: Color.Transparent
    fun iconBoundsOf(route: String): Rect? = startOf(route)?.icon?.bounds
    fun iconTintOf(route: String): Color = startOf(route)?.icon?.tint ?: Color.Transparent

    fun setButton(button: GrowButton, bounds: Rect) {
        placeOf(button).bounds = bounds
    }

    fun setOutline(button: GrowButton, outline: Color) {
        placeOf(button).outline = outline
    }

    fun setOnScreen(button: GrowButton, isOnScreen: Boolean) {
        placeOf(button).isOnScreen = isOnScreen
    }

    fun setIcon(button: GrowButton, bounds: Rect?, tint: Color) {
        placeOf(button).icon = bounds?.let { IconPlace(it, tint) }
    }
}

/** The page's own icon, which the button's icon travels to. */
@Stable
private class GrownPage(val route: String, val growth: PageGrowth) {
    var iconRes by mutableStateOf<Int?>(null)
    var icon: LayoutCoordinates? = null
    var iconTint by mutableStateOf(Color.Transparent)

    /** The page before it is scaled, which its icon is measured from. */
    var content: LayoutCoordinates? = null

    val iconBounds: Rect?
        get() {
            val content = content?.takeIf { it.isAttached } ?: return null
            val icon = icon?.takeIf { it.isAttached } ?: return null
            return Rect(content.localPositionOf(icon, Offset.Zero), icon.size.toSize())
        }

    val isIconTravelling: Boolean
        get() = growth.isMoving(route) && iconBounds != null && growth.iconBoundsOf(route) != null
}

internal val LocalPageGrowth = staticCompositionLocalOf<PageGrowth?> { null }
private val LocalGrownPage = staticCompositionLocalOf<GrownPage?> { null }

private fun LayoutCoordinates.placeInRoot() = Rect(positionInRoot(), size.toSize())

/** Goes on a button that grows into its page, before its size. [outline] is the colour of its edge. */
@Composable
internal fun Modifier.growsIntoPage(button: GrowButton, outline: Color): Modifier {
    val growth = LocalPageGrowth.current ?: return this
    SideEffect { growth.setOutline(button, outline) }
    DisposableEffect(growth, button) {
        growth.setOnScreen(button, true)
        onDispose { growth.setOnScreen(button, false) }
    }
    return onGloballyPositioned { growth.setButton(button, it.placeInRoot()) }
}

/** Goes on the icon in that button, to have it travel to the page's title. */
@Composable
internal fun Modifier.travelsToTitle(button: GrowButton, tint: Color): Modifier {
    val growth = LocalPageGrowth.current ?: return this
    DisposableEffect(growth, button) {
        onDispose { growth.setIcon(button, null, Color.Transparent) }
    }
    return onGloballyPositioned { growth.setIcon(button, it.placeInRoot(), tint) }
        // The page draws it while it travels
        .graphicsLayer { alpha = if (growth.isMoving(button.route)) 0f else 1f }
}

/** Goes on the icon beside a page's title, where the button's icon lands. */
@Composable
internal fun Modifier.landsFromButton(iconRes: Int, tint: Color): Modifier {
    val page = LocalGrownPage.current ?: return this
    SideEffect {
        page.iconRes = iconRes
        page.iconTint = tint
    }
    return onGloballyPositioned { page.icon = it }
        .graphicsLayer { alpha = if (page.isIconTravelling) 0f else 1f }
}

/** Goes around a page that a button on Home can grow into. */
@Composable
internal fun AnimatedVisibilityScope.GrowingPage(route: String, growth: PageGrowth, content: @Composable () -> Unit) {
    val page = remember(route, growth) { GrownPage(route, growth) }
    val grown = transition.animateFloat(
        transitionSpec = {
            if (!growth.isFromButton(route)) snap() else tween(
                durationMillis = GROW_MILLIS,
                delayMillis = when {
                    EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible -> GROW_DELAY_MILLIS
                    // Home only has to be built again if the page had finished opening
                    initialState == EnterExitState.Visible -> BACK_DELAY_MILLIS
                    else -> 0
                },
                easing = GrowEasing
            )
        },
        label = "pageGrowth"
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }

    DisposableEffect(growth, route, grown) {
        growth.register(route, grown)
        onDispose { growth.unregister(route, grown) }
    }

    val background = MaterialTheme.colorScheme.background
    val icon = page.iconRes?.let { painterResource(it) }
    val path = remember { Path() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Stops taps reaching Home, which is still underneath while this grows
            .pointerInput(Unit) { }
            .drawWithContent {
                val progress = grown.value
                val button = growth.boundsOf(route)
                if (progress >= 1f || !growth.isFromButton(route) || button == null) {
                    drawContent()
                    return@drawWithContent
                }

                val whole = Rect(Offset.Zero, size)
                val upright = lerp(button, whole, progress)
                val sideways = lerp(button, whole, widthProgress(progress))
                val shown = Rect(sideways.left, upright.top, sideways.right, upright.bottom)
                val corner = growingCorner(progress, button.minDimension / 2, 36.dp.toPx())
                    .coerceAtMost(shown.minDimension / 2)

                // Dims Home, so the page looks like it is coming up off it
                drawRect(Color.Black, alpha = 0.45f * progress)
                path.rewind()
                path.addRoundRect(RoundRect(shown, CornerRadius(corner)))
                clipPath(path) {
                    drawRect(background, alpha = backgroundAlpha(progress))
                    this@drawWithContent.drawContent()

                    val from = growth.iconBoundsOf(route)
                    val to = page.iconBounds
                    if (icon != null && from != null && to != null) {
                        val place = lerp(from, to, progress)
                        val tint = lerp(growth.iconTintOf(route), page.iconTint, progress)
                        translate(place.left, place.top) {
                            with(icon) { draw(Size(place.width, place.height), colorFilter = ColorFilter.tint(tint)) }
                        }
                    }
                }
                drawPath(path, growth.outlineOf(route), alpha = outlineAlpha(progress), style = Stroke(1.dp.toPx()))
            }
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    val progress = grown.value
                    if (progress >= 1f || !growth.isFromButton(route)) return@graphicsLayer
                    alpha = contentAlpha(progress)
                    // Grows a little with the outline, from the same place
                    val scale = between(0.9f, 1f, progress)
                    scaleX = scale
                    scaleY = scale
                    growth.boundsOf(route)?.let {
                        transformOrigin = TransformOrigin(it.center.x / size.width, it.center.y / size.height)
                    }
                }
                .onGloballyPositioned { page.content = it }
        ) {
            CompositionLocalProvider(LocalGrownPage provides page, content = content)
        }
    }
}

/** Gathers speed quickly, then takes its time settling. */
private val GrowEasing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/** The width runs a little ahead of the height, so the button opens out before it stretches down. */
internal fun widthProgress(progress: Float): Float = 1f - (1f - progress).pow(1.7f)

/** From the [button]'s corner to a rounder one while the page is moving, then square at the edges of the screen. */
internal fun growingCorner(progress: Float, button: Float, moving: Float): Float =
    between(button, moving, smooth(within(progress, 0f, 0.3f))) * (1f - smooth(within(progress, 0.8f, 1f)))

private fun smooth(progress: Float) = progress * progress * (3f - 2f * progress)

/** How far [progress] has got from [start] to [end], from 0 to 1. */
private fun within(progress: Float, start: Float, end: Float) = ((progress - start) / (end - start)).coerceIn(0f, 1f)

/** Covers the button and Home early on, so they don't show through the page. */
internal fun backgroundAlpha(progress: Float): Float = within(progress, 0f, 0.12f)

/** The page fades in once there is some room for it. */
internal fun contentAlpha(progress: Float): Float = smooth(within(progress, 0.12f, 0.55f))

/** Gone by the time the outline reaches the edges of the screen. */
internal fun outlineAlpha(progress: Float): Float = 1f - within(progress, 0.6f, 1f)
