package dev.terra.code

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

/** Permission dialogs are only shown after the explicit Show action, never on launch. */
@Composable
internal fun CharacterScreen(bot: LittleTerra, dismiss: () -> Unit) {
    val context = LocalContext.current
    val current by rememberUpdatedState(bot)
    val close by rememberUpdatedState(dismiss)
    fun launch() {
        OverlayLink.start(context, current)
        close()
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Android still permits a user-started FGS with the notification hidden.
        launch()
    }
    fun ready() {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        else launch()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(context)) ready() else context.notifyUser(R.string.lt_allow)
    }
    SpriteStudio(bot, onStart = {
        if (Settings.canDrawOverlays(context)) ready()
        else {
            context.notifyUser(R.string.lt_allow)
            try {
                permission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)))
            } catch (_: RuntimeException) {
                try { permission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
                catch (_: RuntimeException) { context.notifyUser(R.string.lt_overlay_fail) }
            }
        }
    }, onDismiss = dismiss)
}
