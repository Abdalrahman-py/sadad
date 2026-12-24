package com.sadad.app.feature.contactform

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sadad.app.R
import com.sadad.app.SadadApplication
import com.sadad.app.feature.contactpicker.PickedContact
import com.sadad.app.requireGraph
import com.sadad.app.ui.components.ConfirmDialog
import com.sadad.app.ui.components.SadadButton
import com.sadad.app.ui.components.SadadButtonStyle
import com.sadad.ledger.ContactKind

@Composable
fun ContactFormScreen(
    contactId: String?,
    modifier: Modifier = Modifier,
    onOpenContact: (String) -> Unit = {},
    initialName: String = "",
    onOpenPicker: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    /** The picker's result the route handed back; the form consumes it once. */
    picked: PickedContact? = null,
    onPickDelivered: () -> Unit = {},
    /** Where «حفظ وتسجيل دين» lands: QuickAdd for the person's first debt. */
    onRecord: (String) -> Unit = {},
) {
  ContactFormScreen(
      contactFormViewModel(contactId, initialName),
      modifier,
      onOpenContact,
      onOpenPicker,
      onOpenTrash,
      picked,
      onPickDelivered,
      onRecord,
  )
}

@Composable
fun ContactFormScreen(
    viewModel: ContactFormViewModel,
    modifier: Modifier = Modifier,
    onOpenContact: (String) -> Unit = {},
    onOpenPicker: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    picked: PickedContact? = null,
    onPickDelivered: () -> Unit = {},
    /** Where «حفظ وتسجيل دين» lands: QuickAdd for the person's first debt. */
    onRecord: (String) -> Unit = {},
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val context = LocalContext.current
  // The picker's result: a new person fills the fields; an archive hit opens the trash.
  LaunchedEffect(picked) {
    val result = picked
    if (result != null) {
      viewModel.onPicked(result)
      onPickDelivered()
    }
  }
  // The picked person already lives in the store; the archive hit opens the trash screen.
  LaunchedEffect(state.openContactId) { state.openContactId?.let { onOpenContact(it) } }
  LaunchedEffect(state.openTrash) {
    if (state.openTrash) onOpenTrash()
  }
  LaunchedEffect(state.openContactId, state.openTrash) {
    if (state.openContactId != null || state.openTrash) viewModel.onPageHandled()
  }
  // Saved: «حفظ وتسجيل دين» ends on the amount screen; «حفظ» on the person's page.
  LaunchedEffect(state.savedContactId) {
    val id = state.savedContactId ?: return@LaunchedEffect
    if (state.record) onRecord(id) else onOpenContact(id)
  }

  Column(
      modifier = modifier.fillMaxSize().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // The fields scroll; the save buttons stay pinned at the end (the shell pads the keyboard).
    Column(
        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // «من جهات الاتصال» on add only: edit mode never replaces another editor's data.
      if (!state.edit) ContactsCard(onOpenPicker, enabled = !state.busy)
      OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          PersonFields(
              state,
              viewModel::onNameChange,
              viewModel::onPrefixChange,
              viewModel::onPhoneChange,
              focusNameOnOpen = !state.edit,
          )
        }
      }
      if (state.edit && suppliersEnabled()) SupplierSwitch(state, viewModel::onKindChange)
      state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (state.edit) {
      SadadButton(
          text = stringResource(R.string.contactform_save_edit),
          onClick = viewModel::save,
          enabled = !state.busy,
          modifier = Modifier.fillMaxWidth(),
      )
    } else {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SadadButton(
            text = stringResource(R.string.contactform_save_only),
            onClick = viewModel::saveOnly,
            enabled = !state.busy,
            modifier = Modifier.weight(1f),
        )
        SadadButton(
            text = stringResource(R.string.contactform_save_record),
            style = SadadButtonStyle.SURFACE,
            onClick = viewModel::saveAndRecord,
            enabled = !state.busy,
            modifier = Modifier.weight(1f),
        )
      }
    }
  }

  state.duplicate?.let { duplicate ->
    ConfirmDialog(
        title = stringResource(R.string.contactform_duplicate_title),
        message = stringResource(R.string.contactform_duplicate_message, duplicate.name),
        confirmText = stringResource(R.string.contactform_open_contact),
        dismissText = stringResource(R.string.contactform_back_to_edit),
        onConfirm = {
          onOpenContact(duplicate.contactId)
          viewModel.dismissDuplicate()
        },
        onDismiss = viewModel::dismissDuplicate,
    )
  }
}

/** «من جهات الاتصال» as a tinted card holding only its title and chevron. */
@Composable
private fun ContactsCard(onClick: () -> Unit, enabled: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(16.dp),
      color = scheme.surfaceContainerLow,
      modifier =
          Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics(mergeDescendants = true) {},
  ) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
          Modifier.size(40.dp).background(scheme.primaryContainer, CircleShape),
          contentAlignment = Alignment.Center,
      ) {
        Icon(
            painterResource(R.drawable.ic_person_add),
            contentDescription = null,
            tint = scheme.onPrimaryContainer,
            modifier = Modifier.size(24.dp),
        )
      }
      Text(
          stringResource(R.string.contactform_pick_contacts),
          style = MaterialTheme.typography.titleMedium,
          color = scheme.onSurface,
          modifier = Modifier.weight(1f),
      )
      Icon(
          painterResource(R.drawable.ic_chevron_start),
          contentDescription = null,
          tint = scheme.onSurfaceVariant,
      )
    }
  }
}

/** The edit-person form's only way to change the kind; an open Debt locks it, and it says so. */
@Composable
private fun SupplierSwitch(state: ContactFormState, onKindChange: (ContactKind) -> Unit) {
  val supplier = state.kind == ContactKind.SUPPLIER
  val enabled = !state.busy && !state.kindLocked
  Row(
      Modifier.fillMaxWidth()
          .heightIn(min = 48.dp)
          .clip(MaterialTheme.shapes.medium)
          .toggleable(
              value = supplier,
              enabled = enabled,
              role = Role.Switch,
              onValueChange = {
                onKindChange(if (it) ContactKind.SUPPLIER else ContactKind.CUSTOMER)
              },
          )
          .semantics(mergeDescendants = true) {}
          .padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(
          stringResource(R.string.contactform_kind_supplier),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurface,
      )
      if (state.kindLocked) {
        Text(
            stringResource(R.string.contactform_kind_locked),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Switch(checked = supplier, onCheckedChange = null, enabled = enabled)
  }
}

/** The categories offered for each kind; the first is what a new person starts with. */
internal fun generalCategories(kind: ContactKind, context: Context): List<String> =
    context.resources
        .getStringArray(
            if (kind == ContactKind.SUPPLIER) R.array.contactform_categories_supplier
            else R.array.contactform_categories_customer
        )
        .toList()

@Composable
private fun contactFormViewModel(contactId: String?, initialName: String): ContactFormViewModel {
  val graph = requireGraph()
  return viewModel(
      factory =
          viewModelFactory {
            initializer {
              val app = this[APPLICATION_KEY] as SadadApplication
              val store =
                  checkNotNull(graph.current.value) { "the contact form needs an open store" }
              ContactFormViewModel(
                  store.repository,
                  store.personLedger,
                  store.account.storeUserId,
                  app,
                  createSavedStateHandle(),
                  contactId,
                  initialName,
              )
            }
          }
  )
}
