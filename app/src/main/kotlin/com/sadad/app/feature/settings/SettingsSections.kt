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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sadad.app.BuildConfig
import com.sadad.app.R
import com.sadad.app.feature.photo.PhotoKind
import com.sadad.app.feature.photo.PhotoStore
import com.sadad.app.feature.updates.UpdateState
import com.sadad.app.ui.components.SegmentedGap
import com.sadad.app.ui.components.SignChoice
import com.sadad.app.ui.components.formatCents
import com.sadad.app.ui.components.segmentShape
import com.sadad.app.ui.theme.sadadBrand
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
    onOpenPhoto: () -> Unit,
    onAddStore: () -> Unit,
    onPickStore: () -> Unit,
) {
  val open = store.accounts.firstOrNull { it.active }?.storeUserId
  item {
    val scheme = MaterialTheme.colorScheme
    BoardCard(radius = 16.dp) {
      Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        StorePhoto(open, onOpenPhoto)
        val description = stringResource(R.string.settings_edit_profile_description)
        Column(
            modifier =
                Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClickLabel = description, role = Role.Button) {
                      commands.editProfile(store)
                    }
                    .semantics(mergeDescendants = true) {}
                    .testTag(SettingsTags.PROFILE)
                    .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.Center,
        ) {
          Text(
              text =
                  store.storeName.ifBlank {
                    store.accounts.firstOrNull { it.active }?.username.orEmpty()
                  },
              color = scheme.onSurface,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
          Text(
              text = stringResource(R.string.settings_user_line, store.userName),
              color = scheme.onSurfaceVariant,
              style = MaterialTheme.typography.bodyMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
        }
        // Hidden with one store: nothing to switch to, and adding a second one waits on #296. A
        // phone that already holds two keeps it, or it could not reach the other store.
        if (store.accounts.size > 1) {
          // The board draws this 40 dp tall; the 48 dp touch target is the shell's rule.
          Surface(
              onClick = onToggleStores,
              shape = MaterialTheme.shapes.medium,
              color = scheme.surfaceVariant,
              contentColor = linkColor(),
              modifier = Modifier.heightIn(min = 48.dp).testTag(SettingsTags.SWITCHER),
          ) {
            Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), Alignment.Center) {
              Text(
                  stringResource(R.string.settings_switcher),
                  style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
      }
      if (storesOpen) {
        HorizontalDivider(color = scheme.outlineVariant)
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          for (saved in store.accounts) {
            StoreRow(
                saved,
                onPick = {
                  if (!saved.active) commands.switchTo(saved.storeUserId)
                  onPickStore()
                },
            )
          }
          AddStoreRow(
              onAddStore = {
                onPickStore()
                onAddStore()
              }
          )
        }
      }
    }
  }
}

/** The store's photo, or the shop glyph when it has none; tapping it opens the photo editor. */
@Composable
private fun StorePhoto(storeUserId: String?, onOpenPhoto: () -> Unit) {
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
  val description = stringResource(R.string.photo_store)
  Surface(
      onClick = { if (storeUserId != null) onOpenPhoto() },
      enabled = storeUserId != null,
      shape = MaterialTheme.shapes.medium,
      color = scheme.primary,
      modifier =
          Modifier.size(48.dp)
              .semantics { contentDescription = description }
              .testTag(SettingsTags.PHOTO),
  ) {
    val image = bitmap
    // Surface stretches its child to its own size; the Box centres the 24 dp glyph again.
    Box(contentAlignment = Alignment.Center) {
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
}

/** One saved store in the expanded switcher: its 32 dp initials block, then its name. */
@Composable
private fun StoreRow(store: SavedStore, onPick: () -> Unit) {
  val name = store.storeName.ifBlank { store.username }
  Surface(
      onClick = onPick,
      shape = MaterialTheme.shapes.medium,
      color = Color.Transparent,
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
  ) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Initials(name)
      Text(
          text = name,
          color = MaterialTheme.colorScheme.onSurface,
          style = MaterialTheme.typography.bodyLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** «إضافة متجر»: the board's dashed circle with a plus, then the link-coloured label. */
@Composable
private fun AddStoreRow(onAddStore: () -> Unit) {
  val link = linkColor()
  val dashed = MaterialTheme.colorScheme.onSurfaceVariant
  Surface(
      onClick = onAddStore,
      shape = MaterialTheme.shapes.medium,
      color = Color.Transparent,
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(SettingsTags.ADD_STORE),
  ) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
          Modifier.size(32.dp).drawBehind {
            val stroke = 1.5.dp.toPx()
            drawCircle(
                color = dashed,
                radius = size.minDimension / 2 - stroke / 2,
                style =
                    Stroke(
                        width = stroke,
                        pathEffect =
                            PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                    ),
            )
          },
          contentAlignment = Alignment.Center,
      ) {
        Icon(
            painterResource(R.drawable.ic_record),
            contentDescription = null,
            tint = link,
            modifier = Modifier.size(16.dp),
        )
      }
      Text(
          stringResource(R.string.settings_add_store),
          color = link,
          style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

/**
 * Hidden to keep the Store tab simple; the screen and its route stay. While false, a revoked phone
 * comes back through the dashboard's «إعادة الاعتماد».
 */
private const val SHOW_RECOVERY = false

internal fun LazyListScope.devicesSection(devices: DevicesSlice, navigation: SettingsNavigation) {
  item {
    val waiting = devices.unsent > 0
    val count = if (SHOW_RECOVERY) 3 else 2
    Section(stringResource(R.string.settings_devices_heading)) {
      SegmentedListItem(
          shapes = rowShapes(0, count),
          leadingContent = {
            Box(Modifier.size(12.dp).background(statusColor(devices), CircleShape))
          },
          supportingContent = syncDetail(devices)?.let { detail -> { Text(detail) } },
          trailingContent = {
            TextButton(
                onClick = navigation.onSyncNow,
                modifier = Modifier.testTag(SettingsTags.SYNC_NOW),
            ) {
              Text(stringResource(R.string.settings_sync_now))
            }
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
                    DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm:ss", Locale.US)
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

internal fun LazyListScope.appearanceSection(
    theme: ThemeChoice,
    sign: SignChoice,
    commands: AppearanceModule,
    context: Context,
) {
  item {
    Section(stringResource(R.string.settings_appearance_heading)) {
      val choices =
          listOf(
              ThemeChoice.SYSTEM to stringResource(R.string.settings_theme_system),
              ThemeChoice.LIGHT to stringResource(R.string.settings_theme_light),
              ThemeChoice.DARK to stringResource(R.string.settings_theme_dark),
          )
      // One connected toggle group: exactly one choice is on.
      Row(
          Modifier.fillMaxWidth().testTag(SettingsTags.THEME),
          horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
      ) {
        choices.forEachIndexed { i, (choice, label) ->
          ToggleButton(
              checked = theme == choice,
              onCheckedChange = { commands.setTheme(choice) },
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
      Text(
          stringResource(R.string.settings_sign_label),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyMedium,
      )
      val signChoices =
          listOf(
              SignChoice.DEFAULT to
                  (SettingsTags.SIGN_DEFAULT to stringResource(R.string.settings_sign_default)),
              SignChoice.FLIPPED to
                  (SettingsTags.SIGN_FLIPPED to stringResource(R.string.settings_sign_flipped)),
          )
      Row(
          Modifier.fillMaxWidth().testTag(SettingsTags.SIGN),
          horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
      ) {
        signChoices.forEachIndexed { i, (choice, tagAndLabel) ->
          val (tag, label) = tagAndLabel
          ToggleButton(
              checked = sign == choice,
              onCheckedChange = { commands.setSign(choice) },
              shapes =
                  when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    signChoices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                  },
              modifier = Modifier.weight(1f).testTag(tag).semantics { role = Role.RadioButton },
          ) {
            Text(label, maxLines = 1)
          }
        }
      }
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

/** The store card's surface: the white lowest container, no border. */
@Composable
private fun BoardCard(
    radius: Dp = 12.dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
  Card(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(radius),
      colors =
          CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
          ),
  ) {
    Column(content = content)
  }
}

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
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
  // Not the toggleable SegmentedListItem: it announces a checkbox and tints the row when on.
  val shape = segmentShape(index, count)
  SegmentedListItem(
      shapes = ListItemDefaults.shapes(shape = shape),
      modifier =
          Modifier.clip(shape)
              .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
      supportingContent = { Text(detail) },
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

/** The board's link colour: `--link`, the primary in light and the accent in dark. */
@Composable internal fun linkColor(): Color = sadadBrand.link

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
  val brand = sadadBrand
  return when (devices.sync) {
    SyncLine.SignedOut,
    SyncLine.Revoked,
    SyncLine.Suspended,
    SyncLine.PasswordChangeRequired,
    is SyncLine.Failed -> brand.debt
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
              }
          ),
      color = sadadBrand.debt,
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
