package com.nordinary.hush.ui.nav

import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.engine.source.recorded.CLIP_SAMPLE_RATE
import com.nordinary.hush.models.Credit
import com.nordinary.hush.ui.settings.SettingsPage
import com.nordinary.hush.useraudio.LoopRange
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object SettingsRoute

@Serializable
data class SettingsPageRoute(val page: SettingsPage)

@Serializable
data object LicensesRoute

@Serializable
data object PacksRoute

@Serializable
data object FreesoundRoute

@Serializable
data object RecorderRoute

/**
 * The loop editor for the audio of session [sessionId]: an imported file at [sourceUri], a recording, a Freesound
 * download credited to its author, or the user sound [soundId] named [soundName], which saving replaces. The loop of an
 * existing sound starts [loopStartSeconds] into the audio, lasts [loopSeconds] and has a crossfade of
 * [crossfadeSeconds].
 */
@Serializable
data class EditorRoute(
  val sessionId: String,
  val kind: UserSoundDto.Kind,
  val sourceUri: String? = null,
  val sourceName: String? = null,
  val creditTitle: String? = null,
  val creditAuthor: String? = null,
  val creditLicense: String? = null,
  val creditLicenseUrl: String? = null,
  val creditUrl: String? = null,
  val soundId: String? = null,
  val soundName: String? = null,
  val loopStartSeconds: Double? = null,
  val loopSeconds: Double? = null,
  val crossfadeSeconds: Double? = null,
) {
  val loop: LoopRange?
    get() {
      val start = loopStartSeconds ?: return null
      return LoopRange(start, start + (loopSeconds ?: return null), crossfadeSeconds ?: return null)
    }

  val credit: Credit?
    get() {
      return Credit(
        title = creditTitle ?: return null,
        author = creditAuthor ?: return null,
        license = creditLicense ?: return null,
        licenseUrl = creditLicenseUrl ?: return null,
        url = creditUrl ?: return null,
      )
    }

  companion object {
    /**
     * Edits [sound], whose audio is at [sourceUri] with the loop starting [loopStartSeconds] in.
     */
    fun forSound(sessionId: String, sound: UserSoundDto, sourceUri: String, loopStartSeconds: Double) = EditorRoute(
      sessionId = sessionId,
      kind = sound.kind,
      sourceUri = sourceUri,
      sourceName = sound.sourceName,
      soundId = sound.id,
      soundName = sound.name,
      loopStartSeconds = loopStartSeconds,
      loopSeconds = (sound.frames - sound.crossfadeFrames).toDouble() / CLIP_SAMPLE_RATE,
      crossfadeSeconds = sound.crossfadeFrames.toDouble() / CLIP_SAMPLE_RATE,
    )

    fun forDownload(sessionId: String, credit: Credit) = EditorRoute(
      sessionId = sessionId,
      kind = UserSoundDto.Kind.IMPORT,
      sourceName = credit.title,
      creditTitle = credit.title,
      creditAuthor = credit.author,
      creditLicense = credit.license,
      creditLicenseUrl = credit.licenseUrl,
      creditUrl = credit.url,
    )
  }
}
