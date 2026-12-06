package com.github.ashutoshgngwr.noice.models

data class PresetsExport(
  val version: String = VERSION_STRING,
  val presets: List<Preset>,
  val exportedAt: String,
) {

  companion object {
    const val VERSION_STRING = "v1"
  }
}
