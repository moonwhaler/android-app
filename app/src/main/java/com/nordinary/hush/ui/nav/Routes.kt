package com.nordinary.hush.ui.nav

import com.nordinary.hush.data.models.UserSoundDto
import com.nordinary.hush.models.Credit
import com.nordinary.hush.ui.settings.SettingsPage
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
 * The loop editor for the audio of session [sessionId]: an imported file at [sourceUri], a recording or a Freesound
 * download credited to its author.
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
) {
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
