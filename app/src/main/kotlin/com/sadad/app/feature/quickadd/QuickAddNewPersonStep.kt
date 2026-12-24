package com.sadad.app.feature.quickadd

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.app.feature.contactform.KindField
import com.sadad.app.feature.contactform.PersonFields
import com.sadad.app.feature.contactform.suppliersSetting
import com.sadad.app.ui.components.SadadButton
import com.sadad.app.ui.components.SadadButtonStyle
import com.sadad.app.ui.components.SegmentedRow
import com.sadad.ledger.ContactKind

/** Test tags of the new-person step and the picker's phone contacts. */
object QuickAddNewPersonTags {
  const val STEP = "quickadd:new-person"
  const val CONTINUE = "quickadd:new-person-continue"
  const val OPEN_RECORD = "quickadd:new-person-open-record"
  const val FROM_CONTACTS = "quickadd:from-contacts"
  const val NEW_PERSON = "quickadd:new-person-row"
}

/**
 * A person who is not in Sadad yet: the contact form's three fields, then the amount. A phone that
 * someone in the store already has offers their record instead.
 */
@Composable
internal fun NewPersonStep(state: QuickAddState, model: QuickAddViewModel) {
  val fields = state.newPerson ?: return
  val context = LocalContext.current
  Column(
      Modifier.fillMaxSize().padding(16.dp).testTag(QuickAddNewPersonTags.STEP),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      PersonFields(
          fields,
          model::onNewPersonName,
          model::onNewPersonPrefix,
          model::onNewPersonPhone,
      )
      val suppliers = suppliersSetting()
      if (suppliers == true) {
        KindField(fields.kind, model::onNewPersonKind, enabled = !fields.busy)
      } else if (suppliers == false) {
        // A draft set to supplier before the switch went off saves as a customer. Not while the
        // setting is unread: that turned a supplier back on re-entry.
        LaunchedEffect(Unit) { model.onNewPersonKind(ContactKind.CUSTOMER) }
      }
      if (fields.duplicate != null) {
        SadadButton(
            text = stringResource(R.string.quickadd_open_record),
            style = SadadButtonStyle.SURFACE,
            onClick = model::openDuplicate,
            modifier = Modifier.fillMaxWidth().testTag(QuickAddNewPersonTags.OPEN_RECORD),
        )
      }
    }
    SadadButton(
        text = stringResource(R.string.quickadd_new_person_continue),
        onClick = { model.confirmNewPerson(context) },
        modifier = Modifier.fillMaxWidth().testTag(QuickAddNewPersonTags.CONTINUE),
    )
  }
}

/**
 * One of the picker's ways to someone not in the list («من جهات الاتصال», «شخص جديد»): a row of the
 * same tonal kind as the people, with a tinted icon, the title alone and a chevron.
 */
@Composable
internal fun PickerActionRow(
    text: String,
    icon: Int,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  SegmentedRow(
      index = index,
      count = count,
      headline = text,
      headlineStyle = MaterialTheme.typography.titleMedium,
      leading = { Icon(painterResource(icon), contentDescription = null) },
      trailing = {
        Icon(
            painterResource(R.drawable.ic_chevron_start),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
      onClick = onClick,
      modifier = modifier,
  )
}
