package com.nordinary.hush.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nordinary.hush.R

/**
 * A screen with a large collapsing title, a back button and the app's snackbar host.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScaffold(
  title: String,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  actions: @Composable () -> Unit = {},
  floatingActionButton: @Composable () -> Unit = {},
  content: @Composable (PaddingValues) -> Unit,
) {
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  Box(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    Scaffold(
      modifier = modifier.widthIn(max = DETAIL_MAX_WIDTH).nestedScroll(scrollBehavior.nestedScrollConnection),
      topBar = {
        LargeFlexibleTopAppBar(
          title = { Text(title) },
          navigationIcon = { BackButton(onBack) },
          actions = { actions() },
          scrollBehavior = scrollBehavior,
        )
      },
      floatingActionButton = floatingActionButton,
      snackbarHost = { SnackbarHost(LocalSnackbarHostState.current) },
      content = content,
    )
  }
}

/**
 * The widest a detail screen grows, so its rows stay readable on tablets.
 */
private val DETAIL_MAX_WIDTH = 840.dp

@Composable
fun BackButton(onBack: () -> Unit) {
  IconButton(onClick = onBack) {
    Icon(painterResource(R.drawable.sym_arrow_back), contentDescription = stringResource(R.string.navigate_up))
  }
}
