package dev.glade.launcher

import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
import android.window.SplashScreen
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal class MotionScene {
    private var last: Pair<String, Rect>? = null
    var folderOrigin: Rect? = null
    val anchors = LaunchAnchors()
    val motion = LaunchMotion()

    fun mark(id: String, coordinates: LayoutCoordinates?, folder: Boolean = false) {
        val bounds = coordinates?.takeIf { it.isAttached }?.boundsInRoot()?.takeUnless { it.isEmpty }
        if (folder) folderOrigin = bounds
        anchors.mark(id, coordinates)
        last = bounds?.let { id to it }
    }

    fun consume(id: String): Rect? {
        val source = last
        last = null
        return source?.takeIf { it.first == id }?.second
    }
}

internal val LocalScene = staticCompositionLocalOf { MotionScene() }
internal val LocalDepth = compositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

internal val Appearance.damping: Float
    get() = 1f - .36f * springiness.coerceIn(0, 100) / 100f

internal fun Appearance.response(ms: Int, opening: Boolean = true): FiniteAnimationSpec<Float> = when {
    motion == Motion.OFF -> snap()
    transition == Transition.FLUID && opening -> spring(dampingRatio = damping,
        stiffness = if (motion == Motion.FAST) 950f else 370f)
    else -> tween(motion.duration(ms), easing = if (opening) LinearOutSlowInEasing else FastOutSlowInEasing)
}

internal fun Appearance.drawerEnter(): EnterTransition {
    if (motion == Motion.OFF) return EnterTransition.None
    val fade = fadeIn(tween(motion.duration(155)))
    return when (transition) {
        Transition.FADE -> fade
        Transition.SLIDE -> fade + slideInVertically(tween(motion.duration(300))) { it }
        Transition.FLUID -> fade + scaleIn(response(330), .79f, TransformOrigin(.5f, 1f)) +
            slideInVertically(spring(damping, if (motion == Motion.FAST) 990f else 410f)) { it / 5 }
    }
}

internal fun Appearance.drawerExit(): ExitTransition {
    if (motion == Motion.OFF) return ExitTransition.None
    val fade = fadeOut(tween(motion.duration(175)))
    return when (transition) {
        Transition.FADE -> fade
        Transition.SLIDE -> fade + slideOutVertically(tween(motion.duration(230))) { it }
        Transition.FLUID -> fade + scaleOut(response(220, false), .77f, TransformOrigin(.5f, 1f)) +
            slideOutVertically(tween(motion.duration(210))) { it / 6 }
    }
}

// Snapshot the tapped artwork before its row, drawer or folder leaves composition.
// Standalone assist finishes immediately and intentionally uses an ordinary launch.
@Composable
internal fun launchHandler(model: LauncherViewModel): (AppEntry) -> Unit {
    val context = LocalContext.current
    val view = LocalView.current
    val scene = LocalScene.current
    val style = LocalAppearance.current
    return launch@{ entry ->
        val tile = scene.consume(entry.id)
        val motion = scene.motion
        if (motion.outgoing != null) return@launch
        val anchor = if (motion.hosted && view.isAttachedToWindow && style.animateLaunch()) {
            scene.anchors.find(entry.id, tile) ?: tile?.let { LaunchAnchor(it, null) }
        } else null
        val intent = Intent.makeMainActivity(entry.component).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )
        fun open(animated: Boolean): Boolean {
            val options = if (animated) {
                // The Compose layer owns all geometry. Moving the Android
                // window again restarts the zoom / slide on top of that layer.
                ActivityOptions.makeCustomAnimation(
                    context, R.anim.terrak_dissolve, R.anim.terrak_hold
                ).apply {
                    // We already showed the icon. Avoid a second animated splash
                    // icon on cold starts where Android allows that choice.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR)
                    }
                }.toBundle()
            } else null
            return context.open(intent, options).also { ok -> if (ok) model.launched(entry.id) }
        }
        if (anchor == null) open(false)
        else motion.outgoing = Departure(entry.id, anchor, style, ::open)
    }
}

@Composable
internal fun rememberLauncher(entry: AppEntry?, model: LauncherViewModel): () -> Unit {
    val launch = launchHandler(model)
    return { if (entry != null) launch(entry) }
}

@Composable
internal fun SceneLayers(overlay: Boolean, folder: Boolean, content: @Composable () -> Unit) {
    val scene = LocalScene.current
    val style = LocalAppearance.current
    val target = when {
        style.motion == Motion.OFF || style.transition == Transition.FADE -> 0f
        folder -> 1f
        overlay -> .6f
        else -> 0f
    }
    val resting = animateFloatAsState(target, style.response(220), label = "Depth")
    val amount = style.backgroundDepth / 100f
    // Each layer reads the same frame clock. A new launch can overtake a
    // returning icon without first resetting the desktop to its resting size.
    val depth = remember(scene, amount, resting) {
        derivedStateOf { maxOf(resting.value, scene.motion.depth) * amount }
    }
    CompositionLocalProvider(LocalDepth provides depth, content = content)
}

// Read animation progress inside the render layer, without recomposing the grid
// and without hosting a second copy of any Android widget during a transition.
internal fun Modifier.depthLayer(progress: State<Float>, wallpaper: Boolean) = graphicsLayer {
    val fraction = progress.value.coerceIn(0f, 1f)
    val scale = if (wallpaper) 1f + .115f * fraction else 1f - .085f * fraction
    scaleX = scale
    scaleY = scale
    if (!wallpaper) alpha = 1f - fraction * .32f
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && wallpaper) {
        val radius = (fraction * 8.dp.toPx()).roundToInt().toFloat()
        renderEffect = if (radius > 0) BlurEffect(radius, radius, TileMode.Clamp) else null
    }
}
