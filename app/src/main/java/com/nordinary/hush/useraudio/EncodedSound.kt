package com.nordinary.hush.useraudio

import java.io.File

/**
 * An Opus [file] at 48 kHz with [frames] of audio: a loop followed by a tail of [crossfadeFrames].
 * [channels] is the channel count of the stored audio.
 */
data class EncodedSound(val file: File, val frames: Int, val crossfadeFrames: Int, val channels: Int)
