package dev.terra.code

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.lang.ref.WeakReference
import kotlin.math.*

/** Both entry points run on Main in the app process. The model service remains isolated. */
internal object OverlayLink {
    val active = MutableStateFlow<String?>(null)
    val revision = MutableStateFlow(0L)
    var service = WeakReference<OverlayService>(null)
    var generating = false
    fun stop(context: Context) {
        val intent = Intent(context, OverlayService::class.java)
        context.stopService(intent)
    }
    fun start(context: Context, bot: LittleTerra) {
        if (!Settings.canDrawOverlays(context)) return context.notifyUser(R.string.lt_allow)
        try {
            ContextCompat.startForegroundService(context,
                Intent(context, OverlayService::class.java).putExtra("character", bot.id))
        } catch (_: RuntimeException) { context.notifyUser(R.string.lt_overlay_fail) }
    }
}

private const val STOP = "dev.terra.code.STOP_CHARACTER"
private const val CHANNEL = "little_terras"
private const val NOTICE = 4182

/** No accessibility service, screen capture, clipboard access, or background microphone. */
class OverlayService : Service() {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Main.immediate + job)
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val prefs by lazy { getSharedPreferences("terra_chat", MODE_PRIVATE) }
    private val positions by lazy { getSharedPreferences("floating_positions", MODE_PRIVATE) }
    private var profile: LittleTerra? = null
    private var pack: SpritePack? = null
    private var loading: Job? = null
    private var reply: Job? = null
    private var animation: Job? = null
    private var speaker: LocalSpeaker? = null
    private var surface: LinearLayout? = null
    private var image: ImageView? = null
    private var emoji: TextView? = null
    private var answer: TextView? = null
    private var input: EditText? = null
    private var send: Button? = null
    private var status: TextView? = null
    private var voice: Button? = null
    private var expanded = false
    private var talking = false
    private var sentence = ""
    private var sources: List<WebHit> = emptyList()
    private var draft = ""
    private var info = ""
    private var startX = .86f
    private var startY = .35f
    private val off = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            speaker?.stop()
            if (expanded) render(false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(this, off, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun foreground(bot: LittleTerra) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.lt_channel),
            NotificationManager.IMPORTANCE_LOW))
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
        val stop = PendingIntent.getService(this, 1, Intent(this, OverlayService::class.java).setAction(STOP), flags)
        val n = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.mark)
            .setContentTitle(getString(R.string.lt_running, bot.name))
            .setContentText(getString(R.string.lt_running_hint)).setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.lt_stop), stop).build()).build()
        startForeground(NOTICE, n)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra("character")
        val next = readBots(prefs.getString("bots", null)).find { it.id == id }
        if (intent?.action == STOP || next == null || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            foreground(next)
        } catch (_: RuntimeException) {
            notifyUser(R.string.lt_overlay_fail)
            stopSelf()
            return START_NOT_STICKY
        }
        reset()
        profile = next
        startX = positions.getFloat("x", .86f)
        startY = positions.getFloat("y", .35f)
        sentence = next.greeting.ifBlank { getString(R.string.ai_default_hi, next.name) }
        OverlayLink.service = WeakReference(this)
        OverlayLink.active.value = next.id
        loading = scope.launch {
            try {
                val sprites = withContext(Dispatchers.IO) { loadSpritePack(applicationContext, next.id) }
                pack = sprites
                speaker = LocalSpeaker(applicationContext, ::animateFrames, sprites.pitch, sprites.rate) {
                    info = getString(R.string.lt_voice_fail)
                    status?.text = info
                    status?.visibility = View.VISIBLE
                    if (!expanded) notifyUser(R.string.lt_voice_fail)
                    silentMotion()
                }
                render(false)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { notifyUser(R.string.lt_overlay_fail); stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun round(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }
    private val ink = Color.rgb(234, 247, 246)
    private val ocean = Color.rgb(20, 38, 43)
    private val mint = Color.rgb(125, 232, 203)
    private fun button(label: String, description: Int, main: Boolean = false, action: () -> Unit) =
        Button(this).apply {
            text = label
            contentDescription = getString(description)
            setTextColor(if (main) ocean else mint)
            background = round(if (main) mint else Color.TRANSPARENT, 20)
            isAllCaps = false
            textSize = if (label.length < 3) 20f else 13f
            minWidth = 0
            minimumWidth = 0
            minimumHeight = 0
            setPadding(dp(6), 0, dp(6), 0)
            setOnClickListener { action() }
        }

    private fun removeSurface() {
        val root = surface
        if (root != null) {
            input?.let {
                draft = it.text.toString()
                getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken, 0)
            }
            runCatching { wm.removeViewImmediate(root) }
        }
        image = null; emoji = null; surface = null
        answer = null; input = null; status = null; voice = null; send = null
    }

    @Suppress("DEPRECATION")
    private fun render(panel: Boolean) {
        val model = profile ?: return
        val sprites = pack ?: return
        removeSurface()
        if (!Settings.canDrawOverlays(this)) return stopSelf()
        expanded = panel
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val dim = minOf(dp(sprites.sizeDp), w * 2 / 3, h / 2)
        val width = if (panel) min(dp(356), w - dp(16)) else dim
        val root = object : LinearLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && panel) {
                    if (event.action == KeyEvent.ACTION_UP) render(false)
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_HORIZONTAL
        surface = root
        val flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            (if (panel) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        val params = WindowManager.LayoutParams(width, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = ((w - width) * startX).roundToInt().coerceAtLeast(0)
            y = if (panel) dp(8) else ((h - dim - dp(56)).coerceAtLeast(0) * startY).roundToInt()
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            title = "TerraCode · LittleTerras"
        }
        val avatar = if (sprites.frames.isNotEmpty()) ImageView(this).also {
            image = it
            it.scaleType = ImageView.ScaleType.FIT_CENTER
            it.setImageBitmap(sprites.frames.first())
        } else TextView(this).also {
            emoji = it
            it.gravity = Gravity.CENTER
            it.text = model.avatar
            it.setTextColor(mint)
            it.textSize = if (panel) 24f else sprites.sizeDp.coerceAtMost(160) * .49f
            it.background = round(ocean, 100)
        }
        avatar.contentDescription = getString(R.string.lt_running, model.name)
        avatar.setOnClickListener { render(!panel) }
        if (panel) {
            root.background = round(ocean, 24)
            root.setPadding(dp(12), dp(6), dp(12), dp(10))
            val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            if (sprites.frames.isNotEmpty() && h >= dp(610)) {
                val side = minOf(dp(130), dim)
                root.addView(avatar, side, side)
            } else bar.addView(avatar, dp(48), dp(48))
            bar.addView(TextView(this).apply {
                text = model.name
                setTextColor(ink)
                setPadding(dp(8), 0, 0, 0)
                textSize = 17f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, -2, 1f))
            val toggle = button("▶", R.string.lt_replay) {
                if (talking) speaker?.stop() else speaker?.say(sentence)
            }
            voice = toggle
            bar.addView(toggle, dp(44), dp(48))
            bar.addView(button("−", R.string.lt_collapse) { render(false) }, dp(44), dp(48))
            bar.addView(button("×", R.string.lt_stop) { stopSelf() }, dp(44), dp(48))
            root.addView(bar, -1, -2)
            val replyText = TextView(this).apply {
                text = if (reply == null) linkedAnswer() else getString(R.string.chat_generating)
                textSize = 16f
                setTextColor(ink)
                maxHeight = min(dp(178), h / 5)
                setLinkTextColor(mint)
                movementMethod = android.text.method.LinkMovementMethod.getInstance()
                isVerticalScrollBarEnabled = true
                setPadding(dp(6), dp(6), dp(6), dp(10))
            }
            answer = replyText
            root.addView(replyText, -1, -2)
            val hint = TextView(this).apply {
                text = info
                textSize = 12f
                setTextColor(mint)
                visibility = if (info.isBlank()) View.GONE else View.VISIBLE
                maxLines = 2
            }
            status = hint
            root.addView(hint, -1, -2)
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            val field = EditText(this).apply {
                setText(draft)
                setSelection(length())
                setHint(getString(R.string.ai_bot_hint, model.name))
                setTextColor(ink)
                setHintTextColor(Color.LTGRAY)
                setPadding(dp(12), 0, dp(8), 0)
                setSingleLine()
                imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                filters = arrayOf(InputFilter.LengthFilter(2048))
                textSize = 15f
                background = round(Color.rgb(38, 58, 64), 22)
                setOnEditorActionListener { _, action, _ ->
                    if (action == EditorInfo.IME_ACTION_SEND) { if (reply == null) ask(); true } else false
                }
            }
            input = field
            row.addView(field, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
            val submit = button("↑", R.string.lt_ask, true) { if (reply != null) reply?.cancel() else ask() }
            send = submit
            row.addView(submit, dp(48), dp(48))
            root.addView(row, -1, -2)
            controls()
        } else {
            root.addView(avatar, dim, dim)
            draggable(avatar, params, w - dim, h - dim - dp(56))
        }
        try { wm.addView(root, params) }
        catch (_: RuntimeException) { notifyUser(R.string.lt_overlay_fail); stopSelf() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun draggable(view: View, params: WindowManager.LayoutParams, maxX: Int, maxY: Int) {
        var dx = 0f; var dy = 0f
        var px = 0; var py = 0
        var moved = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        view.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dx = e.rawX; dy = e.rawY; px = params.x; py = params.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val x = e.rawX - dx; val y = e.rawY - dy
                    if (abs(x) > slop || abs(y) > slop) moved = true
                    if (moved) {
                        params.x = (px + x.roundToInt()).coerceIn(0, maxX.coerceAtLeast(0))
                        params.y = (py + y.roundToInt()).coerceIn(0, maxY.coerceAtLeast(0))
                        startX = params.x.toFloat() / maxX.coerceAtLeast(1)
                        startY = params.y.toFloat() / maxY.coerceAtLeast(1)
                        runCatching { wm.updateViewLayout(surface, params) }.onFailure { stopSelf() }
                    }
                }
                MotionEvent.ACTION_UP -> if (moved) {
                    positions.edit().putFloat("x", startX).putFloat("y", startY).apply()
                } else view.performClick()
            }
            true
        }
    }

    private fun controls() {
        val generating = reply != null
        input?.isEnabled = !generating
        send?.text = if (generating) "■" else "↑"
        send?.contentDescription = getString(if (generating) R.string.chat_stop else R.string.lt_ask)
        voice?.isEnabled = !generating
        voice?.text = if (talking) "■" else "▶"
        voice?.contentDescription = getString(if (talking) R.string.lt_silence else R.string.lt_replay)
    }

    private fun showInfo(res: Int) {
        info = getString(res)
        status?.text = info
        status?.visibility = View.VISIBLE
        if (!expanded) notifyUser(res)
    }

    private var silentJob: Job? = null
    private fun silentMotion() {
        animateFrames(true)
        silentJob = scope.launch {
            delay((sentence.length * 52L).coerceIn(1500L, 15000L))
            animateFrames(false)
        }
    }

    private fun animateFrames(on: Boolean) {
        silentJob?.cancel()
        silentJob = null
        animation?.cancel()
        animation = null
        talking = on
        controls()
        val sprites = pack ?: return
        if (!on) {
            sprites.frames.firstOrNull()?.let { image?.setImageBitmap(it) }
            emoji?.scaleX = 1f
            emoji?.scaleY = 1f
            return
        }
        if (sprites.frames.size == 1) return
        animation = scope.launch {
            var tick = 0
            while (isActive) {
                if (sprites.frames.isNotEmpty()) {
                    val index = spriteFrameIndex(sprites.frames.size, true, tick)
                    image?.setImageBitmap(sprites.frames[index])
                } else {
                    val scale = if (tick % 2 == 0) .93f else 1f
                    emoji?.scaleX = scale
                    emoji?.scaleY = scale
                }
                tick++
                delay(sprites.intervalMs.toLong().coerceAtLeast(80L))
            }
        }
    }

    // Display verified result links separately so the voice never reads URLs.
    private fun linkedAnswer(): CharSequence {
        if (sources.isEmpty()) return sentence
        val body = android.text.SpannableStringBuilder(sentence)
        sources.forEachIndexed { index, hit ->
            val url = safeResultUrl(hit.url) ?: return@forEachIndexed
            val uri = android.net.Uri.parse(url)
            body.append("\n\n")
            val start = body.length
            body.append("[${index + 1}] ${uri.host} · ${hit.title}")
            body.setSpan(object : android.text.style.ClickableSpan() {
                override fun onClick(widget: View) {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: RuntimeException) { showInfo(R.string.lm_web_error) }
                }
            }, start, body.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (hit.snippet.isNotBlank()) body.append("\n").append(hit.snippet)
        }
        return body
    }

    /** Also invoked for an answer sent from the normal LittleTerras tab. */
    internal fun receive(botId: String, text: String, hits: List<WebHit> = emptyList()) {
        if (profile?.id != botId || !job.isActive) return
        sentence = text
        sources = hits
        answer?.text = linkedAnswer()
        answer?.scrollTo(0, 0)
        info = ""
        status?.visibility = View.GONE
        if (pack?.speak == true) speaker?.say(text) else silentMotion()
    }

    private fun ask() {
        val bot = profile ?: return
        val question = input?.text?.toString()?.trim().orEmpty()
        if (question.isEmpty() || reply != null) return
        if (OverlayLink.generating || ModelTransfer.state.value.busy || LiteTransfer.state.value.busy) return showInfo(R.string.lt_wait)
        val store = Dialogs(this, Space.BOTS.owner(bot))
        val current = store.open()
        if (store.peek(current.id) == null && store.index().size >= Dialogs.MAX) return showInfo(R.string.ai_full)
        speaker?.stop()
        input?.let { getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken, 0) }
        info = ""
        status?.visibility = View.GONE
        answer?.text = getString(R.string.chat_generating)
        OverlayLink.generating = true
        reply = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val hasFile = supportsLocalGguf() && terraModelName().isNotBlank()
                val lite = supportsLocalGguf() && liteName().isNotBlank()
                val choice = backendChoice(prefs.getString("engine", null), prefs.getBoolean("local", true), hasFile, lite)
                val preview = choice == BackendChoice.PREVIEW
                val nano = choice in setOf(BackendChoice.NANO, BackendChoice.PREVIEW) &&
                    withTimeoutOrNull(6000L) { checkNano(preview = preview) } == NanoStatus.READY
                val custom = chatRule("${Space.BOTS.owner(bot)}/${current.id}")?.prompt
                val ru = resources.configuration.locales[0].language == "ru"
                val rule = instructions(Space.BOTS, bot, null, ru, custom)
                if (!nano && !lite && !hasFile) return@launch showInfo(R.string.lt_model_first)
                val mode = prefs.webMode(Space.BOTS.owner(bot))
                val usingLite = !nano && (choice == BackendChoice.LITE || (!hasFile && lite))
                val result = answerWithSearch(question, mode, ru, getString(R.string.lm_web_final),
                    liteModelName = if (usingLite) liteName() else "",
                    progress = { step, value -> answer?.text = value.ifBlank { getString(step.label) } }
                ) { prompt, extra, emit ->
                    val previous = current.messages.contextWindow(prompt, (custom?.length ?: 0) + extra.length)
                    when {
                        nano -> askNano(rule + extra, previous, prompt, preview)
                        usingLite -> generateGguf(applicationContext,
                            liteModel(), prefs.getBoolean(LITE_GPU_PREF, true), rule + extra, previous, prompt, emit)
                        else -> generateGguf(applicationContext, terraModel(), prefs.getBoolean("gpu", true),
                            rule + extra, previous, prompt, emit)
                    }
                }
                ensureActive()
                if (result.notice != 0) return@launch showInfo(result.notice)
                check(result.text.isNotBlank())
                // A request may outlive a thread switch or explicit deletion.
                val latest = store.peek(current.id)
                if (store.currentId() != current.id || (latest == null && current.messages.isNotEmpty()) ||
                    readBots(prefs.getString("bots", null)).none { it == bot }) {
                    return@launch showInfo(R.string.lt_changed)
                }
                store.save((latest ?: current).answered(question, result.text, false, result.hits))
                OverlayLink.revision.value++
                draft = ""
                input?.setText("")
                receive(bot.id, result.text, result.hits)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { showInfo(R.string.chat_failed) }
            catch (_: LinkageError) { showInfo(R.string.chat_failed) }
            finally {
                OverlayLink.generating = false
                reply = null
                answer?.text = linkedAnswer()
                controls()
            }
        }
        controls()
        reply?.start()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (pack != null) render(expanded)
    }

    private fun reset() {
        loading?.cancel()
        reply?.cancel()
        speaker?.close()
        speaker = null
        silentJob?.cancel()
        animation?.cancel()
        removeSurface()
        draft = ""
        sentence = ""
        sources = emptyList()
        info = ""
        profile = null
        pack = null
    }

    override fun onDestroy() {
        if (OverlayLink.service.get() === this) {
            OverlayLink.service.clear()
            OverlayLink.active.value = null
        }
        job.cancel()
        reset()
        runCatching { unregisterReceiver(off) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
