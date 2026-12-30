package dev.glade.launcher

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Insets in the window's physical coordinate space, before status bar / IME padding. */
internal data class Pane(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)
internal data class Split(val info: Pane? = null, val apps: Pane = Pane())
internal data class Hinge(val vertical: Boolean, val start: Int, val end: Int, val occludes: Boolean,
                          val halfOpen: Boolean = true)

internal fun splitFor(width: Int, height: Int, mode: FoldMode, swap: Boolean, hinge: Hinge?): Split {
    val vertical = hinge?.vertical ?: true
    val span = if (vertical) width else height
    val seam = hinge?.takeIf { it.start in 1 until span && it.end in it.start until span }
    fun panes(start: Int, end: Int): Pair<Pane, Pane> =
        if (vertical) Pane(right = span - start) to Pane(left = end)
        else Pane(bottom = span - start) to Pane(top = end)

    if (seam != null) {
        if (!seam.halfOpen && !seam.occludes && mode != FoldMode.DUAL) return Split()
        val (first, second) = panes(seam.start - 4, seam.end + 4)
        val room = minOf(seam.start, span - seam.end)
        if (mode != FoldMode.SINGLE && room >= 226 && (vertical || width >= 240)) {
            return if (swap) Split(second, first) else Split(first, second)
        }
        // Never put tappable content behind a physical display gap.
        if (seam.occludes) return Split(apps = if (seam.start >= span - seam.end) first else second)
        return Split()
    }
    if (mode != FoldMode.DUAL || width < 480) return Split()
    val left = Pane(right = width - width / 2 + 4)
    val right = Pane(left = width / 2 + 4)
    return if (swap) Split(right, left) else Split(left, right)
}

// Only the current app window matters. A phone rotated into landscape is still a phone.
internal fun innerDisplay(width: Int, height: Int, hinge: Hinge?, split: Split): Boolean {
    if (width >= 600 && height >= 440 || split.info != null) return true
    if (hinge == null) return false
    val span = if (hinge.vertical) width else height
    return hinge.start in 1 until span && hinge.end in hinge.start until span
}

internal fun Appearance.forDisplay(inner: Boolean) = if (!inner) this else copy(
    columns = innerColumns, drawerColumns = innerDrawerColumns,
    size = innerSize.takeIf { it > 0 } ?: autoInnerSize()
)

// Keep the requested column count when possible, including on narrow cover screens.
// Only scale the artwork, never the saved grid settings or the touch targets.
internal fun Appearance.fitted(width: Int, drawer: Boolean = false): Appearance {
    val requested = if (drawer) drawerColumns else columns
    val count = (if (requested == 0) maxOf(4, copy(columns = 0).grid(width)) else requested)
        .coerceIn(1, (width / 52).coerceAtLeast(1))
    return copy(columns = count, size = minOf(size, (width / count - 8).coerceAtLeast(32)))
}

internal val LocalInner = compositionLocalOf { false }
internal val LocalSplit = compositionLocalOf { Split() }

internal fun Modifier.pane(insets: Pane) = absolutePadding(
    left = insets.left.dp, right = insets.right.dp, top = insets.top.dp, bottom = insets.bottom.dp
).consumeWindowInsets(PaddingValues(
    start = insets.left.dp, end = insets.right.dp, top = insets.top.dp, bottom = insets.bottom.dp
))

@Composable
internal fun FoldWindow(activity: Activity, style: Appearance, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val features = remember(activity, density) {
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).map { layout ->
            val feature = layout.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                ?: return@map null
            val vertical = feature.orientation == FoldingFeature.Orientation.VERTICAL
            val b = feature.bounds
            with(density) {
                Hinge(vertical, (if (vertical) b.left else b.top).toDp().value.toInt(),
                    (if (vertical) b.right else b.bottom).toDp().value.toInt(),
                    feature.occlusionType == FoldingFeature.OcclusionType.FULL,
                    feature.state == FoldingFeature.State.HALF_OPENED)
            }
        }.distinctUntilChanged().catch { emit(null) }
    }
    val hinge by features.collectAsStateWithLifecycle(null)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth.value.toInt()
        val height = maxHeight.value.toInt()
        val split = splitFor(width, height, style.fold, style.swapPanes, hinge)
        val inner = innerDisplay(width, height, hinge, split)
        CompositionLocalProvider(LocalSplit provides split, LocalInner provides inner,
            LocalAppearance provides style.forDisplay(inner), content = content)
    }
}
