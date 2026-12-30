package dev.glade.launcher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.util.SizeF
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import kotlin.math.roundToInt

internal data class WidgetChoice(
    val info: AppWidgetProviderInfo,
    val title: String,
    val app: String
)

/** One host per launcher Activity. Only ids accepted by onReady survive setup. */
internal class WidgetController(
    private val activity: ComponentActivity,
    private val onReady: (Int) -> Boolean
) {
    private companion object {
        const val HOST_ID = 0x474C
        const val CONFIGURE = 0x474D
        const val STATE = "glade.widget.setup"
        const val TAG = "GladeWidgets"
    }

    private data class Request(val id: Int, val provider: ComponentName, val configuring: Boolean)
    private var pending: Request? = null

    // The controller can be constructed before Activity.attach(). Defer all service access.
    private val manager by lazy { AppWidgetManager.getInstance(activity) }
    internal var revision by mutableIntStateOf(0)
        private set
    private val host by lazy {
        object : AppWidgetHost(activity, HOST_ID) {
            override fun onProvidersChanged() { revision++ }
            override fun onAppWidgetRemoved(appWidgetId: Int) { revision++ }
        }
    }

    private val bind = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val request = pending ?: return@registerForActivityResult
        if (request.configuring) return@registerForActivityResult
        val id = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, request.id)
        when {
            result.resultCode != Activity.RESULT_OK -> discard()
            id != null && id != request.id -> discard(R.string.widget_setup_failed)
            else -> continueSetup(request)
        }
    }

    init {
        activity.savedStateRegistry.registerSavedStateProvider(STATE) {
            Bundle().apply {
                pending?.let {
                    putInt("id", it.id)
                    putString("component", it.provider.flattenToString())
                    putBoolean("configure", it.configuring)
                }
            }
        }
        activity.addOnContextAvailableListener {
            val state = activity.savedStateRegistry.consumeRestoredStateForKey(STATE)
            val component = state?.getString("component")?.let(ComponentName::unflattenFromString)
            if (state != null && component != null && state.getInt("id") > 0) {
                pending = Request(state.getInt("id"), component, state.getBoolean("configure"))
            }
        }
    }

    fun start() {
        try {
            host.startListening()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot listen for widget updates", e)
        }
    }

    fun stop() {
        try {
            host.stopListening()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot stop widget host", e)
        }
    }

    fun remove(id: Int) {
        try {
            host.deleteAppWidgetId(id)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot release widget id", e)
        }
    }

    private fun discard(message: Int? = null) {
        val old = pending
        pending = null
        old?.let { remove(it.id) }
        message?.let { Toast.makeText(activity, it, Toast.LENGTH_SHORT).show() }
    }

    fun add(choice: WidgetChoice) {
        if (pending != null) return
        try {
            val provider = choice.info.provider
            val id = host.allocateAppWidgetId()
            if (id <= 0) return discard(R.string.widget_setup_failed)
            val request = Request(id, provider, false)
            pending = request
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
            }
            if (manager.bindAppWidgetIdIfAllowed(id, provider, options)) {
                continueSetup(request)
            } else {
                bind.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options)
                })
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot bind widget", e)
            discard(R.string.widget_setup_failed)
        }
    }

    private fun continueSetup(request: Request) {
        try {
            // Validate the system binding, never use an id supplied by a provider.
            val info = manager.getAppWidgetInfo(request.id)
            if (info == null || info.provider != request.provider) {
                discard(R.string.widget_setup_failed)
            } else if (info.configure != null && !request.configuring) {
                pending = request.copy(configuring = true)
                // The system can launch an unexported configuration Activity for its host.
                host.startAppWidgetConfigureActivityForResult(activity, request.id, 0, CONFIGURE, null)
            } else if (onReady(request.id)) {
                pending = null
            } else {
                discard(R.string.widget_no_room)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot configure widget", e)
            discard(R.string.widget_setup_failed)
        }
    }

    /** AppWidgetHost uses the platform result API for its configuration activity. */
    fun handleResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != CONFIGURE) return false
        val request = pending
        if (request?.configuring == true) {
            if (resultCode == Activity.RESULT_OK) continueSetup(request) else discard()
        }
        return true
    }

    suspend fun choices(): List<WidgetChoice> = withContext(Dispatchers.IO) {
        val pm = activity.packageManager
        if (!pm.hasSystemFeature(PackageManager.FEATURE_APP_WIDGETS)) return@withContext emptyList()
        val providers = try {
            manager.getInstalledProvidersForProfile(Process.myUserHandle())
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot list widgets", e)
            return@withContext emptyList()
        }
        val collator = Collator.getInstance()
        providers.mapNotNull { info ->
            if (info.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN == 0 ||
                (Build.VERSION.SDK_INT >= 28 &&
                    info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER != 0)
            ) return@mapNotNull null
            val app = try {
                @Suppress("DEPRECATION")
                pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
            } catch (_: PackageManager.NameNotFoundException) {
                return@mapNotNull null
            } catch (_: RuntimeException) {
                info.provider.packageName
            }
            val label = try { info.loadLabel(pm)?.trim().orEmpty() } catch (_: RuntimeException) { "" }
            WidgetChoice(info, label.ifBlank { app }, app)
        }.sortedWith(compareBy(collator) { item: WidgetChoice -> item.app }.thenBy(collator) { it.title })
    }

    fun create(id: Int): AppWidgetHostView? {
        return try {
            val info = manager.getAppWidgetInfo(id) ?: return null
            host.createView(activity, id, info).apply {
                // Debounce resize animations so providers receive just the settled size.
                val sendSize = Runnable {
                    if (width <= 0 || height <= 0 || !isAttachedToWindow) return@Runnable
                    val density = resources.displayMetrics.density
                    val w = (width / density).roundToInt()
                    val h = (height / density).roundToInt()
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            updateAppWidgetSize(Bundle(), listOf(SizeF(w.toFloat(), h.toFloat())))
                        } else {
                            @Suppress("DEPRECATION")
                            updateAppWidgetSize(Bundle(), w, h, w, h)
                        }
                    } catch (e: RuntimeException) {
                        Log.w(TAG, "Cannot report widget size", e)
                    }
                }
                addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
                    if (r - l != oldR - oldL || b - t != oldB - oldT) {
                        removeCallbacks(sendSize)
                        postDelayed(sendSize, 120L)
                    }
                }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Widget is unavailable", e)
            null
        }
    }
}
