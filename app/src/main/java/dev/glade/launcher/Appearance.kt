package dev.glade.launcher

internal enum class IconShape { CIRCLE, SOFT, TILE, SQUIRCLE, FLOWER, CLOVER, DIAMOND, LEAF }
internal enum class PanelShape { ROUNDED, COMPACT, LEAF }
internal enum class Backdrop { MIST, AURORA, GRADIENT, CORAL, IRIS, TIDE, SYSTEM }
internal enum class Tone { SYSTEM, LIGHT, DARK }
internal enum class IconPaint { THEME, PASTEL, VIVID, MONO, INVERTED }
internal enum class Transition { FLUID, SLIDE, FADE }
internal enum class LaunchEffect { MORPH, LIFT, DISSOLVE }
internal enum class Header { GLANCE, FLOWER, DIGITAL, HIDDEN }
internal enum class FoldMode { AUTO, SINGLE, DUAL }
internal enum class HomeAction { NONE, STYLE, APPS, WIDGETS, SETTINGS, SEARCH, TERRACODE, CALCULATOR, NOTES }
internal enum class Motion { STANDARD, FAST, OFF }

internal const val DEFAULT_ICON_DP = 72
internal const val MAX_ICON_DP = 92
internal val launchDurations = 140..320 step 20
private const val DEFAULT_LAUNCH_MS = 220

internal data class Appearance(
    val themed: Boolean = false,
    val accent: Int? = null, // RGB without alpha. Null follows Material You.
    val shape: IconShape = IconShape.CIRCLE,
    val size: Int = DEFAULT_ICON_DP,
    val columns: Int = 0, // Responsive grid
    val labels: Boolean = true,
    val dock: Boolean = true,
    val panel: PanelShape = PanelShape.ROUNDED,
    val backdrop: Backdrop = Backdrop.MIST,
    val header: Header = Header.GLANCE,
    val fold: FoldMode = FoldMode.AUTO,
    val swapPanes: Boolean = false,
    val dockCount: Int = 5,
    val search: Boolean = true,
    val suggestions: Boolean = true,
    val opacity: Int = 0,
    val folderColumns: Int = 3,
    val drawerColumns: Int = 0,
    val swipeDown: HomeAction = HomeAction.STYLE,
    val doubleTap: HomeAction = HomeAction.NONE,
    val motion: Motion = Motion.STANDARD,
    val labelSize: Int = 12,
    val innerColumns: Int = 0,
    val innerSize: Int = 0,
    val innerDrawerColumns: Int = 0,
    val drawerList: Boolean = false,
    val drawerLabels: Boolean = true,
    val glassIcons: Boolean = false,
    val iconBounce: Boolean = true,
    val tone: Tone = Tone.SYSTEM,
    val paint: IconPaint = IconPaint.THEME,
    val iconInk: Int? = null,
    val iconPaper: Int? = null,
    val labelColor: Int? = null,
    val dockColor: Int? = null,
    val searchColor: Int? = null,
    val folderColor: Int? = null,
    val drawerColor: Int? = null,
    val gradientTop: Int = 0x20315D,
    val gradientBottom: Int = 0xC369AB,
    val glassDock: Boolean = false,
    val glassFolders: Boolean = false,
    val dockRadius: Int = 28,
    val dockSize: Int = 100,
    val searchAbove: Boolean = false,
    val showBattery: Boolean = true,
    val showAlarm: Boolean = true,
    val rowGap: Int = 0,
    val labelPills: Boolean = true,
    val boldLabels: Boolean = true,
    val lockLayout: Boolean = false,
    val haptic: Boolean = true,
    val transition: Transition = Transition.FLUID,
    val springiness: Int = 55,
    val backgroundDepth: Int = 65,
    val launchZoom: Boolean = true,
    val launchEffect: LaunchEffect = LaunchEffect.MORPH,
    val returnMotion: Boolean = true,
    val launchDuration: Int = DEFAULT_LAUNCH_MS,
    val reachDrawer: Boolean = true
) {
    // Upsize gently on the inner display without shrinking an already large icon.
    fun autoInnerSize(): Int = maxOf(size, minOf(size + 4, 80))

    // Visual presets never change gestures, device layout or app history settings.
    fun withPreset(preset: Appearance) = preset.copy(
        suggestions = suggestions, swipeDown = swipeDown, doubleTap = doubleTap,
        motion = motion, iconBounce = iconBounce, fold = fold, swapPanes = swapPanes,
        innerColumns = innerColumns, innerSize = innerSize, innerDrawerColumns = innerDrawerColumns,
        lockLayout = lockLayout, haptic = haptic, transition = transition, springiness = springiness,
        backgroundDepth = backgroundDepth, launchZoom = launchZoom,
        launchEffect = launchEffect, returnMotion = returnMotion, launchDuration = launchDuration,
        reachDrawer = reachDrawer
    )

    // All values are fixed-format primitives or enum names. Do not store free text here.
    fun encode() = listOf(8, themed, accent ?: "", shape.name, size, columns, labels, dock,
        panel.name, backdrop.name, header.name, fold.name, swapPanes, dockCount, search,
        suggestions, opacity, folderColumns, drawerColumns, swipeDown.name, doubleTap.name,
        motion.name, labelSize, innerColumns, innerSize, innerDrawerColumns, drawerList,
        drawerLabels, glassIcons, iconBounce, tone.name, paint.name, iconInk ?: "", iconPaper ?: "",
        labelColor ?: "", dockColor ?: "", searchColor ?: "", folderColor ?: "", drawerColor ?: "",
        gradientTop, gradientBottom, glassDock, glassFolders, dockRadius, dockSize, searchAbove,
        showBattery, showAlarm, rowGap, labelPills, boldLabels, lockLayout, haptic, transition.name,
        springiness, backgroundDepth, launchZoom, launchEffect.name, returnMotion,
        launchDuration, reachDrawer).joinToString("|")

    companion object {
        private inline fun <reified E : Enum<E>> String?.choice(default: E): E =
            enumValues<E>().find { it.name == this } ?: default

        fun decode(encoded: String?): Appearance {
            val p = encoded?.split('|') ?: return Appearance()
            val version = when {
                p.size == 8 && p[0] == "1" -> 1
                p.size == 9 && p[0] == "2" -> 2
                p.size == 11 && p[0] == "3" -> 3
                p.size == 23 && p[0] == "4" -> 4
                p.size == 30 && p[0] == "5" -> 5
                p.size == 57 && p[0] == "6" -> 6
                p.size == 60 && p[0] == "7" -> 7
                p.size == 61 && p[0] == "8" -> 8
                else -> return Appearance()
            }
            fun flag(index: Int, default: Boolean) = p.getOrNull(index)?.toBooleanStrictOrNull() ?: default
            fun number(index: Int, range: IntRange, default: Int) =
                p.getOrNull(index)?.toIntOrNull()?.takeIf { it in range } ?: default

            fun rgb(index: Int) = p.getOrNull(index)?.toIntOrNull()?.takeIf { it in 0..0xFFFFFF }

            // Glade 1.1–1.2 used 52 dp by default. From v3 onward 52 is an explicit choice.
            val size = if (version < 3) number(4, 40..64, DEFAULT_ICON_DP).takeUnless { it == 52 }
                ?: DEFAULT_ICON_DP else number(4, 40..MAX_ICON_DP, DEFAULT_ICON_DP)
            val header = when (version) {
                in 4..8 -> p[10].choice(Header.GLANCE)
                3 -> if (flag(10, true)) Header.GLANCE else Header.DIGITAL
                else -> Header.GLANCE
            }
            val labels = flag(6, true)
            return Appearance(
                themed = flag(1, false),
                accent = rgb(2),
                shape = p[3].choice(IconShape.CIRCLE),
                size = size,
                columns = number(5, 3..6, 0),
                labels = labels,
                dock = flag(7, true),
                panel = p.getOrNull(8).choice(PanelShape.ROUNDED),
                backdrop = p.getOrNull(9).choice(Backdrop.MIST),
                header = header,
                fold = p.getOrNull(11).choice(FoldMode.AUTO),
                swapPanes = flag(12, false),
                dockCount = if (version < 4) 4 else number(13, 3..6, 5),
                search = flag(14, true),
                suggestions = flag(15, true),
                opacity = number(16, 0..100, 0),
                folderColumns = number(17, 2..4, 3),
                drawerColumns = number(18, 3..8, 0),
                swipeDown = p.getOrNull(19).choice(HomeAction.STYLE),
                doubleTap = p.getOrNull(20).choice(HomeAction.NONE),
                motion = p.getOrNull(21).choice(Motion.STANDARD),
                labelSize = number(22, 10..16, 12),
                innerColumns = number(23, 4..10, 0),
                innerSize = number(24, 40..MAX_ICON_DP, 0).takeIf { it % 4 == 0 } ?: 0,
                innerDrawerColumns = number(25, 4..10, 0),
                drawerList = flag(26, false),
                // Earlier versions used a single label switch for both surfaces.
                drawerLabels = flag(27, labels),
                glassIcons = flag(28, false),
                iconBounce = flag(29, true),
                tone = p.getOrNull(30).choice(Tone.SYSTEM),
                paint = p.getOrNull(31).choice(IconPaint.THEME),
                iconInk = rgb(32),
                iconPaper = rgb(33),
                labelColor = rgb(34),
                dockColor = rgb(35),
                searchColor = rgb(36),
                folderColor = rgb(37),
                drawerColor = rgb(38),
                gradientTop = rgb(39) ?: 0x20315D,
                gradientBottom = rgb(40) ?: 0xC369AB,
                glassDock = flag(41, false),
                glassFolders = flag(42, false),
                dockRadius = number(43, 0..48, 28),
                dockSize = number(44, 60..120, 100),
                searchAbove = flag(45, false),
                showBattery = flag(46, true),
                showAlarm = flag(47, true),
                rowGap = number(48, 0..40, 0),
                labelPills = flag(49, true),
                boldLabels = flag(50, true),
                lockLayout = flag(51, false),
                haptic = flag(52, true),
                transition = p.getOrNull(53).choice(Transition.FLUID),
                springiness = number(54, 0..100, 55),
                backgroundDepth = number(55, 0..100, 65),
                launchZoom = flag(56, true),
                launchEffect = p.getOrNull(57).choice(LaunchEffect.MORPH),
                returnMotion = flag(58, true),
                launchDuration = p.getOrNull(59)?.toIntOrNull()?.takeIf { it in launchDurations }
                    ?: DEFAULT_LAUNCH_MS,
                reachDrawer = flag(60, true)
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
