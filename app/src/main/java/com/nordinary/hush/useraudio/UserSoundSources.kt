package com.nordinary.hush.useraudio

import android.content.Context
import java.io.File

/**
 * The audio file that an import or a recording session prepares for the user sound editor.
 */
fun userSoundSource(context: Context, sessionId: String): File {
  return File(File(context.cacheDir, "user_sound_sources").apply { mkdirs() }, sessionId)
}
