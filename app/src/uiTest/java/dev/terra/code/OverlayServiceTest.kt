package dev.terra.code

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl

/** Tests only Robolectric's fake settings and window manager, never the device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-rRU-w360dp-h800dp-notnight-xhdpi")
class OverlayServiceTest {
    @get:Rule val device: org.junit.rules.TestRule = Arm64Device()
    private val bot = LittleTerra("aster", "Астра", "Картограф", greeting = "Привет из обсерватории!")
    private fun startIntent(service: OverlayService, id: String) =
        Intent(service, OverlayService::class.java).putExtra("character", id)

    private fun withService(granted: Boolean, check: (OverlayService) -> Unit) {
        ShadowSettings.setCanDrawOverlays(granted)
        val controller = Robolectric.buildService(OverlayService::class.java).create()
        try {
            val service = controller.get()
            service.getSharedPreferences("terra_chat", Context.MODE_PRIVATE).edit()
                .putString("bots", listOf(bot).encodeBots()).apply()
            saveSpriteDraft(service, bot.id, SpriteDraft(options = SpriteOptions(speak = false)))
            check(service)
        } finally {
            controller.destroy()
            ShadowSettings.setCanDrawOverlays(false)
        }
        assertNull(OverlayLink.active.value)
        assertNull(OverlayLink.service.get())
    }

    private fun assertRejected(service: OverlayService, id: String) {
        assertEquals(Service.START_NOT_STICKY, service.onStartCommand(startIntent(service, id), 0, 1))
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertNull(shadowOf(service).lastForegroundNotification)
        assertNull(OverlayLink.active.value)
    }

    @Test fun noWindowWithoutPermission() = withService(false) { assertRejected(it, bot.id) }
    @Test fun removedProfileCannotBeShown() = withService(true) { assertRejected(it, "removed") }

    @Test fun notificationStopsTheForegroundCharacter() = withService(true) { service ->
        assertEquals(Service.START_NOT_STICKY, service.onStartCommand(startIntent(service, bot.id), 0, 1))
        val shadow = shadowOf(service)
        val notification = checkNotNull(shadow.lastForegroundNotification)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(bot.id, OverlayLink.active.value)
        assertSame(service, OverlayLink.service.get())
        assertFalse(shadow.isStoppedBySelf)
        val stop = notification.actions.single { it.title == service.getString(R.string.lt_stop) }
        val intent = shadowOf(stop.actionIntent).savedIntent
        service.onStartCommand(intent, 0, 2)
        assertTrue(shadow.isStoppedBySelf)
    }

    private fun View.flatten(): List<View> = listOf(this) + if (this is ViewGroup)
        (0 until childCount).flatMap { getChildAt(it).flatten() } else emptyList()

    @Test fun avatarExpandsAndShowsOnlyItsOwnMessages() = withService(true) { service ->
        val wm = service.getSystemService(WindowManager::class.java)
        val windowManager = Shadow.extract<ShadowWindowManagerImpl>(wm)
        service.onStartCommand(startIntent(service, bot.id), 0, 1)
        val main = shadowOf(Looper.getMainLooper())
        val deadline = System.nanoTime() + 5_000_000_000L
        while (windowManager.views.isEmpty() && System.nanoTime() < deadline) {
            main.idle()
            Thread.sleep(5)
        }
        fun views() = windowManager.views.flatMap { it.flatten() }
        val avatar = views().first { it.contentDescription == service.getString(R.string.lt_running, bot.name) }
        assertTrue(views().none { it is EditText })
        avatar.performClick()
        main.idle()
        assertTrue(views().any { it is EditText })
        service.receive("other", "Только для другого персонажа")
        assertTrue(views().filterIsInstance<TextView>().any { it.text.toString() == bot.greeting })
        service.receive(bot.id, "Ответ Астры")
        assertTrue(views().filterIsInstance<TextView>().any { it.text.toString() == "Ответ Астры" })
        views().first { it.contentDescription == service.getString(R.string.lt_collapse) }.performClick()
        main.idle()
        assertTrue(views().none { it is EditText })
    }
}
