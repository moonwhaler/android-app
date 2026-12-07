package com.nordinary.hush.ui.sounds

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nordinary.hush.R
import com.nordinary.hush.ui.components.LocalSnackbarHostState
import com.nordinary.hush.ui.nav.EditorRoute
import kotlinx.coroutines.launch

/**
 * Where the add-sounds sheet and the sound sheet of a user sound lead.
 */
class SoundActions(
  val browsePacks: () -> Unit,
  val searchFreesound: () -> Unit,
  val record: () -> Unit,
  val import: (Uri) -> Unit,
  val edit: (EditorRoute) -> Unit,
)

@Composable
fun SoundsTab(
  soundActions: SoundActions,
  contentPadding: PaddingValues,
  modifier: Modifier = Modifier,
  viewModel: SoundsViewModel = hiltViewModel(),
) {
  val sections by viewModel.sections.collectAsStateWithLifecycle()
  val states by viewModel.soundStates.collectAsStateWithLifecycle()
  val volumes by viewModel.soundVolumes.collectAsStateWithLifecycle()
  val query by viewModel.query.collectAsStateWithLifecycle()
  val source by viewModel.source.collectAsStateWithLifecycle()
  val hintDismissed by viewModel.isHintDismissed.collectAsStateWithLifecycle()
  val favourites by viewModel.favourites.collectAsStateWithLifecycle()
  var sheetSoundId by rememberSaveable { mutableStateOf<String?>(null) }
  var showAddSheet by rememberSaveable { mutableStateOf(false) }
  val gridState = rememberLazyGridState()
  val fabExpanded by remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }
  val snackbar = LocalSnackbarHostState.current
  val resources = LocalResources.current
  val scope = rememberCoroutineScope()
  val importAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    uri?.also(soundActions.import)
  }

  LaunchedEffect(viewModel) {
    viewModel.messages.collect { snackbar.showSnackbar(resources.getString(it)) }
  }

  Box(modifier.fillMaxSize()) {
    LazyVerticalGrid(
      columns = GridCells.Adaptive(108.dp),
      state = gridState,
      contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = contentPadding.calculateTopPadding(),
        bottom = contentPadding.calculateBottomPadding() + 96.dp,
      ),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      fullWidth("search") {
        SearchField(query, onQueryChange = { viewModel.query.value = it })
      }

      fullWidth("sources") {
        SourceChips(source, onSelect = { viewModel.source.value = it })
      }

      if (!hintDismissed) {
        fullWidth("hint") { HintCard(onDismiss = viewModel::dismissHint) }
      }

      val loaded = sections ?: return@LazyVerticalGrid
      if (loaded.isEmpty()) {
        fullWidth("empty") {
          Text(
            text = stringResource(if (query.isBlank()) R.string.no_sounds_in_source else R.string.no_matching_sounds),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 32.dp, horizontal = 8.dp),
          )
        }
      }

      loaded.forEach { section ->
        fullWidth("header-${section.key}") {
          SectionHeader(
            title = stringResource(section.title),
            collapsed = section.collapsed,
            onToggle = { viewModel.setCollapsed(section.key, !section.collapsed) },
          )
        }

        if (!section.collapsed) {
          items(section.sounds, key = { "${section.key}-${it.id}" }) { sound ->
            SoundTile(
              sound = sound,
              state = states[sound.id],
              volume = volumes[sound.id] ?: 1F,
              favourite = sound.id in favourites,
              onClick = { viewModel.toggle(sound) },
              onLongClick = { sheetSoundId = sound.id },
              modifier = Modifier.animateItem(),
            )
          }
        }
      }
    }

    val addSoundsLabel = stringResource(R.string.add_sounds)
    ExtendedFloatingActionButton(
      onClick = { showAddSheet = true },
      expanded = fabExpanded,
      icon = { Icon(painterResource(R.drawable.sym_add), contentDescription = null) },
      text = { Text(addSoundsLabel) },
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .semantics { contentDescription = addSoundsLabel }
        .padding(end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
    )
  }

  val sheetSound = sheetSoundId?.let { id -> sections?.flatMap { it.sounds }?.find { it.id == id } }
  if (sheetSound != null) {
    SoundSheet(
      sound = sheetSound,
      state = states[sheetSound.id],
      volume = volumes[sheetSound.id] ?: 1F,
      favourite = sheetSound.id in favourites,
      viewModel = viewModel,
      onEdit = {
        scope.launch {
          sheetSoundId = null
          viewModel.editRoute(sheetSound.id)?.also(soundActions.edit)
        }
      },
      onDismiss = { sheetSoundId = null },
    )
  }

  if (showAddSheet) {
    AddSoundsSheet(
      actions = soundActions,
      onImport = { importAudio.launch(arrayOf("audio/*")) },
      onDismiss = { showAddSheet = false },
    )
  }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) {
  item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
  TextField(
    value = query,
    onValueChange = onQueryChange,
    placeholder = { Text(stringResource(R.string.search_sounds)) },
    leadingIcon = { Icon(painterResource(R.drawable.sym_search), contentDescription = null) },
    trailingIcon = {
      if (query.isNotEmpty()) {
        IconButton(onClick = { onQueryChange("") }) {
          Icon(painterResource(R.drawable.sym_close), contentDescription = stringResource(R.string.clear_search))
        }
      }
    },
    singleLine = true,
    shape = RoundedCornerShape(28.dp),
    colors = TextFieldDefaults.colors(
      focusedIndicatorColor = Color.Transparent,
      unfocusedIndicatorColor = Color.Transparent,
      focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ),
    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
  )
}

@Composable
private fun SourceChips(selected: SoundsViewModel.SourceFilter, onSelect: (SoundsViewModel.SourceFilter) -> Unit) {
  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    items(SoundsViewModel.SourceFilter.entries) { filter ->
      FilterChip(
        selected = filter == selected,
        onClick = { onSelect(filter) },
        label = { Text(stringResource(filter.label)) },
      )
    }
  }
}

@Composable
private fun HintCard(onDismiss: () -> Unit) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    shape = RoundedCornerShape(24.dp),
  ) {
    Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
      Text(stringResource(R.string.library_hint_title), style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(4.dp))
      Text(stringResource(R.string.library_hint), style = MaterialTheme.typography.bodyMedium)
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.align(Alignment.End),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
      ) {
        Text(stringResource(R.string.got_it))
      }
    }
  }
}

@Composable
private fun SectionHeader(title: String, collapsed: Boolean, onToggle: () -> Unit) {
  val rotation by animateFloatAsState(if (collapsed) -90F else 0F)
  val state = stringResource(if (collapsed) R.string.collapsed else R.string.expanded)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 12.dp)
      .clickable(onClick = onToggle)
      .semantics {
        heading()
        stateDescription = state
      }
      .padding(vertical = 8.dp, horizontal = 4.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.weight(1F),
    )

    Icon(
      painterResource(R.drawable.sym_expand_more),
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.rotate(rotation),
    )
  }
}
