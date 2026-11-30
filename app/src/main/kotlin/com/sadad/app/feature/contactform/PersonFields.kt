package com.sadad.app.feature.contactform

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.app.ui.components.SadadField
import com.sadad.app.ui.components.SadadTextField
import com.sadad.ledger.ContactKind

/**
 * A new person needs exactly these: the name and the phone, with the 970/972 choice inside the
 * phone field. [onPickContact], when set, puts «من جهات الاتصال» beside the name's label.
 */
@Composable
internal fun PersonFields(
    state: ContactFormState,
    onNameChange: (String) -> Unit,
    onPrefixChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onPickContact: (() -> Unit)? = null,
) {
  val nameFocus = remember { FocusRequester() }
  val phoneFocus = remember { FocusRequester() }
  val nameView = remember { BringIntoViewRequester() }
  val phoneView = remember { BringIntoViewRequester() }
  LaunchedEffect(state.validationAttempt, state.duplicate) {
    if (state.validationAttempt == 0) return@LaunchedEffect
    val target =
        when {
          state.nameError != null -> nameFocus to nameView
          state.phoneError != null -> phoneFocus to phoneView
          else -> return@LaunchedEffect
        }
    // A duplicate dialog owns focus until dismissed; its phone field is already scrolled into view.
    if (state.duplicate == null) target.first.requestFocus()
    target.second.bringIntoView()
  }
  val nameLabel = stringResource(R.string.contactform_name)
  Column(Modifier.fillMaxWidth().bringIntoViewRequester(nameView)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      // Seen above the field; TalkBack hears it as the field's own label below.
      Text(
          nameLabel,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(top = 4.dp, bottom = 8.dp).clearAndSetSemantics {},
      )
      Spacer(Modifier.weight(1f))
      if (onPickContact != null) {
        TextButton(onClick = onPickContact, enabled = !state.busy) {
          Text(stringResource(R.string.contactform_pick_contacts))
        }
      }
    }
    SadadTextField(
        value = state.name,
        onValueChange = onNameChange,
        placeholder = stringResource(R.string.contactform_name_hint),
        singleLine = true,
        enabled = !state.busy,
        isError = state.nameError != null,
        supportingText = state.nameError,
        modifier =
            Modifier.fillMaxWidth().focusRequester(nameFocus).semantics {
              text = AnnotatedString(nameLabel)
            },
    )
  }
  SadadField(
      value = state.phone,
      onValueChange = onPhoneChange,
      label = stringResource(R.string.contactform_phone),
      placeholder = stringResource(R.string.contactform_phone_hint),
      singleLine = true,
      enabled = !state.busy,
      isError = state.phoneError != null,
      supportingText = state.phoneError,
      modifier = Modifier.fillMaxWidth().bringIntoViewRequester(phoneView),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
      leadingIcon = { PrefixMenu(state.prefix, !state.busy, onPrefixChange) },
      fieldModifier = Modifier.fillMaxWidth().focusRequester(phoneFocus),
  )
}

/** The 970/972 choice as a small menu inside the phone field. */
@Composable
private fun PrefixMenu(prefix: String, enabled: Boolean, onSelect: (String) -> Unit) {
  var open by remember { mutableStateOf(false) }
  val label = stringResource(R.string.contactform_prefix)
  Box {
    TextButton(
        onClick = { open = true },
        enabled = enabled,
        modifier =
            Modifier.semantics {
              contentDescription = "$label +$prefix"
              role = Role.DropdownList
            },
    ) {
      Text("+$prefix")
      Icon(
          painterResource(R.drawable.ic_chevron_down_wide),
          contentDescription = null,
          modifier = Modifier.size(ButtonDefaults.IconSize),
      )
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      listOf(
              "970" to R.string.contactform_prefix_970,
              "972" to R.string.contactform_prefix_972,
          )
          .forEach { (value, text) ->
            DropdownMenuItem(
                text = { Text(stringResource(text)) },
                trailingIcon = {
                  if (value == prefix) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                  }
                },
                modifier = Modifier.semantics { selected = value == prefix },
                onClick = {
                  open = false
                  onSelect(value)
                },
            )
          }
    }
  }
}

/** A customer or a supplier, as an M3 segmented button. */
@Composable
internal fun KindField(kind: ContactKind, onKindChange: (ContactKind) -> Unit, enabled: Boolean) {
  val options =
      listOf(
          ContactKind.CUSTOMER to stringResource(R.string.contactform_kind_customer),
          ContactKind.SUPPLIER to stringResource(R.string.contactform_kind_supplier),
      )
  SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    options.forEachIndexed { index, (value, text) ->
      SegmentedButton(
          selected = kind == value,
          onClick = { onKindChange(value) },
          shape = SegmentedButtonDefaults.itemShape(index, options.size),
          enabled = enabled,
      ) {
        Text(text)
      }
    }
  }
}
