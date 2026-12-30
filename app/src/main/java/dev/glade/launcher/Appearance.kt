package dev.glade.launcher

internal enum class IconShape { CIRCLE, SOFT, TILE, SQUIRCLE, FLOWER, CLOVER, DIAMOND, LEAF }
internal enum class PanelShape { ROUNDED, COMPACT, LEAF }

internal enum class Backdrop { CORAL, IRIS, TIDE, SYSTEM }
internal const val DEFAULT_ICON_DP = 72
internal const val MAX_ICON_DP = 92

internal data class Appearance(
    val themed: Boolean = false,
    val accent: Int? = null, // RGB without alpha. Null follows Material You.
    val shape: IconShape = IconShape.SOFT,
    val size: Int = DEFAULT_ICON_DP,
    val columns: Int = 0, // Responsive grid
    val labels: Boolean = true,
    val dock: Boolean = true,
    val panel: PanelShape = PanelShape.ROUNDED,
    val backdrop: Backdrop = Backdrop.CORAL,
    val dials: Boolean = true
) {
    // Shared by local preferences and Android's saved state for an unapplied draft.
    fun encode() = listOf(3, themed, accent ?: "", shape.name, size, columns, labels, dock,
        panel.name, backdrop.name, dials)
        .joinToString("|")

    companion object {
        fun decode(encoded: String?): Appearance {
            val p = encoded?.split('|') ?: return Appearance()
            // Version 1 (Glade 1.1) ended at the dock visibility flag.
            val legacy = when {
                p.size == 8 && p[0] == "1" || p.size == 9 && p[0] == "2" -> true
                p.size == 11 && p[0] == "3" -> false
                else -> return Appearance()
            }
            // Only replace the previous default. In v3 an explicit 52 dp choice persists.
            val size = p[4].toIntOrNull()?.takeIf {
                if (legacy) it in 40..64 && it != 52 else it in 40..MAX_ICON_DP
            } ?: DEFAULT_ICON_DP
            return Appearance(
                themed = p[1].toBooleanStrictOrNull() ?: false,
                accent = p[2].toIntOrNull()?.takeIf { it in 0..0xFFFFFF },
                shape = IconShape.entries.find { it.name == p[3] } ?: IconShape.SOFT,
                size = size,
                columns = p[5].toIntOrNull()?.takeIf { it in 3..6 } ?: 0,
                labels = p[6].toBooleanStrictOrNull() ?: true,
                dock = p[7].toBooleanStrictOrNull() ?: true,
                panel = PanelShape.entries.find { it.name == p.getOrNull(8) } ?: PanelShape.ROUNDED,
                backdrop = Backdrop.entries.find { it.name == p.getOrNull(9) } ?: Backdrop.CORAL,
                dials = p.getOrNull(10)?.toBooleanStrictOrNull() ?: true
            )
        }
    }
}

internal fun parseRGB(value: String): Int? =
    value.trim().removePrefix("#").takeIf { it.length == 6 && it.all { c -> c in "0123456789ABCDEFabcdef" } }
        ?.toIntOrNull(16)

internal fun Appearance.grid(widthDp: Int): Int {
    val fit = (widthDp / (size + 8)).coerceAtLeast(1)
    if (columns != 0) return columns.coerceAtMost(fit)
    // Keep four generous columns on phones, then add columns for wider screens.
    val ideal = (widthDp / (size + 20)).coerceIn(4, 10)
    return ideal.coerceAtMost(fit)
}
