package dev.glade.launcher

import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal class MotionScene {
    private var last: Pair<String, Rect>? = null
    var folderOrigin: Rect? = null
    var launching by mutableStateOf(false)

    fun mark(id: String, coordinates: LayoutCoordinates?, folder: Boolean = false) {
        val bounds = coordinates?.takeIf { it.isAttached }?.boundsInRoot()?.takeUnless { it.isEmpty }
        if (folder) folderOrigin = bounds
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

// Use ordinary ActivityOptions. The platform decides whether to honor a launcher
// transition. No screenshots of other apps or special system permissions are used.
@Composable
internal fun launchHandler(model: LauncherViewModel): (AppEntry) -> Unit {
    val context = LocalContext.current
    val view = LocalView.current
    val scene = LocalScene.current
    val style = LocalAppearance.current
    return { entry ->
        val origin = scene.consume(entry.id)
        val animate = style.launchZoom && style.motion != Motion.OFF && origin != null && view.isAttachedToWindow
        val options = if (animate) {
            ActivityOptions.makeScaleUpAnimation(view,
                origin.left.roundToInt(), origin.top.roundToInt(), origin.width.roundToInt().coerceAtLeast(1),
                origin.height.roundToInt().coerceAtLeast(1)).toBundle()
        } else null
        val intent = Intent.makeMainActivity(entry.component).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )
        if (context.open(intent, options)) {
            scene.launching = animate
            model.launched(entry.id)
        }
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
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, scene) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) scene.launching = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(scene.launching) {
        if (scene.launching) {
            delay(1000)
            scene.launching = false
        }
    }
    val target = when {
        style.motion == Motion.OFF || style.transition == Transition.FADE -> 0f
        scene.launching -> .85f
        folder -> 1f
        overlay -> .6f
        else -> 0f
    }
    val depth = animateFloatAsState(target * style.backgroundDepth / 100f, style.response(220), label = "Depth")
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
