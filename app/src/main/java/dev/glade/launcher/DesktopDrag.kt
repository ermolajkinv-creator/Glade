package dev.glade.launcher

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal data class Held(val key: String, val source: Int? = null, val folder: Boolean = false)
internal data class DropGrid(val origin: Offset, val width: Int, val rowHeight: Int,
                             val columns: Int, val rows: Int) {
    fun cell(point: Offset): Int? {
        val x = point.x - origin.x
        val y = point.y - origin.y
        if (x < 0 || y < 0 || x >= width || y >= rowHeight * rows) return null
        return ((y / rowHeight).toInt() * columns + (x * columns / width).toInt())
            .takeIf { it in 0 until MAX_CELLS }
    }
}

internal class DesktopDrag {
    var held by mutableStateOf<Held?>(null)
    val moving get() = held != null
    var point by mutableStateOf(Offset.Zero)
    var grid by mutableStateOf<DropGrid?>(null)
    var viewport by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    val target by derivedStateOf {
        if (moving && viewport.contains(point)) grid?.cell(point) else null
    }
    var onDrop: (Held, Int?) -> Unit = { _, _ -> }
    var onCancel: () -> Unit = {}

    fun end() {
        val source = held ?: return
        val at = target
        held = null
        onDrop(source, at)
    }

    fun cancel() {
        held = null
        onCancel()
    }
}

private class Anchor { var coordinates: LayoutCoordinates? = null }

/** Use root space for the complete gesture. The grid may scroll while the finger stays still. */
internal fun Modifier.desktopGesture(
    drag: DesktopDrag, item: Held, click: () -> Unit, menu: () -> Unit
): Modifier = composed {
    val anchor = remember { Anchor() }
    val feedback = LocalHapticFeedback.current
    val currentMenu by rememberUpdatedState(menu)
    val more = stringResource(R.string.actions)
    val source = remember { MutableInteractionSource() }
    val scene = LocalScene.current
    val style = LocalAppearance.current
    val bounce = if (style.iconBounce && style.motion != Motion.OFF) {
        val pressed by source.collectIsPressedAsState()
        val scale by animateFloatAsState(if (pressed) .91f else 1f,
            spring(dampingRatio = if (pressed) 1f else style.damping,
                stiffness = if (style.motion == Motion.FAST) 1600f else 820f), label = "Press")
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
    } else Modifier
    this.onGloballyPositioned { anchor.coordinates = it }
        .then(bounce)
        .clickable(interactionSource = source, indication = LocalIndication.current) {
            scene.mark(item.key, anchor.coordinates, item.folder)
            click()
        }
        .semantics { onLongClick(more) { currentMenu(); true } }
        .pointerInput(item, drag, style.haptic, style.lockLayout) {
            var start = Offset.Zero
            var translated = false
            detectDragGesturesAfterLongPress(
                onDragStart = { pos ->
                    start = pos
                    translated = false
                    if (style.haptic) feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDrag = { change, _ ->
                    if (!style.lockLayout && !translated && (change.position - start).getDistance() > 5.dp.toPx()) {
                        translated = true
                        drag.held = item
                    }
                    val coords = anchor.coordinates
                    if (translated && drag.held == item && coords?.isAttached == true) {
                        drag.point = coords.localToRoot(change.position)
                    }
                },
                onDragEnd = {
                    if (!translated) currentMenu()
                    else if (drag.held == item) drag.end()
                },
                onDragCancel = { if (drag.held == item) drag.cancel() }
            )
        }
}

@Composable
internal fun DragPreview(drag: DesktopDrag, state: LauncherState, model: LauncherViewModel) {
    val held = drag.held ?: return
    val icon = state.apps.firstOrNull { it.id == held.key }
    val scale = remember { Animatable(.84f) }
    val duration = LocalAppearance.current.motion.duration(155)
    LaunchedEffect(held) { scale.animateTo(1.12f, tween(duration)) }
    val appearance = LocalAppearance.current
    val edge = (appearance.size + 12).dp
    Box(Modifier.offset {
        IntOffset(drag.point.x.roundToInt() - edge.roundToPx() / 2,
            (drag.point.y.roundToInt() - (edge + 16.dp).roundToPx()).coerceAtLeast(0))
    }.size(edge).graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        shadowElevation = 12.dp.toPx()
        shape = appearance.panelShape()
    }.background(MaterialTheme.colorScheme.surfaceContainer, appearance.panelShape()),
        contentAlignment = Alignment.Center) {
        if (held.folder) {
            val item = state.desktop.cells[held.source]
            if (item != null) FolderIcon(item, state.apps.associateBy { it.id }, model)
        } else if (icon != null) AppIcon(icon, model, null, registerLaunch = false)
    }
}
