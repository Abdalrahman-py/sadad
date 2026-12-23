package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import com.sadad.app.R
import com.sadad.app.feature.contactpicker.rememberPhoneContactPicker
import com.sadad.app.requireGraph
import com.sadad.app.ui.components.CentredEmpty
import com.sadad.app.ui.components.Chip as ComponentChip
import com.sadad.app.ui.components.ChipFlow
import com.sadad.app.ui.components.PersonAvatar
import com.sadad.app.ui.components.PersonRow as SharedPersonRow
import com.sadad.app.ui.components.SHEKEL
import com.sadad.app.ui.components.SadadFieldHint
import com.sadad.app.ui.components.SadadTextField
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.balanceSign
import com.sadad.app.ui.components.formatAmount
import com.sadad.app.ui.components.sadadPageBackground
import com.sadad.app.ui.components.toneColor
import com.sadad.ledger.ContactKind
import com.sadad.ledger.PaymentMethod
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** The handles the screen tests and the a11y sweep hold on to. */
object QuickAddTags {
  const val SEARCH = "quickadd:search"
  const val CLEAR = "quickadd:clear"
  const val PEOPLE = "quickadd:people"
  const val ADD_NEW = "quickadd:add-new"
  const val BLOCKED = "quickadd:blocked"
  const val AMOUNT = "quickadd:amount"
  const val PREVIEW = "quickadd:preview"
  const val ERROR = "quickadd:error"
  const val DUE_CHIP = "quickadd:due-chip"
  const val NOTE_CHIP = "quickadd:note-chip"
  const val NOTE_NONE = "quickadd:note-none"
  const val NOTE_ROW = "quickadd:note-row"
  const val DUE_DIALOG = "quickadd:due-dialog"
  const val NOTE_DIALOG = "quickadd:note-dialog"
  const val NOTE_EDIT_ITEMS = "quickadd:note-edit-items"
  const val SAVE = "quickadd:save"
  const val KEYPAD = "quickadd:keypad"
  const val BACK = "quickadd:back"
  const val DEBT = "quickadd:mode-debt"
  const val PAY = "quickadd:mode-pay"
  const val ANOMALY = "quickadd:anomaly"
  const val RESTART = "quickadd:restart"
  const val NOW = "quickadd:now"
  const val EMPTY = "quickadd:empty"

  fun person(id: String) = "quickadd:person-$id"

  fun noteItem(item: String) = "quickadd:note-item-$item"

  fun key(label: String) = "quickadd:key-$label"

  fun method(method: PaymentMethod) = "quickadd:method-${method.name.lowercase()}"
}

/**
 * The key the bottom bar's «+» sets on Quick Add's own back stack entry: start a new entry here
 * instead of navigating, so the back stack is unchanged.
 */
const val QUICK_ADD_RESTART = "quickadd:restart-signal"

/** Records for a saved person, or for a new one created inside the flow with their first debt. */
@Composable
fun QuickAddScreen(
    contactId: String?,
    payment: Boolean,
    onOpenContact: (String) -> Unit = {},
    onOpenTrash: () -> Unit,
    viewModel: QuickAddViewModel = quickAddViewModel(contactId, payment),
    frequentItems: FrequentItems = FrequentItems.get(LocalContext.current),
    /** This screen's back stack entry's handle, where the bottom bar sets [QUICK_ADD_RESTART]. */
    restartSignal: SavedStateHandle? =
        (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.savedStateHandle,
) {
  val state by viewModel.state.collectAsState()
  val context = LocalContext.current
  // The shell's bar owns back; inside the flow, back returns to the picker.
  BackHandler(enabled = state.step == QuickAddStep.NEW_PERSON) { viewModel.leaveNewPerson() }
  if (restartSignal != null) {
    val restart by
        remember(restartSignal) { restartSignal.getStateFlow(QUICK_ADD_RESTART, false) }
            .collectAsState()
    LaunchedEffect(restart) {
      if (restart) {
        restartSignal[QUICK_ADD_RESTART] = false
        viewModel.requestRestart()
      }
    }
  }
  // A picked phone number of someone in the archive: they are restored from the trash, not here.
  LaunchedEffect(state.openTrash) {
    if (state.openTrash) {
      viewModel.onTrashHandled()
      onOpenTrash()
    }
  }

  Box(Modifier.fillMaxSize().sadadPageBackground()) {
    when (state.step) {
      QuickAddStep.PICKER -> PickerStep(state, viewModel)
      QuickAddStep.NEW_PERSON -> NewPersonStep(state, viewModel)
      QuickAddStep.AMOUNT ->
          AmountStep(
              state,
              viewModel,
              context,
              fromContact = state.fromContact,
              frequentItems = frequentItems,
          )
    }
    val anomaly = state.anomaly
    if (anomaly != null) {
      AlertDialog(
          modifier = Modifier.testTag(QuickAddTags.ANOMALY),
          onDismissRequest = viewModel::dismissAnomaly,
          title = {
            Text(stringResource(R.string.quickadd_anomaly_title))
          },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(stringResource(R.string.quickadd_anomaly_body))
              Text(
                  stringResource(
                      R.string.quickadd_anomaly_sentence,
                      viewModel.sentence(context),
                  ),
              )
            }
          },
          confirmButton = {
            TextButton(
                onClick = {
                  viewModel.confirmAnomaly()
                  viewModel.save(context)
                }
            ) {
              Text(stringResource(R.string.quickadd_anomaly_confirm))
            }
          },
          dismissButton = {
            TextButton(onClick = viewModel::dismissAnomaly) {
              Text(stringResource(R.string.quickadd_anomaly_edit))
            }
          },
      )
    }
    if (state.restartAsk) {
      AlertDialog(
          modifier = Modifier.testTag(QuickAddTags.RESTART),
          onDismissRequest = viewModel::dismissRestart,
          title = { Text(stringResource(R.string.quickadd_restart_title)) },
          confirmButton = {
            TextButton(onClick = { viewModel.confirmRestart() }) {
              Text(stringResource(R.string.quickadd_restart_confirm))
            }
          },
          dismissButton = {
            TextButton(onClick = viewModel::dismissRestart) {
              Text(stringResource(R.string.quickadd_restart_keep))
            }
          },
      )
    }
  }
}

@Composable
private fun quickAddViewModel(contactId: String?, payment: Boolean): QuickAddViewModel {
  val graph = requireGraph()
  return viewModel(
      factory =
          viewModelFactory {
            initializer {
              QuickAddViewModel(
                  graph.quickAddSource(),
                  contactId,
                  payment,
                  createSavedStateHandle(),
                  graph.pendingEntries,
              )
            }
          }
  )
}

/* ---------------------------------------------------------------- picker */

@Composable
private fun PickerStep(state: QuickAddState, model: QuickAddViewModel) {
  val scheme = MaterialTheme.colorScheme
  // Registered here, whichever branch shows the row: a launcher in a row that leaves composition
  // while the system picker is up (the list scrolled, the empty block gone) drops the result.
  val openContacts = rememberPhoneContactPicker { contact ->
    contact?.let(model::pickPhoneContact)
  }
  val contactsRow: @Composable (Int, Int) -> Unit = { index, count ->
    PickerActionRow(
        text = stringResource(R.string.contactform_pick_contacts),
        icon = R.drawable.ic_person_add,
        index = index,
        count = count,
        onClick = openContacts,
        modifier = Modifier.fillMaxWidth().testTag(QuickAddNewPersonTags.FROM_CONTACTS),
    )
  }
  // A new person is someone to record a debt for; the payment flow has nobody new to pay.
  val canAdd = !state.payment
  if (state.loaded && state.people.isEmpty() && state.query.isBlank()) {
    EmptyPicker(state, canAdd, contactsRow, onNewPerson = model::addNewPerson)
    return
  }
  Column(
      Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Close and the flow's title are the shell's bar.
    Text(
        stringResource(R.string.quickadd_picker_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 8.dp),
    )
    SearchField(
        query = state.query,
        onQuery = model::onQueryChange,
        onClear = model::clearQuery,
    )
    if (canAdd) contactsRow(0, 1)
    if (state.blocked) BlockedCard()
    state.error?.let {
      Text(
          it,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag(QuickAddTags.ERROR),
      )
    }

    LazyColumn(
        Modifier.fillMaxWidth().weight(1f).testTag(QuickAddTags.PEOPLE),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(SegmentedGap),
    ) {
      itemsIndexed(state.people, key = { _, person -> person.id }) { index, person ->
        QuickAddPersonRow(
            person = person,
            index = index,
            count = state.people.size,
            recent = person.id == state.recentId,
            onClick = { model.pick(person.id) },
        )
      }
      if (state.query.isNotBlank() && state.people.isEmpty()) {
        item {
          Text(
              stringResource(R.string.quickadd_no_results),
              color = scheme.onSurfaceVariant,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(vertical = 8.dp),
          )
        }
      }
      if (state.query.isNotBlank() && canAdd) {
        item { AddNewRow(name = state.query.trim(), onClick = model::addNewPerson) }
      }
    }
  }
}

/**
 * Nobody in the store yet: no search and no list heading, one centred block with the ways to
 * someone new (a payment has nobody new to pay, so it shows the line alone).
 */
@Composable
private fun EmptyPicker(
    state: QuickAddState,
    canAdd: Boolean,
    contactsRow: @Composable (Int, Int) -> Unit,
    onNewPerson: () -> Unit,
) {
  Column(
      Modifier.fillMaxSize().padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
        stringResource(R.string.quickadd_picker_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 8.dp),
    )
    if (state.blocked) BlockedCard()
    CentredEmpty(
        line = stringResource(R.string.quickadd_nobody),
        icon = R.drawable.ic_people,
        modifier = Modifier.fillMaxWidth().weight(1f).testTag(QuickAddTags.EMPTY),
    ) {
      if (canAdd) {
        Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
          contactsRow(0, 2)
          PickerActionRow(
              text = stringResource(R.string.quickadd_new_person_title),
              icon = R.drawable.ic_record,
              index = 1,
              count = 2,
              onClick = onNewPerson,
              modifier = Modifier.fillMaxWidth().testTag(QuickAddNewPersonTags.NEW_PERSON),
          )
        }
      }
    }
  }
}

/** The stock M3 search bar, as People has it, always collapsed: the list below is the results. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onClear: () -> Unit) {
  val hint = stringResource(R.string.quickadd_search_hint)
  val focus = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current
  // The field owns its text: a value that comes back through the view model's flow arrives a frame
  // late, and the cursor jumps while the owner types. Only a reset to empty (clear, «تسجيل آخر»)
  // flows back in.
  var text by rememberSaveable { mutableStateOf(query) }
  LaunchedEffect(query) { if (query.isEmpty()) text = "" }
  LaunchedEffect(Unit) {
    focus.requestFocus()
    keyboard?.show()
  }
  val container = MaterialTheme.colorScheme.surfaceContainerHigh
  SearchBar(
      inputField = {
        SearchBarDefaults.InputField(
            query = text,
            onQueryChange = {
              text = it
              onQuery(it)
            },
            onSearch = {},
            expanded = false,
            onExpandedChange = {},
            placeholder = { Text(hint, maxLines = 1) },
            leadingIcon = {
              Icon(painterResource(R.drawable.ic_search), contentDescription = null)
            },
            trailingIcon =
                if (text.isEmpty()) null
                else {
                  {
                    IconButton(
                        onClick = {
                          text = ""
                          onClear()
                        },
                        modifier = Modifier.testTag(QuickAddTags.CLEAR),
                    ) {
                      Icon(
                          painterResource(R.drawable.ic_close),
                          stringResource(R.string.quickadd_clear_search),
                      )
                    }
                  }
                },
            colors =
                SearchBarDefaults.inputFieldColors(
                    focusedContainerColor = container,
                    unfocusedContainerColor = container,
                ),
            modifier =
                Modifier.fillMaxWidth()
                    .focusRequester(focus)
                    .testTag(QuickAddTags.SEARCH)
                    .semantics {
                      contentDescription = hint
                      this[SadadFieldHint] = hint
                    },
        )
      },
      expanded = false,
      onExpandedChange = {},
      colors = SearchBarDefaults.colors(containerColor = container),
      windowInsets = WindowInsets(0),
      modifier = Modifier.fillMaxWidth(),
  ) {}
}

@Composable
private fun BlockedCard() {
  val scheme = MaterialTheme.colorScheme
  Surface(
      color = scheme.surfaceContainerHighest,
      shape = MaterialTheme.shapes.medium,
      modifier = Modifier.fillMaxWidth().testTag(QuickAddTags.BLOCKED),
  ) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f)) {
        Text(
            stringResource(R.string.quickadd_blocked_title),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
        )
        Text(
            stringResource(R.string.quickadd_blocked_body),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun QuickAddPersonRow(
    person: QuickAddPerson,
    index: Int,
    count: Int,
    recent: Boolean,
    onClick: () -> Unit,
) {
  val row: @Composable (Modifier) -> Unit = { modifier ->
    SharedPersonRow(
        name = person.name,
        phone = person.phone,
        balance = balanceSign(person.net.value),
        index = index,
        count = count,
        supplier = person.kind == ContactKind.SUPPLIER,
        onClick = onClick,
        modifier = modifier,
    )
  }
  if (!recent) {
    row(Modifier.testTag(QuickAddTags.person(person.id)))
    return
  }
  Box(Modifier.fillMaxWidth()) {
    row(Modifier.fillMaxWidth().testTag(QuickAddTags.person(person.id)))
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(8.dp),
        modifier =
            Modifier.align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 8.dp)
                .testTag(QuickAddTags.NOW),
    ) {
      Text(
          stringResource(R.string.quickadd_now),
          style = MaterialTheme.typography.labelSmall,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
      )
    }
  }
}

@Composable
private fun AddNewRow(name: String, onClick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val link = scheme.primary
  Surface(
      onClick = onClick,
      color = Color.Transparent,
      shape = MaterialTheme.shapes.medium,
      modifier =
          Modifier.fillMaxWidth()
              .heightIn(min = 64.dp)
              .dashedBorder(scheme.onSurfaceVariant, 12.dp)
              .testTag(QuickAddTags.ADD_NEW),
  ) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
          Modifier.size(40.dp).clip(CircleShape).background(scheme.surfaceContainerHighest),
          contentAlignment = Alignment.Center,
      ) {
        Icon(painterResource(R.drawable.ic_person_add), null, tint = link)
      }
      Text(
          stringResource(R.string.quickadd_new_result, name),
          style = MaterialTheme.typography.titleMedium,
          color = link,
      )
    }
  }
}

/* ---------------------------------------------------------------- amount */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmountStep(
    state: QuickAddState,
    model: QuickAddViewModel,
    context: Context,
    fromContact: Boolean,
    frequentItems: FrequentItems,
) {
  val scheme = MaterialTheme.colorScheme
  var choosingDue by rememberSaveable { mutableStateOf(false) }
  var writingNote by rememberSaveable { mutableStateOf(false) }
  val loadedItems by frequentItems.items.collectAsState(null)
  val suggestions = loadedItems.orEmpty()
  val person = state.selected
  val supplier = person?.kind == ContactKind.SUPPLIER
  Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
    Row(
        Modifier.fillMaxWidth().height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Opened from a person's page there is no one to change; the bar's back returns there.
      if (!fromContact) {
        IconButton(onClick = model::backToPicker, modifier = Modifier.testTag(QuickAddTags.BACK)) {
          Icon(
              painterResource(R.drawable.ic_close),
              stringResource(R.string.quickadd_change_person),
          )
        }
      }
      PersonAvatar(supplier = supplier == true)
      Column(Modifier.weight(1f)) {
        Text(
            person?.name.orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        val balance = balanceSign(person?.net?.value ?: 0L)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
              text =
                  stringResource(
                      if (supplier == true) R.string.quickadd_supplier_badge
                      else R.string.quickadd_customer
                  ),
              style = MaterialTheme.typography.bodyMedium,
              color = scheme.onSurfaceVariant,
          )
          if (balance.amount != null) {
            Text(
                balance.amount,
                style = MaterialTheme.typography.titleSmall,
                color = toneColor(balance.tone),
            )
          } else {
            Text(
                balance.word,
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    ModeToggle(state, model, supplier == true)
    Spacer(Modifier.height(12.dp))

    Column(
        Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // The amount and the keypad read left to right, as the board draws them, inside an RTL page.
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(verticalAlignment = Alignment.Bottom) {
          Text(
              SHEKEL,
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.SemiBold,
              color = scheme.onSurface,
          )
          Spacer(Modifier.width(8.dp))
          Text(
              text =
                  if (state.terms.isEmpty()) typedAmountLabel(state.amount)
                  else formatAmount(state.total),
              style = MaterialTheme.typography.displayMedium,
              fontWeight = FontWeight.SemiBold,
              color =
                  if (state.terms.isEmpty() && state.amount.isEmpty())
                      MaterialTheme.colorScheme.onSurfaceVariant
                  else scheme.onSurface,
              modifier = Modifier.testTag(QuickAddTags.AMOUNT),
          )
        }
      }
      if (state.terms.isNotEmpty()) {
        // «12 + 30 +»: what the total is made of, read left to right like the amount.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Text(
              text =
                  (if (state.amount.isEmpty()) state.terms else state.terms + state.amount)
                      .joinToString(" + ")
                      .let { if (state.amount.isEmpty()) "$it +" else it },
              style = MaterialTheme.typography.bodyLarge,
              color = scheme.onSurfaceVariant,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
          )
        }
      }
      val amount = state.total
      val over = state.payment && amount > state.overBalance
      Surface(
          color = if (over) scheme.tertiaryContainer else Color.Transparent,
          shape = MaterialTheme.shapes.medium,
      ) {
        Text(
            text = model.preview(context),
            style = MaterialTheme.typography.bodyMedium,
            color = if (over) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
            modifier =
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag(QuickAddTags.PREVIEW),
        )
      }
    }

    if (!state.payment) {
      // One scrollable row: «بدون بيان», «بيان آخر», the frequent items, then «الاستحقاق».
      val tokens = noteTokens(state.note)
      val customNote =
          state.note.isNotBlank() && tokens.any { token -> suggestions.none { it == token } }
      Row(
          Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .testTag(QuickAddTags.NOTE_ROW),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Chip(
            label = stringResource(R.string.quickadd_note_none),
            active = state.noNote && state.note.isBlank(),
            onClick = model::chooseNoNote,
            tag = QuickAddTags.NOTE_NONE,
        )
        Chip(
            label = stringResource(R.string.quickadd_note_other),
            active = customNote,
            onClick = { writingNote = true },
            tag = QuickAddTags.NOTE_CHIP,
        )
        for (item in suggestions) {
          Chip(
              label = item,
              active = tokens.contains(item),
              onClick = { model.tapFrequentItem(item) },
              tag = QuickAddTags.noteItem(item),
          )
        }
        // A due date belongs to what a customer owes; a supplier's goods have none.
        if (supplier != true) {
          Chip(
              label =
                  state.dueDate?.let { stringResource(R.string.quickadd_due_on, it) }
                      ?: stringResource(R.string.quickadd_due),
              active = state.dueDate != null,
              onClick = { choosingDue = true },
              tag = QuickAddTags.DUE_CHIP,
          )
        }
      }
    } else {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (method in QUICK_METHODS) {
          Chip(
              label = methodLabel(method),
              active = state.method == method,
              onClick = { model.onMethodChange(method) },
              tag = QuickAddTags.method(method),
          )
        }
        Spacer(Modifier.weight(1f))
      }
    }
    Spacer(Modifier.height(12.dp))

    state.error?.let { message ->
      Text(
          text = message,
          style = MaterialTheme.typography.bodyMedium,
          color = scheme.error,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag(QuickAddTags.ERROR),
      )
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Keypad(onKey = model::press, onLongKey = { model.press(".") }, onDelete = model::delete)
    }

    if (choosingDue) {
      DueDateDialog(
          current = state.dueDate,
          onPick = {
            model.onDueDateChange(it)
            choosingDue = false
          },
          onDismiss = { choosingDue = false },
      )
    }
    if (writingNote) {
      NoteDialog(
          current = state.note,
          frequentItems = frequentItems,
          onSave = {
            model.onNoteChange(it)
            writingNote = false
          },
          onDismiss = { writingNote = false },
      )
    }

    SaveButton(
        text =
            when {
              state.blocked -> stringResource(R.string.quickadd_save_blocked)
              state.amount.isEmpty() -> stringResource(R.string.quickadd_preview_empty)
              else -> model.sentence(context)
            },
        payment = state.payment,
        enabled = state.canSave,
        onClick = { model.save(context) },
    )
  }
}

@Composable
private fun ModeToggle(state: QuickAddState, model: QuickAddViewModel, supplier: Boolean) {
  // A person created in this flow has nothing to pay yet.
  val canPay = !state.restricted && state.newPerson == null
  // Tonal when checked: the save button stays the only filled accent one.
  val colors =
      ToggleButtonDefaults.toggleButtonColors(
          checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
          checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      )
  Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    ToggleButton(
        checked = !state.payment,
        onCheckedChange = { model.toDebt() },
        colors = colors,
        shapes =
            if (canPay) ButtonGroupDefaults.connectedLeadingButtonShapes()
            else ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.MinHeight),
        modifier =
            Modifier.weight(1f).testTag(QuickAddTags.DEBT).semantics { role = Role.RadioButton },
    ) {
      Text(
          stringResource(
              if (supplier) R.string.quickadd_debt_supplier else R.string.quickadd_debt_customer
          )
      )
    }
    if (canPay) {
      ToggleButton(
          checked = state.payment,
          onCheckedChange = { model.toPayment() },
          colors = colors,
          shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
          modifier =
              Modifier.weight(1f).testTag(QuickAddTags.PAY).semantics { role = Role.RadioButton },
      ) {
        Text(
            stringResource(
                if (supplier) R.string.quickadd_pay_supplier else R.string.quickadd_pay_customer
            )
        )
      }
    }
  }
}

/**
 * Quick add's 3×4 keypad of neutral keys, «+» and «⌫» inked in the accent; read left to right,
 * tagged per key for the tests.
 */
@Composable
private fun Keypad(onKey: (String) -> Unit, onLongKey: (String) -> Unit, onDelete: () -> Unit) {
  val plus = stringResource(R.string.quickadd_key_plus)
  val delete = stringResource(R.string.quickadd_key_delete)
  val digit = MaterialTheme.typography.headlineSmall
  Column(
      Modifier.fillMaxWidth().testTag(QuickAddTags.KEYPAD),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    listOf("123", "456", "789", "+0⌫").forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { char ->
          val key = char.toString()
          val keyModifier = Modifier.weight(1f)
          when (key) {
            "⌫" ->
                KeypadButton("del", onDelete, keyModifier, accent = true) {
                  Icon(painterResource(R.drawable.ic_backspace), delete, Modifier.size(24.dp))
                }
            // Tap adds the typed amount to the total; a long press types the decimal mark.
            "+" ->
                KeypadButton(
                    key,
                    { onKey(key) },
                    keyModifier.semantics { contentDescription = plus },
                    accent = true,
                    onLongClick = { onLongKey(".") },
                ) {
                  Column(
                      Modifier.clearAndSetSemantics {},
                      horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(key, style = digit, lineHeight = digit.fontSize)
                    Text(
                        ".",
                        style = MaterialTheme.typography.titleMedium,
                        lineHeight = MaterialTheme.typography.titleMedium.fontSize,
                        color = LocalContentColor.current.copy(alpha = 0.4f),
                    )
                  }
                }
            else -> KeypadButton(key, { onKey(key) }, keyModifier) { Text(key, style = digit) }
          }
        }
      }
    }
  }
  Spacer(Modifier.height(12.dp))
}

/**
 * One stock tonal pill key; its shape morph is the press feedback (Q25). Stock buttons have no long
 * press, so [onLongClick] fires once a press outlasts the long-press timeout, and the release that
 * ends that press is not a tap.
 */
@Composable
private fun KeypadButton(
    key: String,
    onClick: () -> Unit,
    modifier: Modifier,
    accent: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
  val source = remember { MutableInteractionSource() }
  var longPressed by remember { mutableStateOf(false) }
  if (onLongClick != null) {
    val long by rememberUpdatedState(onLongClick)
    val timeout = LocalViewConfiguration.current.longPressTimeoutMillis
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(source) {
      // Any next interaction (release, cancel) cancels the wait.
      source.interactions.collectLatest {
        if (it is PressInteraction.Press) {
          longPressed = false
          delay(timeout)
          longPressed = true
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          long()
        }
        // A cancelled press sends no click to clear the flag.
        if (it is PressInteraction.Cancel) longPressed = false
      }
    }
  }
  FilledTonalButton(
      onClick = { if (longPressed) longPressed = false else onClick() },
      shapes = ButtonDefaults.shapes(),
      colors =
          ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor =
                  if (accent) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurface,
          ),
      interactionSource = source,
      contentPadding = PaddingValues(0.dp),
      modifier =
          modifier.height(52.dp).testTag(QuickAddTags.key(key)).semantics {
            if (onLongClick != null) {
              onLongClick {
                onLongClick()
                true
              }
            }
          },
      content = content,
  )
}

@Composable
private fun Chip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String? = null,
) {
  FilterChip(
      selected = active,
      onClick = onClick,
      label = { Text(label) },
      modifier = if (tag == null) Modifier else Modifier.testTag(tag),
  )
}

/** «الاستحقاق»: today or a later day, from the calendar; «إزالة» clears it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DueDateDialog(current: String?, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
  val today = LocalDate.now().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
  val state =
      rememberDatePickerState(
          initialSelectedDateMillis =
              current
                  ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                  ?.atStartOfDay()
                  ?.toInstant(ZoneOffset.UTC)
                  ?.toEpochMilli(),
          selectableDates =
              object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today
              },
      )
  val picked = state.selectedDateMillis
  DatePickerDialog(
      modifier = Modifier.testTag(QuickAddTags.DUE_DIALOG),
      onDismissRequest = onDismiss,
      confirmButton = {
        RightToLeft {
          TextButton(
              enabled = picked != null,
              onClick = {
                if (picked != null) {
                  onPick(
                      Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate().toString()
                  )
                }
              },
          ) {
            Text(stringResource(R.string.quickadd_due_confirm))
          }
        }
      },
      dismissButton = {
        RightToLeft {
          Row {
            if (current != null) {
              TextButton(onClick = { onPick(null) }) {
                Text(stringResource(R.string.quickadd_due_clear))
              }
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.quickadd_cancel)) }
          }
        }
      },
  ) {
    RightToLeft { DatePicker(state = state) }
  }
}

/**
 * A dialog is its own window: its first frame takes the device's direction, and the page's right to
 * left reaches it one frame later, so the picker drew left to right for a moment. Set here, the
 * direction is right from the first frame.
 */
@Composable
private fun RightToLeft(content: @Composable () -> Unit) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
}

/** «ملاحظة»: a line saying what the entry was for, kept with it in the ledger. */
@Composable
private fun NoteDialog(
    current: String,
    frequentItems: FrequentItems,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
  var text by remember { mutableStateOf(current) }
  var editing by remember { mutableStateOf(false) }
  // Null until the file is read: the editor must not open on an empty list and save it.
  val loaded by frequentItems.items.collectAsState(null)
  val suggestions = loaded.orEmpty()
  if (editing && loaded != null) {
    FrequentItemsEditor(
        initial = suggestions,
        onSave = {
          frequentItems.save(it)
          editing = false
        },
        onDismiss = { editing = false },
    )
    return
  }
  AlertDialog(
      modifier = Modifier.testTag(QuickAddTags.NOTE_DIALOG),
      onDismissRequest = onDismiss,
      title = { Text(stringResource(R.string.quickadd_note)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          SadadTextField(
              value = text,
              onValueChange = { text = it.take(NOTE_MAX_CHARS) },
              placeholder = stringResource(R.string.quickadd_note_hint),
              modifier = Modifier.fillMaxWidth(),
          )
          if (suggestions.isNotEmpty()) {
            ChipFlow(
                chips = suggestions.map { ComponentChip(it, it) },
                selected = "",
                onSelect = { word ->
                  // A tap fills the line: «كولا» on its own, a second tap joins with « و».
                  text =
                      when {
                        text.isBlank() -> word
                        text.split(" و").any { it.trim() == word } -> text
                        else -> "${text.trim()} و$word"
                      }.take(NOTE_MAX_CHARS)
                },
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { onSave(text.trim()) }) {
          Text(stringResource(R.string.quickadd_note_save))
        }
      },
      dismissButton = {
        Row {
          TextButton(
              enabled = loaded != null,
              onClick = { editing = true },
              modifier = Modifier.testTag(QuickAddTags.NOTE_EDIT_ITEMS),
          ) {
            Text(stringResource(R.string.quickadd_items_edit))
          }
          TextButton(onClick = onDismiss) { Text(stringResource(R.string.quickadd_cancel)) }
        }
      },
  )
}

private const val NOTE_MAX_CHARS = 200

/** The stock save button: `error` for a debt, `primary` for a payment. */
@Composable
private fun SaveButton(text: String, payment: Boolean, enabled: Boolean, onClick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Button(
      onClick = onClick,
      enabled = enabled,
      shapes = ButtonDefaults.shapes(),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = if (payment) scheme.primary else scheme.error,
              contentColor = if (payment) scheme.onPrimary else scheme.onError,
          ),
      modifier = Modifier.fillMaxWidth().height(56.dp).testTag(QuickAddTags.SAVE),
  ) {
    Text(text, style = MaterialTheme.typography.titleMedium)
  }
}

/* --------------------------------------------------------- small parts */

/* --------------------------------------------------------------- text */

@Composable
private fun methodLabel(method: PaymentMethod): String =
    when (method) {
      PaymentMethod.CASH -> stringResource(R.string.quickadd_method_cash)
      PaymentMethod.BANK -> stringResource(R.string.quickadd_method_bank)
      else -> stringResource(R.string.quickadd_method_wallet)
    }

private val QUICK_METHODS = listOf(PaymentMethod.CASH, PaymentMethod.BANK, PaymentMethod.WALLET)

/** The add-new row's 1.5 dp dashed outline — `border: 1.5px dashed` in the board. */
private fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.5.dp) = drawBehind {
  val stroke = width.toPx()
  drawRoundRect(
      color = color,
      cornerRadius = CornerRadius(radius.toPx()),
      style =
          Stroke(
              width = stroke,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(stroke * 3f, stroke * 2f)),
          ),
  )
}
