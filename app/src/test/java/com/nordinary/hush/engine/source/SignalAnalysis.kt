package com.nordinary.hush.engine.source

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Renders [frames] stereo frames from [source] in blocks of [blockSize] frames.
 */
fun renderFrames(source: SoundSource, frames: Int, blockSize: Int = 1024): FloatArray {
  val out = FloatArray(frames * 2)
  val block = FloatArray(blockSize * 2)
  var done = 0
  while (done < frames) {
    val n = minOf(blockSize, frames - done)
    source.render(block, n)
    block.copyInto(out, done * 2, 0, n * 2)
    done += n
  }

  return out
}

fun channel(interleaved: FloatArray, index: Int): FloatArray =
  FloatArray(interleaved.size / 2) { interleaved[it * 2 + index] }

/**
 * Averaged power spectral density (Welch method, Hann window, no overlap).
 */
fun powerSpectrum(signal: FloatArray, size: Int = 8192): DoubleArray {
  val window = DoubleArray(size) { 0.5 - 0.5 * cos(2 * PI * it / size) }
  val psd = DoubleArray(size / 2)
  val re = DoubleArray(size)
  val im = DoubleArray(size)
  val segments = signal.size / size
  for (s in 0 until segments) {
    for (i in 0 until size) {
      re[i] = signal[s * size + i] * window[i]
      im[i] = 0.0
    }

    fft(re, im)
    for (k in psd.indices) psd[k] += re[k] * re[k] + im[k] * im[k]
  }

  return psd
}

/**
 * Mean power spectral density in dB for octave bands centred at 62.5 Hz * 2^n whose edges lie
 * within [low, high]. Returns pairs of (log2 of the centre frequency, level in dB).
 */
fun octaveLevels(psd: DoubleArray, sampleRate: Int, low: Double, high: Double): List<Pair<Double, Double>> {
  val binWidth = sampleRate.toDouble() / (psd.size * 2)
  val result = mutableListOf<Pair<Double, Double>>()
  var centre = 62.5
  while (centre * sqrt(2.0) <= high) {
    if (centre / sqrt(2.0) >= low) {
      val from = (centre / sqrt(2.0) / binWidth).toInt()
      val to = (centre * sqrt(2.0) / binWidth).toInt()
      val mean = (from..to).sumOf { psd[it] } / (to - from + 1)
      result += log2(centre) to 10 * log10(mean)
    }

    centre *= 2
  }

  return result
}

/**
 * Least-squares slope in dB per octave.
 */
fun slope(points: List<Pair<Double, Double>>): Double {
  val mx = points.sumOf { it.first } / points.size
  val my = points.sumOf { it.second } / points.size
  val num = points.sumOf { (it.first - mx) * (it.second - my) }
  val den = points.sumOf { (it.first - mx) * (it.first - mx) }
  return num / den
}

fun rmsDb(signal: FloatArray): Double = 10 * log10(signal.sumOf { it.toDouble() * it } / signal.size)

/**
 * RMS level in dB after the ITU-R BS.1770 K-weighting filter (coefficients for 48 kHz).
 */
fun kWeightedRmsDb(signal: FloatArray): Double {
  val shelf = Iir(
    doubleArrayOf(1.53512485958697, -2.69169618940638, 1.19839281085285),
    doubleArrayOf(-1.69065929318241, 0.73248077421585),
  )
  val highPass = Iir(doubleArrayOf(1.0, -2.0, 1.0), doubleArrayOf(-1.99004745483398, 0.99007225036621))
  var sum = 0.0
  for (x in signal) {
    val y = highPass.process(shelf.process(x.toDouble()))
    sum += y * y
  }

  return 10 * log10(sum / signal.size)
}

fun correlation(a: FloatArray, b: FloatArray): Double {
  val ma = a.average()
  val mb = b.average()
  var ab = 0.0
  var aa = 0.0
  var bb = 0.0
  for (i in a.indices) {
    val da = a[i] - ma
    val db = b[i] - mb
    ab += da * db
    aa += da * da
    bb += db * db
  }

  return ab / sqrt(aa * bb)
}

private class Iir(private val b: DoubleArray, private val a: DoubleArray) {
  private var z1 = 0.0
  private var z2 = 0.0

  fun process(x: Double): Double {
    val y = b[0] * x + z1
    z1 = b[1] * x - a[0] * y + z2
    z2 = b[2] * x - a[1] * y
    return y
  }
}

private fun fft(re: DoubleArray, im: DoubleArray) {
  val n = re.size
  var j = 0
  for (i in 1 until n) {
    var bit = n shr 1
    while (j and bit != 0) {
      j = j xor bit
      bit = bit shr 1
    }

    j = j xor bit
    if (i < j) {
      re[i] = re[j].also { re[j] = re[i] }
      im[i] = im[j].also { im[j] = im[i] }
    }
  }

  var length = 2
  while (length <= n) {
    val angle = -2 * PI / length
    for (start in 0 until n step length) {
      for (k in 0 until length / 2) {
        val wr = cos(angle * k)
        val wi = sin(angle * k)
        val a = start + k
        val b = a + length / 2
        val tr = re[b] * wr - im[b] * wi
        val ti = re[b] * wi + im[b] * wr
        re[b] = re[a] - tr
        im[b] = im[a] - ti
        re[a] += tr
        im[a] += ti
      }
    }

    length = length shl 1
  }
}
