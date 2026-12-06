package com.nordinary.hush.engine.source.dsp

/**
 * Turns white noise into pink noise (-3 dB per octave) with Paul Kellet's refined filter.
 */
class PinkFilter {

  private var b0 = 0F
  private var b1 = 0F
  private var b2 = 0F
  private var b3 = 0F
  private var b4 = 0F
  private var b5 = 0F
  private var b6 = 0F

  fun process(white: Float): Float {
    b0 = 0.99886F * b0 + white * 0.0555179F
    b1 = 0.99332F * b1 + white * 0.0750759F
    b2 = 0.96900F * b2 + white * 0.1538520F
    b3 = 0.86650F * b3 + white * 0.3104856F
    b4 = 0.55000F * b4 + white * 0.5329522F
    b5 = -0.7616F * b5 - white * 0.0168980F
    val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362F
    b6 = white * 0.115926F
    return pink
  }
}
