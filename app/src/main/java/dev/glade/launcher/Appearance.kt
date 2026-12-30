package dev.glade.launcher

internal enum class IconShape { CIRCLE, SOFT, TILE, SQUIRCLE, FLOWER, CLOVER, DIAMOND, LEAF }
internal enum class PanelShape { ROUNDED, COMPACT, LEAF }

internal data class Appearance(
    val themed: Boolean = false,
    val accent: Int? = null, // RGB without alpha. Null follows Material You.
    val shape: IconShape = IconShape.CIRCLE,
    val size: Int = 52,
    val columns: Int = 0, // Responsive grid
    val labels: Boolean = true,
    val dock: Boolean = true,
    val panel: PanelShape = PanelShape.ROUNDED
) {
    // Shared by local preferences and Android's saved state for an unapplied draft.
    fun encode() = listOf(2, themed, accent ?: "", shape.name, size, columns, labels, dock, panel.name)
        .joinToString("|")

    companion object {
        fun decode(encoded: String?): Appearance {
            val p = encoded?.split('|') ?: return Appearance()
            // Version 1 (Glade 1.1) ended at the dock visibility flag.
            if (!(p.size == 8 && p[0] == "1" || p.size == 9 && p[0] == "2")) return Appearance()
            return Appearance(
                themed = p[1].toBooleanStrictOrNull() ?: false,
                accent = p[2].toIntOrNull()?.takeIf { it in 0..0xFFFFFF },
                shape = IconShape.entries.find { it.name == p[3] } ?: IconShape.CIRCLE,
                size = p[4].toIntOrNull()?.takeIf { it in 40..64 } ?: 52,
                columns = p[5].toIntOrNull()?.takeIf { it in 3..6 } ?: 0,
                labels = p[6].toBooleanStrictOrNull() ?: true,
                dock = p[7].toBooleanStrictOrNull() ?: true,
                panel = PanelShape.entries.find { it.name == p.getOrNull(8) } ?: PanelShape.ROUNDED
            )
        }
    }
}

internal fun parseRGB(value: String): Int? =
    value.trim().removePrefix("#").takeIf { it.length == 6 && it.all { c -> c in "0123456789ABCDEFabcdef" } }
        ?.toIntOrNull(16)

internal fun Appearance.grid(widthDp: Int): Int {
    val fit = (widthDp / (size + 8)).coerceAtLeast(1)
    return if (columns == 0) (widthDp / (size + 28)).coerceIn(3, 10).coerceAtMost(fit)
    else columns.coerceAtMost(fit)
}
