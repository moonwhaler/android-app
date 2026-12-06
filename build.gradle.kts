plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.ksp) apply false
  alias(libs.plugins.hilt) apply false
  alias(libs.plugins.navigation.safeargs) apply false
  alias(libs.plugins.aboutlibraries) apply false
  alias(libs.plugins.spotless)
}

spotless {
  kotlin {
    target("app/src/**/*.kt")
    ktlint(libs.versions.ktlint.get())
  }
  kotlinGradle {
    target("*.gradle.kts", "app/*.gradle.kts")
    ktlint(libs.versions.ktlint.get())
  }
}
