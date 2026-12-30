package dev.glade.launcher

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

internal fun Appearance.animateLaunch() =
    launchZoom && motion != Motion.OFF && ValueAnimator.areAnimatorsEnabled()

internal val Appearance.launchMillis: Int
    get() = motion.duration(launchDuration.coerceIn(140, 320))

internal class Flight(val id: String, val anchor: LaunchAnchor, val style: Appearance, val start: Float) {
    var progress by mutableFloatStateOf(start)
    var opacity by mutableFloatStateOf(1f)
}

internal class Departure(id: String, anchor: LaunchAnchor, style: Appearance, val open: (Boolean) -> Boolean) {
    val flight = Flight(id, anchor, style, 0f)
    var dispatched by mutableStateOf(false)
}

/** Two independent tracks. Only the outgoing track can issue an Intent.
 * A Home press may interrupt an opening and a new tap may overlap a return.
 * Nothing is persisted across process death or across launcher windows.
 */
internal class LaunchMotion {
    var hosted = false
    var outgoing by mutableStateOf<Departure?>(null)
    var returning by mutableStateOf<Flight?>(null)
    private var away: Flight? = null

    val depth: Float get() = maxOf(
        outgoing?.flight?.let { launchDepth(it.progress) * it.opacity } ?: 0f,
        returning?.let { launchDepth(it.progress) * it.opacity } ?: 0f
    )

    fun cancelPending() {
        if (outgoing?.dispatched == false) outgoing = null
    }

    fun pause() {
        cancelPending()
        returning = null
        // Keep only the original artwork, never the action, while another app is active.
        away = outgoing?.flight?.takeIf { it.style.returnMotion }
    }

    fun resume(scene: MotionScene) {
        val prior = away
        away = null
        outgoing = null
        if (prior != null && prior.style.animateLaunch()) {
            val current = scene.anchors.find(prior.id, null) ?: prior.anchor
            returning = Flight(prior.id, current, prior.style, prior.progress).also {
                it.opacity = prior.opacity
            }
        }
    }

    fun clear() {
        hosted = false
        away = null
        outgoing = null
        returning = null
    }
}

@Composable
internal fun LaunchHost(scene: MotionScene, homeRequest: Int) {
    val motion = scene.motion
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalActivity.current
    DisposableEffect(lifecycle, motion) {
        motion.hosted = true
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> motion.pause()
                Lifecycle.Event.ON_STOP -> motion.outgoing = null
                Lifecycle.Event.ON_RESUME -> motion.resume(scene)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            motion.clear()
        }
    }
    DisposableEffect(homeRequest) {
        motion.cancelPending()
        onDispose { }
    }
    val outgoing = motion.outgoing
    val returning = motion.returning
    BackHandler(enabled = outgoing != null && !outgoing.dispatched) { motion.cancelPending() }

    // Do not block hit testing during the return. The next icon starts its
    // own expansion while the previous one completes underneath it.
    if (returning != null) {
        FlightLayer(returning, returning = true)
        LaunchedEffect(returning) {
            val duration = returning.style.launchMillis
            animate(returning.progress, 0f, animationSpec = tween(duration, easing = LinearEasing)) { t, _ ->
                returning.progress = t
            }
            if (motion.returning === returning) motion.returning = null
        }
    }
    if (outgoing != null) {
        val flight = outgoing.flight
        FlightLayer(flight, returning = false)
        LaunchedEffect(outgoing) {
            val duration = flight.style.launchMillis
            animate(0f, 1f, animationSpec = tween(duration, easing = LinearEasing)) { time, _ ->
                flight.progress = time
                // Start the real task during the first third. Its window fades
                // in concurrently with wallpaper, icon, dock and grid motion.
                if (time >= .28f && motion.outgoing === outgoing && !outgoing.dispatched) {
                    if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                        outgoing.dispatched = true
                        if (!outgoing.open(true)) motion.outgoing = null
                    } else motion.outgoing = null
                }
            }
            // In a normal handoff Home pauses while the target window is
            // becoming visible. Keep the last frame until ON_STOP or ON_RESUME
            // so a slow first draw cannot reveal the desktop between windows.
            // In split screen or when Home stays resumed we must release it here.
            delay(65)
            fun retireHere() = lifecycle.currentState == Lifecycle.State.RESUMED ||
                activity?.isInMultiWindowMode == true
            if (motion.outgoing !== outgoing || !retireHere()) return@LaunchedEffect
            animate(1f, 0f, animationSpec = tween(90)) { a, _ ->
                if (retireHere()) flight.opacity = a
            }
            if (motion.outgoing === outgoing && retireHere()) motion.outgoing = null
        }
    }
}
