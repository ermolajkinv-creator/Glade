package dev.glade.launcher

internal enum class IconShape(val cornerPercent: Int) { CIRCLE(50), SOFT(28), TILE(12) }

internal data class Appearance(
    val themed: Boolean = false,
    val accent: Int? = null, // RGB without alpha. Null follows Material You.
    val shape: IconShape = IconShape.CIRCLE,
    val size: Int = 52,
    val columns: Int = 0, // Responsive grid
    val labels: Boolean = true,
    val dock: Boolean = true
) {
    // Shared by local preferences and Android's saved state for an unapplied draft.
    fun encode() = listOf(1, themed, accent ?: "", shape.name, size, columns, labels, dock)
        .joinToString("|")

    companion object {
        fun decode(encoded: String?): Appearance {
            val p = encoded?.split('|') ?: return Appearance()
            if (p.size != 8 || p[0] != "1") return Appearance()
            return Appearance(
                themed = p[1].toBooleanStrictOrNull() ?: false,
                accent = p[2].toIntOrNull()?.takeIf { it in 0..0xFFFFFF },
                shape = IconShape.entries.find { it.name == p[3] } ?: IconShape.CIRCLE,
                size = p[4].toIntOrNull()?.takeIf { it in 40..64 } ?: 52,
                columns = p[5].toIntOrNull()?.takeIf { it in 3..6 } ?: 0,
                labels = p[6].toBooleanStrictOrNull() ?: true,
                dock = p[7].toBooleanStrictOrNull() ?: true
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
