package com.sadad.app.feature.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.R
import com.sadad.app.feature.settings.ThemePreference
import com.sadad.app.requireGraph
import com.sadad.app.ui.components.CentredEmpty
import com.sadad.app.ui.components.PersonRow as SharedPersonRow
import com.sadad.app.ui.components.SadadButton
import com.sadad.app.ui.components.SadadFieldHint
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.balanceSign
import com.sadad.app.ui.components.sadadPageBackground

/** Stable handles the people tests find the screen's parts by. */
internal object PeopleTags {
  const val SCREEN = "people:screen"
  const val ADD = "people:add"
  const val FILTER = "people:filter"
  const val FILTER_CHIP = "people:filter-chip"
  const val SEARCH = "people:search"
  const val LIST = "people:list"
  const val TOTAL = "people:total"
  const val EMPTY = "people:empty"

  fun row(id: String) = "people:row:$id"
}

/** The people tab: the search bar with its filter, the contact list and the add-person button. */
@Composable
fun PeopleScreen(
    onOpenContact: (String) -> Unit = {},
    onAdd: () -> Unit = {},
    viewModel: PeopleViewModel = peopleViewModel(),
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(viewModel, lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.followDay() }
  }
  PeopleContent(
      state = state,
      onOpenContact = onOpenContact,
      onQueryChange = viewModel::onQueryChange,
      onFilter = viewModel::onFilterChange,
      onAdd = onAdd,
      position = viewModel(initializer = { PeopleListPosition() }),
  )
}

/** Where the list is scrolled. Held by the People entry, so the page and the pane share it. */
class PeopleListPosition : ViewModel() {
  val list = LazyListState()
  /** The search, chip and order the position belongs to. */
  var shown: Any? = null
}

@Composable
fun PeopleContent(
    state: PeopleState,
    onOpenContact: (String) -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onFilter: (PeopleFilter) -> Unit = {},
    onAdd: () -> Unit = {},
    position: PeopleListPosition = remember { PeopleListPosition() },
) {
  val list = position.list
  // Nobody at all, not a search or chip that found nobody: one centred action, no search, no FAB.
  val nobody =
      state.loaded &&
          state.rows.isEmpty() &&
          state.query.isEmpty() &&
          state.filter == PeopleFilter.ALL
  Box(Modifier.fillMaxSize().sadadPageBackground().testTag(PeopleTags.SCREEN)) {
    if (nobody) {
      CentredEmpty(
          line = null,
          icon = R.drawable.ic_people,
          modifier = Modifier.fillMaxSize().padding(24.dp).testTag(PeopleTags.EMPTY),
      ) {
        SadadButton(
            text = stringResource(R.string.people_add_first),
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth(),
        )
      }
      return@Box
    }
    Column(Modifier.fillMaxSize()) {
      Column(
          Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (state.incomplete > 0)
            Text(
                stringResource(R.string.people_incomplete_count, state.incomplete),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        PeopleSearch(
            value = state.queryInput,
            onValueChange = onQueryChange,
            filter = state.filterChoice,
            counts = state.counts,
            suppliers = state.suppliers,
            onFilter = onFilter,
        )
        if (state.filterChoice != PeopleFilter.ALL) {
          ActiveFilterChip(state.filterChoice, onClear = { onFilter(PeopleFilter.ALL) })
        }
      }
      val total = state.totalLine
      if (total != null) {
        Text(
            total,
            modifier =
                Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp).testTag(PeopleTags.TOTAL),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      PeopleList(state, position, onOpenContact)
    }
    AddPersonFab(
        expanded = !list.canScrollBackward,
        onClick = onAdd,
        // The physical right in the Arabic layout, where the owner wants it.
        modifier = Modifier.align(AbsoluteAlignment.BottomRight).padding(16.dp),
    )
  }
}

/* ------------------------------------------------------------------- add */

/**
 * The M3 extended FAB: tonal, at the end corner, so it never reads as the centre «+». It shrinks to
 * its icon once the list scrolls; TalkBack keeps the full label either way.
 */
@Composable
private fun AddPersonFab(expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val label = stringResource(R.string.people_add_person)
  ExtendedFloatingActionButton(
      text = { Text(label) },
      icon = { Icon(painterResource(R.drawable.ic_person_add), contentDescription = null) },
      expanded = expanded,
      onClick = onClick,
      modifier =
          modifier.testTag(PeopleTags.ADD).clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
          },
  )
}

/* ---------------------------------------------------------------- filter */

/** Names the filter that is on, so the list is never narrowed without the user seeing why. */
@Composable
private fun ActiveFilterChip(filter: PeopleFilter, onClear: () -> Unit) {
  val name = filterLabel(filter)
  val clear = stringResource(R.string.people_filter_clear, name)
  InputChip(
      selected = true,
      onClick = onClear,
      label = { Text(name) },
      trailingIcon = {
        Icon(
            painterResource(R.drawable.ic_close),
            contentDescription = null,
            modifier = Modifier.size(InputChipDefaults.IconSize),
        )
      },
      // One button that says what it removes; the menu stays the only selectable list of filters.
      modifier =
          Modifier.testTag(PeopleTags.FILTER_CHIP).clearAndSetSemantics {
            contentDescription = clear
            role = Role.Button
            onClick {
              onClear()
              true
            }
          },
  )
}

/** The filter icon inside the search bar, with a dot while a filter other than «الكل» is on. */
@Composable
private fun FilterButton(
    filter: PeopleFilter,
    counts: Map<PeopleFilter, Int>,
    suppliers: Boolean,
    onFilter: (PeopleFilter) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val label = stringResource(R.string.people_filter_selected, filterLabel(filter))
  Box {
    IconButton(
        onClick = { expanded = true },
        modifier = Modifier.testTag(PeopleTags.FILTER).semantics { contentDescription = label },
    ) {
      BadgedBox(badge = { if (filter != PeopleFilter.ALL) Badge() }) {
        Icon(painterResource(R.drawable.ic_filter_alt), contentDescription = null)
      }
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      PeopleFilter.entries
          .filter { suppliers || it != PeopleFilter.SUPPLIERS }
          .forEach { option ->
            val chosen = option == filter
            DropdownMenuItem(
                text = { Text(filterLabel(option)) },
                leadingIcon = { Text((counts[option] ?: 0).toString()) },
                trailingIcon = {
                  if (chosen) Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                },
                modifier = Modifier.semantics { selected = chosen },
                onClick = {
                  expanded = false
                  onFilter(option)
                },
            )
          }
    }
  }
}

/* ------------------------------------------------------------------ search */

/**
 * The stock M3 search bar, always shown and collapsed: search glyph at the start, the filter icon
 * at the end.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeopleSearch(
    value: String,
    onValueChange: (String) -> Unit,
    filter: PeopleFilter,
    counts: Map<PeopleFilter, Int>,
    suppliers: Boolean,
    onFilter: (PeopleFilter) -> Unit,
) {
  val hint = stringResource(R.string.people_search)
  // The field owns its text: a value that comes back through the view model's flow arrives late,
  // and the cursor jumps while the owner types. Only a reset to empty flows back in.
  var text by rememberSaveable { mutableStateOf(value) }
  LaunchedEffect(value) { if (value.isEmpty()) text = "" }
  val container = MaterialTheme.colorScheme.surfaceContainerHigh
  SearchBar(
      inputField = {
        SearchBarDefaults.InputField(
            query = text,
            onQueryChange = {
              text = it
              onValueChange(it)
            },
            onSearch = {},
            expanded = false,
            onExpandedChange = {},
            placeholder = { Text(hint, maxLines = 1) },
            leadingIcon = {
              Icon(painterResource(R.drawable.ic_search), contentDescription = null)
            },
            trailingIcon = { FilterButton(filter, counts, suppliers, onFilter) },
            colors =
                SearchBarDefaults.inputFieldColors(
                    focusedContainerColor = container,
                    unfocusedContainerColor = container,
                ),
            modifier =
                Modifier.fillMaxWidth().testTag(PeopleTags.SEARCH).semantics {
                  contentDescription = hint
                  this[SadadFieldHint] = hint
                },
        )
      },
      // Always collapsed: the list below is the results, so there is no expanded view.
      expanded = false,
      onExpandedChange = {},
      colors = SearchBarDefaults.colors(containerColor = container),
      // The shell's top bar already clears the status bar.
      windowInsets = WindowInsets(0),
      modifier = Modifier.fillMaxWidth(),
  ) {}
}

/* -------------------------------------------------------------------- list */

@Composable
private fun PeopleList(
    state: PeopleState,
    position: PeopleListPosition,
    onOpenContact: (String) -> Unit,
) {
  val list = position.list
  // A keyed list keeps the first visible person in place when the rows change, so clearing a search
  // would leave everyone above them out of view; a new search, chip or order starts at the top.
  // Only a change does: coming back, resizing or rotating keeps the place.
  LaunchedEffect(state.query, state.filter, state.sort) {
    val shown = Triple(state.query, state.filter, state.sort)
    if (position.shown != null && position.shown != shown) list.scrollToItem(0)
    position.shown = shown
  }
  LazyColumn(
      state = list,
      modifier = Modifier.fillMaxSize().testTag(PeopleTags.LIST),
      // The bottom clears the add button, so the last balance is never under it.
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 88.dp),
      verticalArrangement = Arrangement.spacedBy(SegmentedGap),
  ) {
    if (!state.loaded) {
      item(key = "loading") {
        // The people are still being read: a thin bar, not an empty list.
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
        )
      }
    }
    if (state.loaded && state.rows.isEmpty()) item { NoResults() }
    itemsIndexed(state.rows, key = { _, row -> row.id }) { index, row ->
      PeopleRowItem(row, index, state.rows.size, onOpenContact)
    }
  }
}

/** One person: the shared person row (icon, name, phone tail and balance). */
@Composable
private fun PeopleRowItem(
    row: PeopleRow,
    index: Int,
    count: Int,
    onOpenContact: (String) -> Unit,
) {
  SharedPersonRow(
      name = row.name,
      phone = row.phone,
      balance = balanceSign(row.net.value),
      index = index,
      count = count,
      supplier = row.supplier,
      syncFailed = row.syncFailed,
      onClick = { onOpenContact(row.id) },
      modifier = Modifier.testTag(PeopleTags.row(row.id)),
  )
}

@Composable
private fun NoResults() {
  Column(
      Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
        stringResource(R.string.people_no_results),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(R.string.people_no_results_detail),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
  }
}

/* -------------------------------------------------------------------- text */

@Composable
private fun filterLabel(filter: PeopleFilter): String =
    stringResource(
        when (filter) {
          PeopleFilter.ALL -> R.string.people_filter_all
          PeopleFilter.OWES -> R.string.people_filter_owes
          PeopleFilter.CREDIT -> R.string.people_filter_credit
          PeopleFilter.LATE -> R.string.people_filter_late
          PeopleFilter.SUPPLIERS -> R.string.people_filter_suppliers
        }
    )

@Composable
internal fun peopleViewModel(): PeopleViewModel {
  val graph = requireGraph()
  val context = LocalContext.current.applicationContext
  return viewModel(
      factory =
          viewModelFactory {
            initializer {
              PeopleViewModel(
                  graph.peopleSource(),
                  createSavedStateHandle(),
                  suppliers = ThemePreference.get(context).suppliers,
              )
            }
          }
  )
}
