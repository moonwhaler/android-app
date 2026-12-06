plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.ksp) apply false
  alias(libs.plugins.hilt) apply false
  alias(libs.plugins.navigation.safeargs) apply false
  alias(libs.plugins.aboutlibraries) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.kotlin.serialization) apply false
  alias(libs.plugins.spotless)
}

val ktlintRules =
  mapOf(
    "ktlint_code_style" to "intellij_idea",
    "max_line_length" to "120",
    "ktlint_standard_function-naming" to "disabled",
    "ktlint_standard_no-wildcard-imports" to "disabled",
    "ktlint_standard_property-naming" to "disabled",
    "ktlint_standard_filename" to "disabled",
    "ktlint_standard_function-signature" to "disabled",
    "ktlint_standard_class-signature" to "disabled",
    "ktlint_standard_multiline-expression-wrapping" to "disabled",
    "ktlint_standard_chain-method-continuation" to "disabled",
    "ktlint_standard_function-expression-body" to "disabled",
    "ktlint_standard_annotation" to "disabled",
    "ktlint_standard_blank-line-before-declaration" to "disabled",
    "ktlint_standard_no-blank-line-in-list" to "disabled",
    "ktlint_standard_string-template-indent" to "disabled",
    "ktlint_standard_if-else-wrapping" to "disabled",
    "ktlint_standard_backing-property-naming" to "disabled",
  )

spotless {
  kotlin {
    target("app/src/**/*.kt")
    ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
  }
  kotlinGradle {
    target("*.gradle.kts", "app/*.gradle.kts")
    ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
  }
}
