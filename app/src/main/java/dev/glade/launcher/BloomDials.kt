package dev.glade.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.graphics.Typeface
import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import java.text.NumberFormat
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

private fun Offset.dialPoint(degrees: Float, radius: Float): Offset {
    val angle = Math.toRadians(degrees.toDouble())
    return this + Offset(sin(angle).toFloat() * radius, -cos(angle).toFloat() * radius)
}

// Join a rounded tip to a shallow valley every half hour mark.
private fun petals(center: Offset, radius: Float) = Path().apply {
    fun point(at: Float, r: Float) = center.dialPoint(at, radius * r)
    val first = point(0f, 1f)
    moveTo(first.x, first.y)
    repeat(24) { i ->
        val angle = i * 15f
        val tip = i % 2 == 0
        val a = point(angle + 6f, if (tip) 1.006f else .93f)
        val b = point(angle + 9f, if (tip) .93f else 1.006f)
        val end = point(angle + 15f, if (tip) .925f else 1f)
        cubicTo(a.x, a.y, b.x, b.y, end.x, end.y)
    }
    close()
}

@Composable
internal fun BloomClock(modifier: Modifier, light: Color, dark: Color, ink: Color) {
    val context = LocalContext.current
    var time by remember { mutableStateOf(Calendar.getInstance()) }
    // A slow first drawer render must never hold up a system TIME_TICK broadcast.
    // Re-align to wall time on each tick, on resume and after manual clock changes.
    LifecycleStartEffect(context) {
        val handler = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                handler.removeCallbacks(this)
                val now = Calendar.getInstance()
                time = now
                handler.postDelayed(this, 60_000L - now.timeInMillis % 60_000L)
            }
        }
        tick.run()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                tick.run()
            }
        }
        val filter = IntentFilter(Intent.ACTION_TIME_CHANGED).apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onStopOrDispose {
            handler.removeCallbacks(tick)
            context.unregisterReceiver(receiver)
        }
    }
    val description = DateFormat.getTimeFormat(context).format(time.time)
    val minute = time.get(Calendar.MINUTE)
    val hour = time.get(Calendar.HOUR) * 30f + minute * .5f
    Spacer(modifier.semantics { contentDescription = description }.drawWithCache {
        val d = size.minDimension
        val c = Offset(size.width * .5f, size.height * .5f)
        val face = petals(c, d * .497f)
        val glaze = Brush.verticalGradient(
            0f to lerp(light, Color.White, .12f),
            .48f to lerp(light, dark, .32f),
            1f to dark
        )
        val hourEnd = c.dialPoint(hour, d * .195f)
        val hourDot = c.dialPoint(hour, d * .367f)
        val minuteEnd = c.dialPoint(minute * 6f, d * .338f)
        onDrawBehind {
            drawPath(face, glaze)
            drawLine(ink.copy(alpha = .8f), c, hourEnd, d * .089f, StrokeCap.Round)
            drawCircle(ink, d * .043f, hourDot)
            drawLine(ink, c, minuteEnd, d * .068f, StrokeCap.Round)
            drawCircle(ink, d * .048f, c)
        }
    })
}

@Composable
internal fun BloomBattery(charge: Float?, modifier: Modifier, light: Color, dark: Color, ink: Color) {
    val level = charge?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val locale = LocalConfiguration.current.locales[0]
    val percent = remember(locale, level) {
        if (level != null) NumberFormat.getPercentInstance(locale).format(level) else "—"
    }
    val description = if (level == null) stringResource(R.string.bloom_charge_unknown)
        else stringResource(R.string.battery, percent)
    val progress by animateFloatAsState(level ?: 0f, tween(LocalAppearance.current.motion.duration(400)), label = "Battery level")
    Spacer(modifier.semantics { contentDescription = description }.drawWithCache {
        val d = size.minDimension
        val c = Offset(size.width * .5f, size.height * .5f)
        // A light hand on a dark clock must not turn the battery face white.
        val night = ink.luminance() > .5f
        val shade = if (night) Color.Black else ink
        val face = Brush.verticalGradient(
            0f to lerp(light, dark, .33f),
            .5f to lerp(dark, shade, .42f),
            1f to lerp(dark, shade, .72f)
        )
        val highlight = if (night) ink else lerp(light, Color.White, .62f)
        val ring = Brush.verticalGradient(listOf(highlight, if (night) lerp(light, ink, .64f) else light))
        val stroke = Stroke(width = d * .077f, cap = StrokeCap.Round)
        val start = c - Offset(d * .405f, d * .405f)
        val arcSize = Size(d * .81f, d * .81f)
        // Fit localized digits and the percent sign inside the ring at any dial size.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = highlight.toArgb()
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = d * .224f
            textSize *= (d * .61f / measureText(percent).coerceAtLeast(1f)).coerceAtMost(1f)
        }
        val baseline = c.y - (paint.ascent() + paint.descent()) / 2f
        onDrawBehind {
            drawCircle(face, d * .495f, c)
            drawArc(ink.copy(alpha = if (night) .18f else .39f), 63f, -306f, false, start, arcSize, style = stroke)
            if (progress > 0f) {
                drawArc(ring, 63f, -306f * progress, false, start, arcSize, style = stroke)
            }
            drawIntoCanvas { it.nativeCanvas.drawText(percent, c.x, baseline, paint) }
        }
    })
}
