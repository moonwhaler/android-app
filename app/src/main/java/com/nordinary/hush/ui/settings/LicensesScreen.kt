package com.nordinary.hush.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.nordinary.hush.R
import com.nordinary.hush.ui.components.DetailScaffold

@Composable
fun LicensesScreen(onBack: () -> Unit) {
  val libraries by produceLibraries()
  DetailScaffold(title = stringResource(R.string.oss_licenses), onBack = onBack) { padding ->
    LibrariesContainer(libraries, Modifier.fillMaxSize(), contentPadding = padding)
  }
}
