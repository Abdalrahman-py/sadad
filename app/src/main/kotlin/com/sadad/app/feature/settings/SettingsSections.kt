package com.sadad.app.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sadad.app.BuildConfig
import com.sadad.app.R
import com.sadad.app.data.session.MoveState
import com.sadad.app.feature.photo.PhotoKind
import com.sadad.app.feature.photo.PhotoStore
import com.sadad.app.feature.updates.UpdateState
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.formatCents
import com.sadad.app.ui.components.segmentShape
import com.sadad.app.ui.theme.PaletteChoice
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The المتجر tab, section by section: the store card, then each section as a heading over a
 * segmented group of stock list items ending in a switch or a chevron (ticket 222).
 */

internal fun LazyListScope.storeCard(
    store: StoreSlice,
    commands: StoreModule,
    storesOpen: Boolean,
    onToggleStores: () -> Unit,
    onAddStore: () -> Unit,
    onPickStore: () -> Unit,
) {
  val open = store.accounts.firstOrNull { it.active }?.storeUserId
  item {
    // Hidden with one store: nothing to switch to, and adding a second one waits on #296. A
    // phone that already holds two keeps it, or it could not reach the other store.
    val switches = store.accounts.size > 1
    val listed = if (switches && storesOpen) store.accounts.size + 1 else 0
    val count = 1 + (if (switches) 1 else 0) + listed
    Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
      val edit = stringResource(R.string.settings_edit_profile_description)
      SegmentedListItem(
          onClick = { commands.editProfile(store) },
          shapes = rowShapes(0, count),
          colors = rowColors(),
          leadingContent = { StorePhoto(open) },
          supportingContent = {
            Text(stringResource(R.string.settings_user_line, store.userName))
          },
          modifier =
              Modifier.testTag(SettingsTags.PROFILE).semantics {
                role = Role.Button
                onClick(label = edit) {
                  commands.editProfile(store)
                  true
                }
              },
      ) {
        Text(
            store.storeName.ifBlank {
              store.accounts.firstOrNull { it.active }?.username.orEmpty()
            },
            style = MaterialTheme.typography.titleMedium,
        )
      }
      if (switches) {
        val expanded =
            stringResource(
                if (storesOpen) R.string.settings_stores_open else R.string.settings_stores_closed
            )
        SegmentedListItem(
            onClick = onToggleStores,
            shapes = rowShapes(1, count),
            colors = rowColors(),
            trailingContent = {
              Icon(
                  painterResource(R.drawable.ic_chevron_down_wide),
                  contentDescription = null,
                  modifier = Modifier.size(24.dp).rotate(if (storesOpen) 180f else 0f),
              )
            },
            modifier =
                Modifier.testTag(SettingsTags.SWITCHER).semantics {
                  role = Role.Button
                  stateDescription = expanded
                },
        ) {
          Text(stringResource(R.string.settings_switcher))
        }
      }
      if (listed > 0) {
        store.accounts.forEachIndexed { index, saved ->
          val name = saved.storeName.ifBlank { saved.username }
          SegmentedListItem(
              onClick = {
                if (!saved.active) commands.switchTo(saved.storeUserId)
                onPickStore()
              },
              shapes = rowShapes(2 + index, count),
              colors = rowColors(),
              leadingContent = { Initials(name) },
          ) {
            Text(name)
          }
        }
        SegmentedListItem(
            onClick = {
              onPickStore()
              onAddStore()
            },
            shapes = rowShapes(count - 1, count),
            colors = rowColors(),
            leadingContent = {
              Icon(painterResource(R.drawable.ic_record), contentDescription = null)
            },
            modifier = Modifier.testTag(SettingsTags.ADD_STORE),
        ) {
          Text(stringResource(R.string.settings_add_store), color = linkColor())
        }
      }
    }
  }
}

/** The store's photo, or the shop glyph when it has none. Decorative: what it sits in says more. */
@Composable
internal fun StorePhoto(storeUserId: String?) {
  val scheme = MaterialTheme.colorScheme
  val context = LocalContext.current
  val photos = remember(context) { PhotoStore.get(context) }
  val revision by photos.changes.collectAsState()
  var bitmap by remember(storeUserId) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(storeUserId, revision) {
    bitmap = storeUserId?.let { id ->
      withContext(Dispatchers.IO) { photos.load(id, PhotoKind.STORE) }
    }
  }
  Box(
      Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).background(scheme.primary),
      contentAlignment = Alignment.Center,
  ) {
    val image = bitmap
    if (image != null) {
      Image(
          bitmap = image.asImageBitmap(),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
      )
    } else {
      Icon(
          painterResource(R.drawable.ic_store),
          contentDescription = null,
          tint = scheme.onPrimary,
          modifier = Modifier.size(24.dp),
      )
    }
  }
}

/**
 * Hidden to keep the Store tab simple; the screen and its route stay. While false, a revoked phone
 * comes back through the dashboard's «إعادة الاعتماد».
 */
private const val SHOW_RECOVERY = false

private const val PLAY_PAGE = "https://play.google.com/store/apps/details?id=e.sadad.app"

/** The old app's move to the Play app (#486). */
internal fun LazyListScope.moveSection(
    move: MoveSlice,
    commands: MoveModule,
    error: SettingsError?,
    context: Context,
) {
  item {
    Section(stringResource(R.string.settings_move_heading)) {
      if (move.state == MoveState.NOT_STARTED) {
        LinkItem(
            index = 0,
            count = 1,
            title = stringResource(R.string.settings_move_start),
            detail = stringResource(R.string.settings_move_start_detail),
            tag = SettingsTags.MOVE_START,
            onClick = commands::start,
        )
        return@Section
      }
      val finished = move.state == MoveState.FINISHED
      val lines = buildList {
        add(
            if (finished) stringResource(R.string.settings_move_finished)
            else stringResource(R.string.settings_move_unsent, move.unsent)
        )
        if (move.refused > 0) add(stringResource(R.string.settings_move_refused, move.refused))
      }
      Text(
          lines.joinToString("\n"),
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          style = MaterialTheme.typography.bodyMedium,
      )
      val count = if (finished) 2 else 3
      LinkItem(
          index = 0,
          count = count,
          title = stringResource(R.string.settings_move_play),
          detail = null,
          tag = SettingsTags.MOVE_PLAY,
          onClick = {
            runCatching {
              context.startActivity(
                  Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_PAGE))
                      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              )
            }
          },
      )
      if (!finished) {
        LinkItem(
            index = 1,
            count = count,
            title = stringResource(R.string.settings_move_finish),
            detail = null,
            tag = SettingsTags.MOVE_FINISH,
            onClick = commands::requestFinish,
            enabled = move.unsent == 0,
        )
      }
      LinkItem(
          index = count - 1,
          count = count,
          title = stringResource(R.string.settings_move_cancel),
          detail = null,
          tag = SettingsTags.MOVE_CANCEL,
          onClick = commands::cancel,
      )
      error
          ?.takeIf { it == SettingsError.MOVE_UNSENT }
          ?.let { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { ErrorLine(it) } }
    }
  }
}

internal fun LazyListScope.devicesSection(devices: DevicesSlice, navigation: SettingsNavigation) {
  item {
    val waiting = devices.unsent > 0
    val count = if (SHOW_RECOVERY) 3 else 2
    Section(stringResource(R.string.settings_devices_heading)) {
      SegmentedListItem(
          onClick = navigation.onSyncNow,
          shapes = rowShapes(0, count),
          modifier = Modifier.testTag(SettingsTags.SYNC_NOW).semantics { role = Role.Button },
          leadingContent = {
            Box(Modifier.size(12.dp).background(statusColor(devices), CircleShape))
          },
          supportingContent = syncDetail(devices)?.let { detail -> { Text(detail) } },
          trailingContent = {
            // The row is the button; the word says what a tap does.
            Text(
                stringResource(R.string.settings_sync_now),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
          },
          colors = rowColors(),
      ) {
        Text(
            if (waiting) waitingText(devices.unsent)
            else stringResource(R.string.settings_sync_all_sent)
        )
      }
      val lastSync = devices.lastSyncAt
      SegmentedListItem(shapes = rowShapes(1, count), colors = rowColors()) {
        Text(
            if (lastSync == null) stringResource(R.string.settings_sync_never)
            else
                stringResource(
                    R.string.settings_sync_last,
                    DateTimeFormatter.ofPattern(
                            "dd/MM/yyyy · h:mm:ss a",
                            Locale.forLanguageTag("ar-u-nu-latn"),
                        )
                        .withZone(ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(lastSync)),
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (SHOW_RECOVERY) {
        LinkItem(
            index = 2,
            count = count,
            title = stringResource(R.string.settings_recovery),
            detail = stringResource(R.string.settings_recovery_sub),
            tag = SettingsTags.RECOVERY,
            onClick = navigation.onOpenRecovery,
            icon = RowIcon.PHONE,
        )
      }
    }
  }
}

internal fun LazyListScope.securitySection(
    security: SecuritySlice,
    commands: SecurityModule,
    navigation: SettingsNavigation,
) {
  item {
    val count = if (security.biometricAvailable) 4 else 3
    var index = 0
    Section(stringResource(R.string.settings_security_heading)) {
      SwitchItem(
          index = index++,
          count = count,
          title = stringResource(R.string.settings_lock_enable),
          detail = stringResource(R.string.settings_lock_enable_sub),
          checked = security.lockOn,
          onChange = commands::setLockEnabled,
      )
      if (security.biometricAvailable) {
        SwitchItem(
            index = index++,
            count = count,
            title = stringResource(R.string.settings_lock_biometric),
            detail = stringResource(R.string.settings_lock_biometric_sub),
            checked = security.biometricEnabled,
            onChange = commands::setBiometric,
        )
      }
      LinkItem(
          index = index++,
          count = count,
          title =
              stringResource(
                  if (security.pinSet) R.string.settings_lock_change_pin
                  else R.string.settings_lock_create_pin
              ),
          detail = null,
          tag = null,
          onClick = commands::requestPin,
      )
      LinkItem(
          index = index,
          count = count,
          title = stringResource(R.string.settings_change_password),
          detail = null,
          tag = null,
          onClick = navigation.onChangePassword,
      )
    }
  }
}

internal fun LazyListScope.dataSection(data: DataSlice, navigation: SettingsNavigation) {
  // Q20/Q6: the trash exists to undo deletes, so a device that may delete neither records nor
  // Contacts cannot use it and does not see its section at all. Statements are exported from
  // «الحركات», where the entries they list are.
  if (!data.canDelete) return
  item {
    Section(stringResource(R.string.settings_data_heading)) {
      LinkItem(
          index = 0,
          count = 1,
          title = stringResource(R.string.settings_trash),
          detail = trashText(data.trashCount),
          tag = SettingsTags.TRASH,
          onClick = navigation.onOpenTrash,
      )
    }
  }
}

/** One connected toggle group: exactly one choice is on. */
@Composable
private fun <T> ChoiceRow(
    choices: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    choices.forEachIndexed { i, (choice, label) ->
      ToggleButton(
          checked = selected == choice,
          onCheckedChange = { onSelect(choice) },
          shapes =
              when (i) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                choices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
              },
          modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
      ) {
        Text(label, maxLines = 1)
      }
    }
  }
}

internal fun LazyListScope.appearanceSection(
    theme: ThemeChoice,
    palette: PaletteChoice,
    suppliers: Boolean,
    commands: AppearanceModule,
    context: Context,
) {
  item {
    Section(stringResource(R.string.settings_appearance_heading)) {
      ChoiceRow(
          listOf(
              ThemeChoice.SYSTEM to stringResource(R.string.settings_theme_system),
              ThemeChoice.LIGHT to stringResource(R.string.settings_theme_light),
              ThemeChoice.DARK to stringResource(R.string.settings_theme_dark),
          ),
          theme,
          commands::setTheme,
          Modifier.testTag(SettingsTags.THEME),
      )
      Spacer(Modifier.height(8.dp))
      Text(
          stringResource(R.string.settings_palette),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.titleSmall,
      )
      ChoiceRow(
          listOf(
              PaletteChoice.DEFAULT to stringResource(R.string.settings_palette_default),
              PaletteChoice.CLASSIC to stringResource(R.string.settings_palette_classic),
          ),
          palette,
          commands::setPalette,
          Modifier.testTag(SettingsTags.PALETTE),
      )
      Spacer(Modifier.height(8.dp))
      SwitchItem(
          index = 0,
          count = 1,
          title = stringResource(R.string.settings_suppliers),
          detail = null,
          checked = suppliers,
          onChange = commands::setSuppliers,
          modifier = Modifier.testTag(SettingsTags.SUPPLIERS),
      )
      Spacer(Modifier.height(8.dp))
      LinkItem(
          index = 0,
          count = 1,
          title = stringResource(R.string.settings_notification_settings),
          detail = stringResource(R.string.settings_notification_settings_sub),
          tag = SettingsTags.NOTIFICATIONS,
          onClick = { openNotificationSettings(context) },
      )
    }
  }
}

internal fun LazyListScope.accountSection(
    commands: AccountModule,
    busy: Boolean,
    error: SettingsError?,
) {
  item {
    Section(stringResource(R.string.settings_account_heading)) {
      LinkItem(
          index = 0,
          count = 2,
          title = stringResource(R.string.settings_sign_out),
          detail = null,
          tag = SettingsTags.SIGN_OUT,
          onClick = commands::requestSignOut,
          enabled = !busy,
      )
      LinkItem(
          index = 1,
          count = 2,
          title = stringResource(R.string.settings_remove_store),
          detail = null,
          tag = SettingsTags.REMOVE,
          onClick = commands::requestRemove,
          enabled = !busy,
      )
      error
          ?.takeIf { it == SettingsError.ACTION_FAILED }
          ?.let { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { ErrorLine(it) } }
    }
  }
}

internal fun LazyListScope.supportItem(context: Context) {
  item {
    LinkItem(
        index = 0,
        count = 1,
        title = stringResource(R.string.settings_support),
        detail = null,
        tag = SettingsTags.SUPPORT,
        onClick = { openSupport(context) },
        icon = RowIcon.CHAT,
    )
  }
}

/**
 * The one reminder that cannot be dismissed. A release found days ago keeps showing here, with a
 * dot, until it is installed: the launch prompt and the notification can be snoozed, this row
 * cannot — which is what a security patch needs.
 */
internal fun LazyListScope.updateItem(update: UpdateState, onOpen: () -> Unit) {
  item {
    val version = update.manifest?.versionName
    val detail =
        when {
          version == null && update.phase == UpdateState.Phase.CHECKING ->
              stringResource(R.string.updates_row_checking)
          version == null && update.phase == UpdateState.Phase.FAILED ->
              stringResource(R.string.updates_row_failed)
          version == null && update.phase == UpdateState.Phase.UP_TO_DATE ->
              stringResource(R.string.updates_row_up_to_date, BuildConfig.VERSION_NAME)
          version == null -> stringResource(R.string.updates_row_idle)
          update.phase == UpdateState.Phase.READY ->
              stringResource(R.string.updates_row_ready, version)
          else -> stringResource(R.string.updates_row_available, version)
        }
    LinkItem(
        index = 0,
        count = 1,
        title = stringResource(R.string.updates_row_title),
        detail = detail,
        tag = SettingsTags.UPDATE,
        onClick = onOpen,
        icon = RowIcon.UPDATE,
        badge = update.manifest != null,
    )
  }
}

internal fun LazyListScope.versionItem() {
  item {
    Text(
        text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
        modifier = Modifier.fillMaxWidth().testTag(SettingsTags.VERSION),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
    )
  }
}

// --- Building blocks -------------------------------------------------------------------------

/** A section heading above its segmented group. */
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
  Column {
    Text(
        text = title,
        modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
    )
    Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap), content = content)
  }
}

/** The icons some rows lead with. */
private enum class RowIcon(@DrawableRes val icon: Int) {
  PHONE(R.drawable.ic_phone),
  CHAT(R.drawable.ic_whatsapp),
  UPDATE(R.drawable.ic_update),
}

@Composable
private fun rowShapes(index: Int, count: Int) =
    ListItemDefaults.shapes(shape = segmentShape(index, count))

@Composable
private fun rowColors() =
    ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)

/** Row [index] of [count] that leads somewhere: the label, an optional second line, a chevron. */
@Composable
private fun LinkItem(
    index: Int,
    count: Int,
    title: String,
    detail: String?,
    tag: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: RowIcon? = null,
    /** A dot before the chevron: there is something to do here, and it stays until it is done. */
    badge: Boolean = false,
) {
  SegmentedListItem(
      onClick = onClick,
      shapes = rowShapes(index, count),
      modifier = if (tag == null) Modifier else Modifier.testTag(tag),
      enabled = enabled,
      leadingContent = icon?.let { { Icon(painterResource(it.icon), contentDescription = null) } },
      supportingContent = detail?.let { { Text(it) } },
      trailingContent = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (badge) Badge()
          Icon(painterResource(R.drawable.ic_chevron_start), contentDescription = null)
        }
      },
      colors = rowColors(),
  ) {
    Text(title)
  }
}

/** Row [index] of [count] with a switch: the whole row toggles, the switch only draws the state. */
@Composable
private fun SwitchItem(
    index: Int,
    count: Int,
    title: String,
    detail: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
  // Not the toggleable SegmentedListItem: it announces a checkbox and tints the row when on.
  val shape = segmentShape(index, count)
  SegmentedListItem(
      shapes = ListItemDefaults.shapes(shape = shape),
      modifier =
          modifier
              .clip(shape)
              .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
      supportingContent = detail?.let { text -> { Text(text) } },
      trailingContent = { Switch(checked = checked, onCheckedChange = null) },
      colors = rowColors(),
  ) {
    Text(title)
  }
}

/** The 32 dp soft block with a store's initials, as the switcher draws each saved store. */
@Composable
private fun Initials(name: String) {
  val initials = name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull() }
  Box(
      modifier =
          Modifier.size(32.dp)
              .background(
                  MaterialTheme.colorScheme.surfaceContainerHighest,
                  MaterialTheme.shapes.medium,
              ),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        initials.joinToString(""),
        color = linkColor(),
        style = MaterialTheme.typography.labelMedium,
    )
  }
}

/** The board's link colour. */
@Composable internal fun linkColor(): Color = MaterialTheme.colorScheme.primary

// --- Text ------------------------------------------------------------------------------------

/** The second line under the waiting count: the newest entry, then what sync is doing. */
@Composable
private fun syncDetail(devices: DevicesSlice): String? {
  val phrase = statusPhrase(devices.sync)
  val parts = buildList {
    devices.newest?.let { add(queuedText(it)) }
    when {
      phrase != null -> add(phrase)
      // Nothing special to report: say the queue sends itself.
      devices.unsent > 0 -> add(stringResource(R.string.settings_sync_auto))
    }
  }
  return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
private fun queuedText(entry: QueuedEntry): String {
  val amount = entry.amount?.let(::formatCents).orEmpty()
  return when (entry.kind) {
    QueuedKind.DEBT -> stringResource(R.string.settings_queued_debt, entry.name, amount)
    QueuedKind.DEBT_CORRECT ->
        stringResource(R.string.settings_queued_debt_correct, entry.name, amount)
    QueuedKind.OFFSET -> stringResource(R.string.settings_queued_offset, entry.name, amount)
    QueuedKind.PAYMENT -> stringResource(R.string.settings_queued_payment, entry.name, amount)
    QueuedKind.PAYMENT_REVERSE ->
        stringResource(R.string.settings_queued_payment_reverse, entry.name)
    QueuedKind.CONTACT_NEW -> stringResource(R.string.settings_queued_contact_new, entry.name)
    QueuedKind.CONTACT_EDIT -> stringResource(R.string.settings_queued_contact_edit, entry.name)
    QueuedKind.CONTACT_ARCHIVE ->
        stringResource(R.string.settings_queued_contact_archive, entry.name)
    QueuedKind.CONTACT_DELETE -> stringResource(R.string.settings_queued_contact_delete, entry.name)
    QueuedKind.CONTACT_RESTORE ->
        stringResource(R.string.settings_queued_contact_restore, entry.name)
  }
}

/** What sync is doing, when it is not the ordinary «sent» or «waiting» case. */
@Composable
internal fun statusPhrase(line: SyncLine): String? =
    when (line) {
      SyncLine.Idle -> null
      SyncLine.Running -> stringResource(R.string.settings_sync_running)
      SyncLine.Offline -> stringResource(R.string.settings_sync_offline)
      SyncLine.SignedOut -> stringResource(R.string.settings_sync_signed_out)
      SyncLine.AwaitingApproval -> stringResource(R.string.settings_sync_awaiting_approval)
      SyncLine.Revoked -> stringResource(R.string.settings_sync_revoked)
      SyncLine.Suspended -> stringResource(R.string.settings_sync_suspended)
      SyncLine.PasswordChangeRequired -> stringResource(R.string.settings_sync_password_change)
      SyncLine.Retry -> stringResource(R.string.settings_sync_retry)
      is SyncLine.Failed -> line.message
    }

@Composable
private fun statusColor(devices: DevicesSlice): Color {
  val scheme = MaterialTheme.colorScheme
  return when (devices.sync) {
    SyncLine.SignedOut,
    SyncLine.Revoked,
    SyncLine.Suspended,
    SyncLine.PasswordChangeRequired,
    is SyncLine.Failed -> scheme.error
    else ->
        if (devices.unsent > 0 || devices.sync == SyncLine.Offline) scheme.secondary
        else scheme.primary
  }
}

@Composable
private fun ErrorLine(error: SettingsError) {
  Text(
      text =
          stringResource(
              when (error) {
                SettingsError.NOTHING_TO_EXPORT -> R.string.settings_nothing_to_export
                SettingsError.SHARE_FAILED -> R.string.settings_share_failed
                SettingsError.ACTION_FAILED -> R.string.settings_action_failed
                SettingsError.MOVE_UNSENT -> R.string.settings_move_still_unsent
              }
          ),
      color = MaterialTheme.colorScheme.error,
      style = MaterialTheme.typography.bodySmall,
  )
}

/**
 * Arabic counts written out in code, not by [pluralStringResource]: Android picks the plural form
 * from the phone's locale, and an English phone would say «2 إدخال» for a screen that is Arabic.
 */
@Composable
private fun waitingText(count: Int): String =
    when {
      count == 1 -> stringResource(R.string.settings_sync_waiting_one)
      count == 2 -> stringResource(R.string.settings_sync_waiting_two)
      count in 3..10 -> stringResource(R.string.settings_sync_waiting_few, count)
      else -> stringResource(R.string.settings_sync_waiting_many, count)
    }

@Composable
private fun trashText(count: Int): String {
  val items =
      when {
        count <= 0 -> stringResource(R.string.settings_trash_none)
        count == 1 -> stringResource(R.string.settings_trash_one)
        count == 2 -> stringResource(R.string.settings_trash_two)
        count in 3..10 -> stringResource(R.string.settings_trash_few, count)
        else -> stringResource(R.string.settings_trash_many, count)
      }
  return "$items · ${stringResource(R.string.settings_trash_hint)}"
}

// --- Intents ---------------------------------------------------------------------------------

/** Opens the support chat, or says it cannot (no WhatsApp installed). */
internal fun openSupport(context: Context) {
  val number = context.getString(R.string.support_whatsapp_number)
  try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number")))
  } catch (_: ActivityNotFoundException) {
    Toast.makeText(context, R.string.support_unavailable, Toast.LENGTH_SHORT).show()
  }
}

/** Android's own per-app notification settings, where sound and vibration live. */
internal fun openNotificationSettings(context: Context) {
  try {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    )
  } catch (_: ActivityNotFoundException) {
    Toast.makeText(context, R.string.settings_notification_settings_failed, Toast.LENGTH_SHORT)
        .show()
  }
}
