package dev.glade.launcher

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import java.lang.ref.WeakReference

internal data class LaunchAnchor(val bounds: Rect, val icon: ImageBitmap?, val token: Any? = null)

/** The registry belongs to one scene, on the Compose UI thread. Keep live
 * coordinates, not rectangles that go stale while a layer transforms. */
internal class LaunchAnchors {
    private class Tile {
        val token = Any()
        var coordinates: LayoutCoordinates? = null
        var icon: ImageBitmap? = null
    }

    private val byId = mutableMapOf<String, MutableList<Tile>>()
    private var marked: Pair<String, WeakReference<LayoutCoordinates>>? = null

    /** A list row can cover another copy of this exact app on the desktop.
     * Remember which parent received the click without keeping it mounted. */
    fun mark(id: String, tile: LayoutCoordinates?) {
        marked = tile?.takeIf { it.isAttached }?.let { id to WeakReference(it) }
    }

    @Composable
    fun register(id: String, icon: ImageBitmap?): Modifier {
        val tile = remember(this, id) { Tile() }
        DisposableEffect(tile) {
            val copies = byId.getOrPut(id) { mutableListOf() }
            copies.add(tile)
            onDispose {
                copies.remove(tile)
                if (copies.isEmpty()) byId.remove(id)
                tile.coordinates = null
                tile.icon = null
            }
        }
        // A new tint/raster may arrive without any new layout pass.
        SideEffect { tile.icon = icon }
        val motion = LocalScene.current.motion
        return remember(tile, motion) {
            Modifier.onGloballyPositioned { tile.coordinates = it }.drawWithContent {
                // A moving glyph replaces just its own tile. Other shortcuts for
                // the same app stay visible and input remains available throughout.
                fun Flight?.replacesTile() = this != null && anchor.token === tile.token &&
                    anchor.icon != null && style.launchEffect == LaunchEffect.MORPH &&
                    progress >= GLYPH_HANDOFF && opacity > .5f
                if (!motion.returning.replacesTile() && !motion.outgoing?.flight.replacesTile()) drawContent()
            }
        }
    }

    fun find(id: String, tile: Rect?): LaunchAnchor? {
        val tapped = marked?.takeIf { tile != null && it.first == id }?.second?.get()
        marked = null
        val copies = byId[id] ?: return null
        var winner: LaunchAnchor? = null
        var best = -1f
        // Newer mounts (drawer, folder, assistant) win ties with the home layer.
        for (index in copies.indices.reversed()) {
            val copy = copies[index]
            val node = copy.coordinates?.takeIf { it.isAttached } ?: continue
            val visible = node.boundsInRoot()
            if (visible.isEmpty || !visible.width.isFinite() || !visible.height.isFinite()) continue
            if (tile != null) {
                var parent = node.parentCoordinates
                while (parent != null && parent.isAttached) {
                    if (parent === tapped || tapped == null && parent.boundsInRoot() == tile) {
                        return LaunchAnchor(visible, copy.icon, copy.token)
                    }
                    parent = parent.parentCoordinates
                }
                // Coordinates can have been replaced between marking and lookup.
                if (winner == null && tile.contains(visible.center)) winner = LaunchAnchor(visible, copy.icon, copy.token)
                continue
            }

            // Returning from another activity: the previous row can be gone.
            // Prefer a complete shortcut to a clipped list item or folder thumbnail.
            val full = node.findRootCoordinates().localBoundingBoxOf(node, clipBounds = false)
            if (full.isEmpty || !visible.contains(full.center)) continue
            val side = minOf(visible.width, visible.height)
            val intact = visible.width + 1f >= full.width && visible.height + 1f >= full.height
            val rank = if (intact) side else side / (side + 1f)
            if (rank > best) {
                best = rank
                winner = LaunchAnchor(full, copy.icon, copy.token)
            }
        }
        return winner
    }
}

private class ResultRow { var coordinates: LayoutCoordinates? = null }

@Composable
internal fun Modifier.launchResult(id: String, onClick: () -> Unit): Modifier {
    val scene = LocalScene.current
    val row = remember(id) { ResultRow() }
    return onGloballyPositioned { row.coordinates = it }.clickable {
        scene.mark(id, row.coordinates)
        onClick()
    }
}
