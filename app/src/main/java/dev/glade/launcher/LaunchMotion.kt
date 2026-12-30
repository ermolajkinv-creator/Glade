package dev.glade.launcher

import android.animation.ValueAnimator
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal fun Appearance.animateLaunch() =
    launchZoom && motion != Motion.OFF && ValueAnimator.areAnimatorsEnabled()

internal val Appearance.launchMillis: Int
    get() = motion.duration(launchDuration.coerceIn(140, 320))

internal class Flight(val id: String, val anchor: LaunchAnchor, val style: Appearance, val start: Float) {
    var progress by mutableFloatStateOf(start)
    var opacity by mutableFloatStateOf(1f)
}

/** The tap dispatches synchronously. These two tracks contain only artwork.
 * A Home press may interrupt an opening and a new tap may overlap a return.
 * Nothing is persisted across process death or across launcher windows.
 */
internal class LaunchMotion {
    var hosted = false
    var outgoing by mutableStateOf<Flight?>(null)
    var returning by mutableStateOf<Flight?>(null)
    private var away: Flight? = null
    private var lastId: String? = null
    private var lastTap = 0L

    val depth: Float get() = maxOf(
        outgoing?.let { launchDepth(it.progress) * it.opacity } ?: 0f,
        returning?.let { launchDepth(it.progress) * it.opacity } ?: 0f
    )

    // Compose can miss a frame under load. Never schedule an Intent on its clock.
    fun launch(id: String, flight: Flight?, now: Long, open: () -> Boolean) {
        // Debounce only the same shortcut, even when animations are disabled.
        // Never block a different target or carry a cooldown across Home.
        if (lastId == id && now - lastTap < 160L) return
        lastId = id
        lastTap = now
        outgoing = flight
        if (!open()) {
            lastId = null
            outgoing = null
        }
    }

    fun pause() {
        returning = null
        away = outgoing?.takeIf { it.style.returnMotion }
    }

    fun stop() {
        // Once completely covered, Android supplies its own transition back to
        // Home. Settle the icon locally instead of painting a second full splash.
        away?.let { it.progress = minOf(it.progress, .18f) }
        outgoing = null
    }

    fun resume(scene: MotionScene) {
        lastId = null
        val prior = away
        away = null
        outgoing = null
        if (prior != null && prior.progress > 0f && prior.style.animateLaunch()) {
            val current = scene.anchors.find(prior.id, null) ?: prior.anchor
            returning = Flight(prior.id, current, prior.style, prior.progress).also {
                it.opacity = prior.opacity
            }
        }
    }

    fun clear() {
        hosted = false
        lastId = null
        away = null
        outgoing = null
        returning = null
    }
}

@Composable
internal fun LaunchHost(scene: MotionScene) {
    val motion = scene.motion
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalActivity.current
    DisposableEffect(lifecycle, motion) {
        motion.hosted = true
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> motion.pause()
                Lifecycle.Event.ON_STOP -> motion.stop()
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
    val outgoing = motion.outgoing
    val returning = motion.returning

    // Do not block hit testing during the return. The next icon starts its
    // own expansion while the previous one completes underneath it.
    if (returning != null) {
        FlightLayer(returning, returning = true)
        LaunchedEffect(returning) {
            val duration = (returning.style.launchMillis * returning.start.coerceAtLeast(.5f)).toInt()
            animate(returning.progress, 0f, animationSpec = tween(duration, easing = LinearEasing)) { t, _ ->
                returning.progress = t
            }
            if (motion.returning === returning) motion.returning = null
        }
    }
    if (outgoing != null) {
        val flight = outgoing
        FlightLayer(flight, returning = false)
        LaunchedEffect(outgoing) {
            val duration = flight.style.launchMillis
            animate(0f, 1f, animationSpec = tween(duration, easing = LinearEasing)) { time, _ ->
                if (motion.outgoing === flight) flight.progress = time
            }
            // In a normal handoff Home pauses while the target window is
            // becoming visible. Keep the last frame until ON_STOP or ON_RESUME
            // so a slow first draw cannot reveal the desktop between windows.
            // In split screen or when Home stays resumed we must release it here.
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
