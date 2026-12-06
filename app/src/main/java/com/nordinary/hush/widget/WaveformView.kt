package com.nordinary.hush.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors
import com.nordinary.hush.useraudio.downsamplePeaks

/**
 * Draws the peak levels of an audio file as bars and highlights a loop and its crossfade tail.
 */
class WaveformView @JvmOverloads constructor(
  context: Context,
  attrs: AttributeSet? = null,
  defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

  private val loopPaint = Paint().apply {
    color = MaterialColors.getColor(this@WaveformView, androidx.appcompat.R.attr.colorPrimary)
  }

  private val tailPaint = Paint().apply {
    color = MaterialColors.getColor(this@WaveformView, com.google.android.material.R.attr.colorTertiary)
  }

  private val outsidePaint = Paint().apply {
    color = MaterialColors.getColor(this@WaveformView, com.google.android.material.R.attr.colorOutlineVariant)
  }

  private var peaks = FloatArray(0)
  private var bars = FloatArray(0)
  private var duration = 0.0
  private var loopStart = 0.0
  private var loopEnd = 0.0
  private var tailEnd = 0.0

  /**
   * Sets the peaks of an audio file of [duration] seconds, spread evenly over its length.
   */
  fun setPeaks(peaks: FloatArray, duration: Double) {
    this.peaks = peaks
    this.duration = duration
    updateBars()
  }

  fun setLoop(start: Double, end: Double, crossfade: Double) {
    loopStart = start
    loopEnd = end
    tailEnd = end + crossfade
    invalidate()
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    updateBars()
  }

  override fun onDraw(canvas: Canvas) {
    if (bars.isEmpty() || duration <= 0) return
    val barWidth = width.toFloat() / bars.size
    val middle = height / 2F
    for (i in bars.indices) {
      val time = (i + 0.5) / bars.size * duration
      val paint = when {
        time in loopStart..loopEnd -> loopPaint
        time in loopEnd..tailEnd -> tailPaint
        else -> outsidePaint
      }

      val halfHeight = maxOf(1F, bars[i] * middle)
      canvas.drawRect(i * barWidth, middle - halfHeight, (i + 1) * barWidth - 1, middle + halfHeight, paint)
    }
  }

  private fun updateBars() {
    val count = width / (resources.displayMetrics.density * BAR_DP).toInt().coerceAtLeast(1)
    bars = if (count > 0) downsamplePeaks(peaks, count) else FloatArray(0)
    invalidate()
  }

  private companion object {
    const val BAR_DP = 3
  }
}
