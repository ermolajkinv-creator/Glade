package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun remembersEditsIncludingBlackAndAutomatic() {
        for (color in listOf(null, 0, 0xffffff, 0xf93612)) {
            val style = Appearance(true, color, IconShape.SOFT, 44, 5, labels = false, dock = false)
            assertEquals(style, Appearance.decode(style.encode()))
        }
        assertEquals(Appearance(), Appearance.decode(Appearance().encode()))
    }

    @Test fun keepsOldDockAndIconPreferencesOnUpgrade() {
        val old = "1|true|22|TILE|40|6|false|false"
        val expected = Appearance(true, 22, IconShape.TILE, 40, 6, labels = false, dock = false,
            dockCount = 4, drawerLabels = false)
        assertEquals(expected, Appearance.decode(old))
        assertEquals(expected, Appearance.decode(Appearance.decode(old).encode()))
        assertEquals(expected, Appearance.decode("2|true|22|TILE|40|6|false|false|UNKNOWN"))
    }

    @Test fun everyShapePersistsWithBothColorModes() {
        for (panel in PanelShape.entries) for (shape in IconShape.entries) for (themed in listOf(true, false)) {
            val style = Appearance(themed = themed, shape = shape, panel = panel)
            assertEquals(style, Appearance.decode(style.encode()))
        }
    }

    @Test fun migrationEnlargesOnlyTheOldDefault() {
        val old = "2|true|22|TILE|52|4|true|true|COMPACT"
        val current = Appearance(true, 22, IconShape.TILE, 72, 4, panel = PanelShape.COMPACT, dockCount = 4)
        assertEquals(current, Appearance.decode(old))
        assertEquals(72, Appearance.decode("1|false||CIRCLE|52|0|true|true").size)
        for (size in listOf(40, 48, 56, 64)) {
            assertEquals(size, Appearance.decode(old.replace("|52|", "|$size|")).size)
        }
    }

    @Test fun wallpaperAndHeaderPersistIndependentlyAtEverySize() {
        for (choice in Backdrop.entries) for (header in Header.entries) {
            for (size in 40..92 step 4) {
                val style = Appearance(size = size, backdrop = choice, header = header)
                assertEquals(style, Appearance.decode(style.encode()))
            }
        }
        assertEquals(Appearance(shape = IconShape.SOFT, dockCount = 4),
            Appearance.decode("3|false||SOFT|93|0|true|true|ROUNDED|???|???"))
    }

    @Test fun largeIconsHaveRoomAndPhoneLayoutsUseFourColumns() {
        for (screen in listOf(340, 360, 375, 393, 412, 430)) {
            assertEquals(4, Appearance().grid(screen - 20))
        }
        for (size in 40..92 step 4) for (width in 100..1300 step 5) {
            val count = Appearance(size = size).grid(width)
            assertTrue(count in 1..10)
            assertTrue(count * (size + 8) <= width)
        }
    }

    @Test fun badSettingsRecover() {
        assertEquals(Appearance(), Appearance.decode(null))
        assertEquals(Appearance(dockCount = 4), Appearance.decode("1|oops|16777216|other|-1|72|oops|oops"))
        assertEquals(Appearance(), Appearance.decode("2|true|22|TILE|40|6|false|false"))
    }

    @Test fun glade130CustomStyleRetainsBothModesWithTheOriginalDock() {
        val old = "3|true|0|CLOVER|52|5|false|false|LEAF|IRIS|false"
        val expected = Appearance(themed = true, accent = 0, shape = IconShape.CLOVER, size = 52,
            columns = 5, labels = false, dock = false, panel = PanelShape.LEAF,
            backdrop = Backdrop.IRIS, header = Header.DIGITAL, dockCount = 4, drawerLabels = false)
        assertEquals(expected, Appearance.decode(old))
        assertEquals(expected.copy(header = Header.GLANCE), Appearance.decode(old.dropLast(5) + "true"))
        val normal = Appearance.decode("3|false||SOFT|72|0|true|true|ROUNDED|CORAL|true")
        assertTrue(normal.dock)
        assertEquals(4, normal.dockCount)
        assertEquals(0, normal.opacity)
        assertEquals(Backdrop.CORAL, normal.backdrop)
    }

    @Test fun studioPreservesGesturesPanesAndIndependentGridChoices() {
        for (fold in FoldMode.entries) for (motion in Motion.entries) for (action in HomeAction.entries) {
            val value = Appearance(header = Header.HIDDEN, fold = fold, swapPanes = true,
                dockCount = 6, search = false, suggestions = false, opacity = 100,
                folderColumns = 2, drawerColumns = 8, labelSize = 16,
                swipeDown = action, doubleTap = action, motion = motion)
            assertEquals(value, Appearance.decode(value.encode()))
        }
    }

    @Test fun corruptStudioFieldsRecoverWithoutLosingOtherSettings() {
        val original = Appearance(shape = IconShape.TILE, themed = true, swapPanes = true,
            columns = 4, backdrop = Backdrop.TIDE, labelSize = 10, suggestions = false)
        val invalid = original.copy(dockCount = 0, folderColumns = 15, drawerColumns = -1,
            opacity = 101, labelSize = 9).encode().replace("|AUTO|", "|OTHER|")
        assertEquals(original.copy(labelSize = 12), Appearance.decode(invalid))
        assertEquals(Appearance(), Appearance.decode(original.encode().substringBeforeLast('|')))
        assertEquals(Appearance(), Appearance.decode("9" + original.encode().drop(1)))
    }

    @Test fun visualPresetsRespectPrivacyAndDevicePreferences() {
        val active = Appearance(suggestions = false, swipeDown = HomeAction.APPS,
            doubleTap = HomeAction.WIDGETS, motion = Motion.OFF, fold = FoldMode.DUAL, swapPanes = true,
            innerSize = 68, innerColumns = 8, innerDrawerColumns = 10, iconBounce = false)
        val theme = Appearance(shape = IconShape.LEAF, backdrop = Backdrop.CORAL, header = Header.FLOWER)
        assertEquals(active.copy(shape = theme.shape, backdrop = theme.backdrop, header = theme.header),
            active.withPreset(theme))
    }

    @Test fun terraK20RetainsHiddenLabelsAndDetailedSettings() {
        val old = "4|true|33|TILE|60|5|false|false|LEAF|TIDE|FLOWER|DUAL|true|4|false|" +
            "false|95|2|6|WIDGETS|APPS|FAST|13"
        val expected = Appearance(themed = true, accent = 33, shape = IconShape.TILE, size = 60,
            columns = 5, labels = false, dock = false, panel = PanelShape.LEAF, backdrop = Backdrop.TIDE,
            header = Header.FLOWER, fold = FoldMode.DUAL, swapPanes = true, dockCount = 4,
            search = false, suggestions = false, opacity = 95, folderColumns = 2, drawerColumns = 6,
            swipeDown = HomeAction.WIDGETS, doubleTap = HomeAction.APPS, motion = Motion.FAST,
            labelSize = 13, drawerLabels = false)
        assertEquals(expected, Appearance.decode(old))
        assertEquals(expected, Appearance.decode(Appearance.decode(old).encode()))
    }

    @Test fun foldProfilesRoundTripIndependentlyOfCoverAndDrawer() {
        for (size in listOf(0) + (40..92 step 4)) for (count in listOf(0) + (4..10)) {
            val value = Appearance(columns = 3, size = 44, drawerColumns = 6, labels = false,
                innerColumns = count, innerDrawerColumns = if (count == 0) 0 else 14 - count,
                innerSize = size, glassIcons = true, iconBounce = false,
                drawerList = true, drawerLabels = true, doubleTap = HomeAction.SEARCH)
            assertEquals(value, Appearance.decode(value.encode()))
        }
    }

    @Test fun badFoldOverridesFallBackToAutoAndKeepVisualStyle() {
        val original = Appearance(glassIcons = true, labels = true, drawerLabels = false)
        for (invalid in listOf(-1, 39, 43, 95, 96)) {
            val bad = original.copy(innerSize = invalid, innerColumns = 3, innerDrawerColumns = 11)
            assertEquals(original, Appearance.decode(bad.encode()))
        }
    }

    @Test fun automaticInnerSizeScalesGentlyWithoutShrinkingLargeIcons() {
        for (size in 40..92 step 4) {
            assertEquals(if (size < 80) size + 4 else size, Appearance(size = size).autoInnerSize())
        }
    }

    @Test fun terraK21MigratesWithoutChangingAppearanceOrFoldChoices() {
        val old = "5|true|16777215|SOFT|48|5|false|true|LEAF|SYSTEM|DIGITAL|DUAL|true|6|" +
            "false|false|75|4|8|SEARCH|APPS|FAST|11|8|64|10|true|true|true|false"
        val expected = Appearance(themed = true, accent = 0xFFFFFF, shape = IconShape.SOFT, size = 48,
            columns = 5, labels = false, panel = PanelShape.LEAF, backdrop = Backdrop.SYSTEM,
            header = Header.DIGITAL, fold = FoldMode.DUAL, swapPanes = true, dockCount = 6,
            search = false, suggestions = false, opacity = 75, folderColumns = 4, drawerColumns = 8,
            swipeDown = HomeAction.SEARCH, doubleTap = HomeAction.APPS, motion = Motion.FAST,
            labelSize = 11, innerColumns = 8, innerSize = 64, innerDrawerColumns = 10, drawerList = true,
            drawerLabels = true, glassIcons = true, iconBounce = false)
        assertEquals(expected, Appearance.decode(old))
        assertEquals(expected, Appearance.decode(Appearance.decode(old).encode()))
    }

    @Test fun studioRemembersAllColorsAndEffectsAcrossRestarts() {
        for (tone in Tone.entries) for (paint in IconPaint.entries) for (transition in Transition.entries) {
            val value = Appearance(themed = true, tone = tone, paint = paint, iconInk = 0,
                iconPaper = 0xFFFFFF, labelColor = 3, dockColor = 4, searchColor = 5,
                folderColor = 6, drawerColor = 7, gradientTop = 8, gradientBottom = 9,
                backdrop = Backdrop.GRADIENT, glassDock = true, glassFolders = true,
                dockRadius = 0, dockSize = 120, searchAbove = true, showBattery = false,
                showAlarm = false, rowGap = 40, labelPills = false, boldLabels = false,
                lockLayout = true, haptic = false, transition = transition, springiness = 100,
                backgroundDepth = 0, launchZoom = false)
            assertEquals(value, Appearance.decode(value.encode()))
        }
    }

    @Test fun invalidEffectsRecoverIndividually() {
        val base = Appearance(backdrop = Backdrop.AURORA, glassDock = true, opacity = 70, iconPaper = 0)
        val invalid = base.copy(iconInk = -1, labelColor = 0x1000000, gradientTop = 0x1000001,
            gradientBottom = -54, dockRadius = 49, dockSize = 59, rowGap = 41,
            springiness = 101, backgroundDepth = -1).encode().replace("|SYSTEM|THEME|", "|BAD|BAD|")
        assertEquals(base, Appearance.decode(invalid))
    }

    @Test fun visualPresetsKeepAccessibilityAndLayoutLock() {
        val fixed = Appearance(motion = Motion.OFF, springiness = 30, transition = Transition.SLIDE,
            launchZoom = false, backgroundDepth = 40, haptic = false, lockLayout = true,
            launchEffect = LaunchEffect.LIFT, returnMotion = false, launchDuration = 320,
            doubleTap = HomeAction.CALCULATOR, swipeDown = HomeAction.TERRACODE)
        val updated = fixed.withPreset(Appearance(themed = true, paint = IconPaint.PASTEL))
        assertEquals(fixed.copy(themed = true, paint = IconPaint.PASTEL), updated)
    }

    @Test fun terraK22KeepsExistingSettingsAndLaunchSwitch() {
        val old = "6|true|16777215|SOFT|48|5|false|true|LEAF|SYSTEM|DIGITAL|DUAL|true|6|" +
            "false|false|75|4|8|SEARCH|APPS|FAST|11|8|64|10|true|true|true|false|" +
            "DARK|MONO|0|1|2|3|4|5|6|7|8|true|true|14|115|true|false|false|12|false|" +
            "false|true|false|FADE|20|30|false"
        val migrated = Appearance.decode(old)
        assertFalse(migrated.launchZoom)
        assertEquals(LaunchEffect.MORPH, migrated.launchEffect)
        assertTrue(migrated.returnMotion)
        assertEquals(220, migrated.launchDuration)
        assertEquals("8" + old.drop(1) + "|MORPH|true|220|true", migrated.encode())
        assertEquals(migrated, Appearance.decode(migrated.encode()))
    }

    @Test fun upgradingFrom23EnablesReachWhilePreservingChoices() {
        val style = Appearance(size = 58, header = Header.HIDDEN, launchDuration = 300,
            drawerList = true, suggestions = false, launchEffect = LaunchEffect.LIFT)
        val old = "7" + style.encode().drop(1).substringBeforeLast('|')
        assertEquals(style, Appearance.decode(old))
        val full = style.copy(reachDrawer = false)
        assertEquals(full, Appearance.decode(full.encode()))
        assertFalse(full.withPreset(Appearance()).reachDrawer)
    }

    @Test fun appAnimationSettingsPersistEvenWhenMotionIsOff() {
        for (effect in LaunchEffect.entries) for (motion in Motion.entries) {
            for (ms in 140..320 step 20) for (enabled in listOf(true, false)) {
                val value = Appearance(motion = motion, launchZoom = enabled, launchEffect = effect,
                    returnMotion = !enabled, launchDuration = ms)
                assertEquals(value, Appearance.decode(value.encode()))
            }
        }
    }

    @Test fun badAnimationFieldsRecoverWithoutAffectingOtherSettings() {
        val base = Appearance(launchZoom = false, header = Header.HIDDEN, motion = Motion.FAST,
            transition = Transition.FADE, innerColumns = 6)
        val prefix = "7" + base.encode().drop(1).removeSuffix("MORPH|true|220|true")
        for (bad in listOf("0", "120", "141", "219", "319", "340", "", "invalid")) {
            assertEquals(base.copy(launchEffect = LaunchEffect.DISSOLVE, returnMotion = false),
                Appearance.decode(prefix + "DISSOLVE|false|" + bad))
        }
        assertEquals(base.copy(launchDuration = 160), Appearance.decode(prefix + "UNKNOWN|yes|160"))
    }

    @Test fun colorSyntax() {
        assertEquals(0x1af02e, parseRGB(" #1af02E "))
        assertEquals(0, parseRGB("000000"))
        listOf("", "FFF", "abcdex", "1234567", "-12345", "+12345", "ff00ffff").forEach {
            assertNull(parseRGB(it))
        }
    }

    @Test fun gridIsBoundedByAvailableSpace() {
        assertEquals(4, Appearance().grid(336))
        assertEquals(10, Appearance().grid(1000))
        assertEquals(1, Appearance().grid(0))
        assertEquals(4, Appearance(size = 64, columns = 6).grid(300))
        assertEquals(6, Appearance(size = 64, columns = 6).grid(500))
    }
}
