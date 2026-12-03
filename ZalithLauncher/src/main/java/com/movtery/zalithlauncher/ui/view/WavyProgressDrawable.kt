package com.movtery.zalithlauncher.ui.view

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.AttributeSet
import androidx.core.content.res.ResourcesCompat
import com.movtery.zalithlauncher.R
import org.xmlpull.v1.XmlPullParser
import kotlin.math.PI
import kotlin.math.sin

/**
 * خط تنزيل متموج (يتحرك). يُستخدم كجذر لملف view_text_progressbar.xml،
 * و ProgressBar يضبط له level تلقائياً (0..10000).
 */
class WavyProgressDrawable : Drawable() {
    private var waveColor = 0xFFBFE9FF.toInt()
    private var trackColor = 0x40BFE9FF

    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val tick = Runnable { invalidateSelf() }

    override fun inflate(r: Resources, parser: XmlPullParser, attrs: AttributeSet, theme: Resources.Theme?) {
        super.inflate(r, parser, attrs, theme)
        waveColor = ResourcesCompat.getColor(r, R.color.progress_wave, theme)
        trackColor = ResourcesCompat.getColor(r, R.color.progress_wave_track, theme)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val h = b.height().toFloat()
        val stroke = h * 0.14f
        val amp = h * 0.16f
        val wavelength = h * 1.1f
        val cy = b.exactCenterY()
        val left = b.left + stroke / 2f
        val right = b.right - stroke / 2f

        trackPaint.color = trackColor
        trackPaint.strokeWidth = stroke
        canvas.drawLine(left, cy, right, cy, trackPaint)

        val end = left + (right - left) * (level / 10000f)
        if (end > left) {
            val phase = (SystemClock.uptimeMillis() % 1200L) / 1200f * (2f * PI.toFloat())
            wavePaint.color = waveColor
            wavePaint.strokeWidth = stroke
            path.rewind()
            var x = left
            path.moveTo(x, cy + amp * sin(-phase))
            while (x < end) {
                x = minOf(x + 3f, end)
                val y = cy + amp * sin(2f * PI.toFloat() * (x - left) / wavelength - phase)
                path.lineTo(x, y)
            }
            canvas.drawPath(path, wavePaint)
        }
        // حرّك الموجة
        if (isVisible) scheduleSelf(tick, SystemClock.uptimeMillis() + 16L)
    }

    override fun onLevelChange(level: Int): Boolean { invalidateSelf(); return true }
    override fun setAlpha(alpha: Int) { wavePaint.alpha = alpha; trackPaint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) {
        wavePaint.colorFilter = colorFilter; trackPaint.colorFilter = colorFilter
    }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
