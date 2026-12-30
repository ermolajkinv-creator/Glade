package dev.glade.launcher

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

// Use the available pane, not the physical display. Keep enough room for
// search, a row of recent apps and a scrollable grid on a narrow cover screen.
internal fun drawerFraction(width: Float, height: Float, enabled: Boolean): Float {
    if (!enabled || width >= 600f || height < 560f || height < width * 1.35f) return 1f
    return maxOf(.62f, minOf(.78f, 496f / height))
}

@Composable
internal fun DrawerSheet(
    surface: Color, contentColor: Color, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    val style = LocalAppearance.current
    val currentDismiss by rememberUpdatedState(dismiss)
    var expanded by rememberSaveable { mutableStateOf(false) }
    var pull by remember { mutableFloatStateOf(0f) }
    val follow by animateFloatAsState(pull, if (pull == 0f) style.response(160) else snap(), label = "Pull")
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
        val compact = drawerFraction(maxWidth.value, maxHeight.value, style.reachDrawer && !typing)
        val resizable = compact < 1f
        val fraction by animateFloatAsState(
            if (expanded) 1f else compact,
            if (typing || !resizable) snap() else tween(style.motion.duration(205)), label = "Drawer height"
        )
        if (resizable) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(.24f))
                .clickable(onClickLabel = stringResource(R.string.hide_drawer), onClick = dismiss))
        }
        Surface(Modifier.fillMaxWidth().fillMaxHeight(fraction).graphicsLayer {
            translationY = follow
            scaleX = 1f - .04f * (follow / size.height.coerceAtLeast(1f)).coerceAtMost(1f)
        }, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = surface, contentColor = contentColor) {
            Column(
                Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val toggle = if (resizable) Modifier.clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(if (expanded) R.string.lower_drawer else R.string.expand_drawer)
                ) { expanded = !expanded } else Modifier
                Box(Modifier.fillMaxWidth().height(if (resizable) 48.dp else 28.dp)
                    .then(toggle).pointerInput(resizable, style.motion) {
                        var dy = 0f
                        detectVerticalDragGestures(onDragStart = { dy = 0f },
                            onDragCancel = { pull = 0f }, onDragEnd = {
                                if (dy < -32.dp.toPx() && resizable) expanded = true
                                if (dy > 32.dp.toPx()) {
                                    if (resizable && expanded) expanded = false else currentDismiss()
                                }
                                pull = 0f
                            }) { _, delta ->
                            dy += delta
                            if (style.motion != Motion.OFF && !(resizable && expanded)) {
                                pull = dy.coerceIn(0f, 180.dp.toPx())
                            }
                        }
                    }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(42.dp, 5.dp).background(contentColor.copy(.42f), RoundedCornerShape(50)))
                }
                content()
            }
        }
    }
}
