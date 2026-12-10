package com.nordinary.hush.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nordinary.hush.R
import com.nordinary.hush.ui.theme.skyTopAppBarColors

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
  Box(Modifier.fillMaxSize().skyBackdrop(), contentAlignment = Alignment.TopCenter) {
    Scaffold(
      modifier = modifier.widthIn(max = DETAIL_MAX_WIDTH).nestedScroll(scrollBehavior.nestedScrollConnection),
      containerColor = Color.Transparent,
      contentColor = MaterialTheme.colorScheme.onBackground,
      topBar = {
        LargeFlexibleTopAppBar(
          title = { Text(title) },
          navigationIcon = { BackButton(onBack) },
          actions = { actions() },
          colors = skyTopAppBarColors(),
          scrollBehavior = scrollBehavior,
        )
      },
      floatingActionButton = floatingActionButton,
      snackbarHost = { SnackbarHost(LocalSnackbarHostState.current) },
    ) { padding ->
      // Content ends at the clear top bar and fades in below it once it scrolls.
      val scrolled = { scrollBehavior.state.contentOffset < 0F || scrollBehavior.state.collapsedFraction > 0F }
      Box(
        Modifier
          .padding(top = padding.calculateTopPadding())
          .clipToBounds()
          .fadeTop(TOP_FADE, scrolled),
      ) {
        content(PaddingValues(bottom = padding.calculateBottomPadding()))
      }
    }
  }
}

/**
 * The widest a detail screen grows, so its rows stay readable on tablets.
 */
private val DETAIL_MAX_WIDTH = 840.dp

private val TOP_FADE = 24.dp

@Composable
fun BackButton(onBack: () -> Unit) {
  IconButton(onClick = onBack) {
    Icon(painterResource(R.drawable.sym_arrow_back), contentDescription = stringResource(R.string.navigate_up))
  }
}
