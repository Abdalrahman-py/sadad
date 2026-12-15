package com.sadad.app.prototypes

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sadad.app.R
import com.sadad.app.ui.components.MoneyText
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.app.ui.theme.SadadTypography
import java.util.Locale

/*
 * THROWAWAY prototypes for ticket 230 / issue #433 (spec #431). This file lives only on a
 * ui-shots branch and must never be merged. Each screen is a picture for the owner to pick
 * from; nothing here is wired into navigation, data or tests outside the screenshot suite.
 */

enum class HomeVariant {
  A,
  B,
  C,
  D,
}

enum class MarkerStyle {
  /** Tinted −/+ circle; the time alone is the subtitle. */
  CIRCLE,
  /** Small «دين» / «دفعة» label; the time alone is the subtitle. */
  LABEL,
  /** Explicit −/+ sign and the word under the amount in the trailing column. */
  SIGN,
}

enum class AddPersonLayout {
  STACK,
  CARD,
  CONTACTS_FIRST,
}

enum class ContactsEntryForm {
  LIST_ROW,
  SEARCH_ICON,
  BOTH,
}

enum class PrototypeTab {
  HOME,
  PEOPLE,
  ACTIVITY,
  STORE,
  NONE,
}

// --------------------------------------------------------------------------- theme

@Composable
fun PrototypeTheme(dark: Boolean, brighter: Boolean = false, content: @Composable () -> Unit) {
  if (!brighter) {
    SadadTheme(dark = dark) {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
    return
  }
  val colors = if (dark) BrighterDarkColors else BrighterLightColors
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    MaterialExpressiveTheme(
        colorScheme = colors,
        shapes = Shapes(),
        typography = SadadTypography,
        content = content,
    )
  }
}

// Proposed brighter palette: saturated greens and brighter surfaces, normal text >= 7:1 on every
// surface, debt red vs payment green separated on both hue and lightness (see notes/230.md).
val BrighterLightColors =
    lightColorScheme(
        primary = Color(0xFF005C2E),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFBFFAD3),
        onPrimaryContainer = Color(0xFF002413),
        inversePrimary = Color(0xFF5BE69B),
        secondary = Color(0xFF005C2E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFBEF7D2),
        onSecondaryContainer = Color(0xFF002513),
        tertiary = Color(0xFF005E50),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFA8F5E2),
        onTertiaryContainer = Color(0xFF002A24),
        background = Color(0xFFF7FCF9),
        onBackground = Color(0xFF0A1410),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0A1410),
        surfaceVariant = Color(0xFFE3F1E8),
        onSurfaceVariant = Color(0xFF24392E),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFF16261D),
        inverseOnSurface = Color(0xFFEAF6EE),
        error = Color(0xFFA51912),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD4),
        onErrorContainer = Color(0xFF3F0A07),
        outline = Color(0xFF2A4034),
        outlineVariant = Color(0xFFBED6C8),
        scrim = Color.Black,
        surfaceBright = Color(0xFFFFFFFF),
        surfaceContainer = Color(0xFFEAF6EF),
        surfaceContainerHigh = Color(0xFFE2F1E8),
        surfaceContainerHighest = Color(0xFFD8EBE0),
        surfaceContainerLow = Color(0xFFF1FAF4),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFCFE5D7),
    )

val BrighterDarkColors =
    darkColorScheme(
        primary = Color(0xFF5BE69B),
        onPrimary = Color(0xFF00210E),
        primaryContainer = Color(0xFF7DF0B4),
        onPrimaryContainer = Color(0xFF002312),
        inversePrimary = Color(0xFF005C2E),
        secondary = Color(0xFF5BE69B),
        onSecondary = Color(0xFF00210E),
        secondaryContainer = Color(0xFF1B4A32),
        onSecondaryContainer = Color(0xFFD6FFE4),
        tertiary = Color(0xFF4DD9C0),
        onTertiary = Color(0xFF00201C),
        tertiaryContainer = Color(0xFF0E4F46),
        onTertiaryContainer = Color(0xFFC9FFF5),
        background = Color(0xFF08100B),
        onBackground = Color(0xFFF2FFF6),
        surface = Color(0xFF0A140E),
        onSurface = Color(0xFFF2FFF6),
        surfaceVariant = Color(0xFF1E3328),
        onSurfaceVariant = Color(0xFFBFD8C9),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFFE2F4E8),
        inverseOnSurface = Color(0xFF16261D),
        error = Color(0xFFFF8A80),
        onError = Color(0xFF3F0503),
        errorContainer = Color(0xFF5E1611),
        onErrorContainer = Color(0xFFFFDAD5),
        outline = Color(0xFF9BB8A8),
        outlineVariant = Color(0xFF2E4639),
        scrim = Color.Black,
        surfaceBright = Color(0xFF2A3F34),
        surfaceContainer = Color(0xFF122019),
        surfaceContainerHigh = Color(0xFF172820),
        surfaceContainerHighest = Color(0xFF1D3027),
        surfaceContainerLow = Color(0xFF0D1812),
        surfaceContainerLowest = Color(0xFF060C08),
        surfaceDim = Color(0xFF08100B),
    )

// --------------------------------------------------------------------------- shell

@Composable
private fun PrototypeScaffold(
    title: String,
    showBack: Boolean = false,
    selectedTab: PrototypeTab = PrototypeTab.HOME,
    showBottomBar: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  Scaffold(
      containerColor = scheme.background,
      topBar = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          if (showBack) {
            Icon(
                painterResource(R.drawable.ic_back),
                contentDescription = null,
                tint = scheme.onSurface,
                modifier = Modifier.padding(end = 12.dp).size(24.dp),
            )
          }
          Text(
              title,
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
              color = scheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
          )
          if (!showBack) {
            Icon(
                painterResource(R.drawable.ic_notifications),
                contentDescription = null,
                tint = scheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
          }
        }
      },
      bottomBar = { if (showBottomBar) PrototypeBottomBar(selectedTab) },
  ) { insets ->
    Column(
        Modifier.fillMaxSize().padding(insets).padding(horizontal = 16.dp),
        content = content,
    )
  }
}

@Composable
private fun PrototypeBottomBar(selected: PrototypeTab) {
  val scheme = MaterialTheme.colorScheme
  Surface(
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      color = scheme.surfaceContainer,
      modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      BarTab(
          "الرئيسية",
          if (selected == PrototypeTab.HOME) R.drawable.ic_home_fill else R.drawable.ic_home,
          selected == PrototypeTab.HOME,
          Modifier.weight(1f),
      )
      BarTab(
          "الأشخاص",
          if (selected == PrototypeTab.PEOPLE) R.drawable.ic_people_fill else R.drawable.ic_people,
          selected == PrototypeTab.PEOPLE,
          Modifier.weight(1f),
      )
      Box(Modifier.weight(1.55f), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(50),
            color = scheme.primary,
            contentColor = scheme.onPrimary,
        ) {
          Row(
              Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
                painterResource(R.drawable.ic_add_circle_fill),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
            Text(
                "تسجيل",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
          }
        }
      }
      BarTab(
          "الحركات",
          if (selected == PrototypeTab.ACTIVITY) R.drawable.ic_activity_fill
          else R.drawable.ic_activity,
          selected == PrototypeTab.ACTIVITY,
          Modifier.weight(1f),
      )
      BarTab(
          "المتجر",
          if (selected == PrototypeTab.STORE) R.drawable.ic_store_fill else R.drawable.ic_store,
          selected == PrototypeTab.STORE,
          Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun BarTab(label: String, icon: Int, selected: Boolean, modifier: Modifier = Modifier) {
  val scheme = MaterialTheme.colorScheme
  val tint = if (selected) scheme.primary else scheme.onSurfaceVariant
  Column(
      modifier,
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
  ) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(24.dp),
    )
    Spacer(Modifier.height(3.dp))
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = tint,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
    )
  }
}

// --------------------------------------------------------------------------- samples

private data class SampleMovement(
    val name: String,
    val amount: String,
    val payment: Boolean,
    val time: String,
)

private val sampleMovements =
    listOf(
        SampleMovement("مريم حسن", "₪ 50", payment = true, time = "14:05"),
        SampleMovement("أحمد سالم", "₪ 250", payment = false, time = "13:40"),
        SampleMovement("ليلى عمر", "₪ 48", payment = true, time = "12:15"),
        SampleMovement("خالد يوسف", "₪ 75", payment = false, time = "11:20"),
        SampleMovement("مخبز الأمل", "₪ 90", payment = false, time = "10:10"),
        SampleMovement("سالم عادل", "₪ 20", payment = true, time = "09:15"),
    )

private data class SamplePerson(
    val name: String,
    val subtitle: String,
    val word: String,
    val amount: String?,
    val payment: Boolean?,
    val supplier: Boolean = false,
)

private val samplePeople =
    listOf(
        SamplePerson("مريم حسن", "…3456", "عليه", "₪ 1,120", payment = false),
        SamplePerson("أحمد سالم", "…5432", "عليه", "₪ 312.5", payment = false),
        SamplePerson("خالد يوسف", "بدون رقم", "عليه", "₪ 93.75", payment = false),
        SamplePerson("ليلى عمر", "…1222", "عليه", "₪ 120", payment = false),
        SamplePerson("مخبز الأمل", "…3444", "له", "₪ 1,125", payment = true, supplier = true),
        SamplePerson("سالم عادل", "…0909", "مسدد", null, payment = null),
    )

// --------------------------------------------------------------------------- home

@Composable
fun PrototypeHome(variant: HomeVariant) {
  PrototypeScaffold(title = "متجري", selectedTab = PrototypeTab.HOME) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      when (variant) {
        HomeVariant.A -> HomeACard()
        HomeVariant.B -> HomeBHero()
        HomeVariant.C -> HomeCNumbers()
        HomeVariant.D -> {
          OverallLine()
          HomeACard()
        }
      }
      MovementsHeader()
      MovementsList(
          style = MarkerStyle.CIRCLE,
          plain = variant == HomeVariant.C,
      )
    }
  }
}

@Composable
private fun HomeACard() {
  val scheme = MaterialTheme.colorScheme
  Surface(
      shape = RoundedCornerShape(28.dp),
      color = scheme.primaryContainer,
      contentColor = scheme.onPrimaryContainer,
      modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
            "اليوم",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text("الاثنين 14 ديسمبر", style = MaterialTheme.typography.bodySmall)
      }
      Column {
        Text("صافي اليوم", style = MaterialTheme.typography.bodyMedium)
        MoneyText(
            "₪ 1,626.25",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
        )
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
          Text("ديون اليوم", style = MaterialTheme.typography.bodySmall)
          MoneyText(
              "₪ 2,406.25",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          )
        }
        Column(Modifier.weight(1f)) {
          Text("تحصيل اليوم", style = MaterialTheme.typography.bodySmall)
          MoneyText(
              "₪ 780",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          )
          Text("دفعتان", style = MaterialTheme.typography.bodySmall)
        }
      }
    }
  }
}

@Composable
private fun OverallLine() {
  val scheme = MaterialTheme.colorScheme
  Row(
      Modifier.fillMaxWidth().padding(horizontal = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        "لك عند الناس",
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
    )
    MoneyText(
        "₪ 1,626.25",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = scheme.onSurface,
    )
  }
}

@Composable
private fun HomeBHero() {
  val scheme = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
          Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text("اليوم", style = MaterialTheme.typography.bodyMedium)
          MoneyText(
              "₪ 1,626.25",
              style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
          )
        }
        Text("الاثنين 14 ديسمبر", style = MaterialTheme.typography.bodySmall)
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      HomeTile(
          label = "ديون اليوم",
          amount = "₪ 2,406.25",
          detail = null,
          tone = scheme.error,
          icon = R.drawable.ic_balance_owes,
          modifier = Modifier.weight(1f),
      )
      HomeTile(
          label = "تحصيل اليوم",
          amount = "₪ 780",
          detail = "دفعتان",
          tone = scheme.tertiary,
          icon = R.drawable.ic_balance_credit,
          modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun HomeTile(
    label: String,
    amount: String,
    detail: String?,
    tone: Color,
    icon: Int,
    modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  Surface(
      shape = RoundedCornerShape(24.dp),
      color = scheme.surfaceContainerLowest,
      border = BorderStroke(1.dp, scheme.outlineVariant),
      modifier = modifier,
  ) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        Icon(painterResource(icon), null, tint = tone, modifier = Modifier.size(20.dp))
      }
      MoneyText(
          amount,
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = tone,
      )
      if (detail != null) {
        Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
      }
    }
  }
}

@Composable
private fun HomeCNumbers() {
  val scheme = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("اليوم", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
    Column(Modifier.padding(vertical = 4.dp)) {
      Text(
          "ديون اليوم",
          style = MaterialTheme.typography.bodyMedium,
          color = scheme.onSurfaceVariant,
      )
      MoneyText(
          "₪ 2,406.25",
          style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
          color = scheme.onSurface,
      )
    }
    HorizontalDivider(color = scheme.outlineVariant)
    Column(Modifier.padding(vertical = 4.dp)) {
      Text(
          "تحصيل اليوم",
          style = MaterialTheme.typography.bodyMedium,
          color = scheme.onSurfaceVariant,
      )
      MoneyText(
          "₪ 780",
          style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
          color = scheme.onSurface,
      )
      Text("دفعتان", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
    HorizontalDivider(color = scheme.outlineVariant)
  }
}

@Composable
private fun MovementsHeader() {
  val scheme = MaterialTheme.colorScheme
  Row(
      Modifier.fillMaxWidth().padding(top = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
        "آخر حركات اليوم",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = scheme.onSurface,
    )
    Text(
        "عرض الكل (12)",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = scheme.primary,
    )
  }
}

@Composable
private fun MovementsList(style: MarkerStyle, plain: Boolean) {
  Column(
      Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(if (plain) 0.dp else 6.dp),
  ) {
    sampleMovements.take(5).forEachIndexed { index, movement ->
      MovementRow(movement, style, plain)
      if (plain && index < 4) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }
    }
  }
}

// --------------------------------------------------------------------------- row markers

@Composable
fun PrototypeRowMarkers(style: MarkerStyle) {
  val caption =
      when (style) {
        MarkerStyle.CIRCLE -> "أ · دائرة −/+ ملوّنة، والوقت وحده"
        MarkerStyle.LABEL -> "ب · شارة صغيرة «دين» / «دفعة»"
        MarkerStyle.SIGN -> "ج · إشارة −/+ والكلمة تحت المبلغ"
      }
  PrototypeScaffold(title = "الحركات", selectedTab = PrototypeTab.ACTIVITY) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
          caption,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(bottom = 4.dp),
      )
      sampleMovements.forEach { movement -> MovementRow(movement, style, plain = false) }
    }
  }
}

@Composable
private fun MovementRow(movement: SampleMovement, style: MarkerStyle, plain: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val tone = if (movement.payment) scheme.tertiary else scheme.error
  val container = if (movement.payment) scheme.tertiaryContainer else scheme.errorContainer
  val ink = if (movement.payment) scheme.onTertiaryContainer else scheme.onErrorContainer
  val word = if (movement.payment) "دفعة" else "دين"
  val sign = if (movement.payment) "+" else "−"
  val body: @Composable () -> Unit = {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      when (style) {
        MarkerStyle.CIRCLE ->
            Box(
                Modifier.size(40.dp).background(container, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
              Icon(
                  painterResource(
                      if (movement.payment) R.drawable.ic_sign_plus else R.drawable.ic_sign_minus
                  ),
                  contentDescription = null,
                  tint = ink,
                  modifier = Modifier.size(22.dp),
              )
            }
        MarkerStyle.LABEL ->
            Surface(shape = RoundedCornerShape(10.dp), color = container, contentColor = ink) {
              Text(
                  word,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
        MarkerStyle.SIGN -> {}
      }
      Column(Modifier.weight(1f)) {
        Text(
            movement.name,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            movement.time,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
      }
      if (style == MarkerStyle.SIGN) {
        Column(horizontalAlignment = Alignment.End) {
          MoneyText(
              "$sign${movement.amount}",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = tone,
          )
          Text(word, style = MaterialTheme.typography.labelSmall, color = tone)
        }
      } else {
        MoneyText(
            movement.amount,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = tone,
        )
      }
    }
  }
  if (plain) {
    body()
  } else {
    Surface(
        color = scheme.surfaceContainerLowest,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
      body()
    }
  }
}

// --------------------------------------------------------------------------- add person

@Composable
fun PrototypeAddPerson(layout: AddPersonLayout) {
  PrototypeScaffold(title = "إضافة شخص", showBack = true, selectedTab = PrototypeTab.PEOPLE) {
    Column(Modifier.fillMaxSize()) {
      Column(
          Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        when (layout) {
          AddPersonLayout.STACK -> {
            Field(label = "اسم الشخص", hint = "الاسم الكامل")
            Field(
                label = "رقم الواتساب",
                hint = "0599123456",
                leading = "+970",
                trailingIcon = R.drawable.ic_people,
            )
            KindSwitch()
            DetailsLink()
          }
          AddPersonLayout.CARD -> {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                  Modifier.padding(16.dp),
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Box(
                    Modifier.size(44.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                  Icon(
                      painterResource(R.drawable.ic_person_add),
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.size(24.dp),
                  )
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Field(label = "اسم الشخص", hint = "الاسم الكامل")
                  Field(
                      label = "رقم الواتساب",
                      hint = "0599123456",
                      leading = "+970",
                      trailingIcon = R.drawable.ic_people,
                  )
                  KindSwitch()
                }
              }
            }
            DetailsLink()
          }
          AddPersonLayout.CONTACTS_FIRST -> {
            ContactsImportRow()
            Field(label = "اسم الشخص", hint = "الاسم الكامل")
            Field(
                label = "رقم الواتساب",
                hint = "0599123456",
                leading = "+970",
                trailingIcon = R.drawable.ic_people,
            )
            KindSwitch()
            DetailsLink()
          }
        }
      }
      SaveActions()
    }
  }
}

@Composable
private fun Field(
    label: String,
    hint: String,
    value: String = "",
    leading: String? = null,
    trailingIcon: Int? = null,
) {
  val scheme = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth()) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = scheme.onSurface,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    OutlinedTextField(
        value = value,
        onValueChange = {},
        singleLine = true,
        placeholder = { Text(hint, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon =
            leading?.let {
              { Text(it, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface) }
            },
        trailingIcon =
            trailingIcon?.let {
              {
                Icon(
                    painterResource(it),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
              }
            },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun KindSwitch() {
  val scheme = MaterialTheme.colorScheme
  Row(
      Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("النوع", style = MaterialTheme.typography.labelMedium, color = scheme.onSurface)
    Spacer(Modifier.weight(1f))
    KindPill("زبون", selected = true)
    KindPill("مورّد", selected = false)
  }
}

@Composable
private fun KindPill(label: String, selected: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Surface(
      shape = RoundedCornerShape(50),
      color = if (selected) scheme.primaryContainer else scheme.surfaceVariant,
      contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
  ) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun DetailsLink() {
  val scheme = MaterialTheme.colorScheme
  Row(
      Modifier.fillMaxWidth().padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text("تفاصيل أخرى", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
    Icon(
        painterResource(R.drawable.ic_chevron_down_wide),
        contentDescription = null,
        tint = scheme.primary,
        modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun ContactsImportRow() {
  val scheme = MaterialTheme.colorScheme
  Surface(
      shape = RoundedCornerShape(20.dp),
      color = scheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
          Modifier.size(44.dp).background(scheme.primaryContainer, CircleShape),
          contentAlignment = Alignment.Center,
      ) {
        Icon(
            painterResource(R.drawable.ic_person_add),
            contentDescription = null,
            tint = scheme.onPrimaryContainer,
            modifier = Modifier.size(24.dp),
        )
      }
      Column(Modifier.weight(1f)) {
        Text(
            "من جهات الاتصال",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
        Text(
            "اختر شخصًا لتعبئة الاسم والرقم",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
      }
      Icon(
          painterResource(R.drawable.ic_chevron_start),
          contentDescription = null,
          tint = scheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun SaveActions() {
  val scheme = MaterialTheme.colorScheme
  Row(
      Modifier.fillMaxWidth().padding(vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Button(
        onClick = {},
        modifier = Modifier.weight(1f).height(52.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
      Text(
          "حفظ",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
      )
    }
    OutlinedButton(
        onClick = {},
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.weight(1f).height(52.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
      Text(
          "حفظ وتسجيل دين",
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
      )
    }
  }
}

// --------------------------------------------------------------------------- contacts entry

@Composable
fun PrototypeContactsEntry(form: ContactsEntryForm) {
  PrototypeScaffold(title = "تسجيل دين أو دفعة", showBack = true, selectedTab = PrototypeTab.HOME) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      PickerSearch(withContactsIcon = form != ContactsEntryForm.LIST_ROW)
      if (form != ContactsEntryForm.SEARCH_ICON) {
        ContactsRow()
      }
      Text(
          when (form) {
            ContactsEntryForm.LIST_ROW -> "أ · صف في القائمة بأيقونة ملوّنة"
            ContactsEntryForm.SEARCH_ICON -> "ب · أيقونة داخل حقل البحث"
            ContactsEntryForm.BOTH -> "ج · الصف والأيقونة معًا"
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp),
      )
      samplePeople.forEach { person -> PersonListRow(person) }
    }
  }
}

@Composable
private fun PickerSearch(withContactsIcon: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Surface(
      color = scheme.surfaceContainerHigh,
      shape = CircleShape,
      modifier = Modifier.fillMaxWidth().height(52.dp),
  ) {
    Row(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
          painterResource(R.drawable.ic_search),
          contentDescription = null,
          tint = scheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp),
      )
      Text(
          "ابحث بالاسم أو رقم الهاتف",
          style = MaterialTheme.typography.bodyLarge,
          color = scheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
      )
      if (withContactsIcon) {
        Box(
            Modifier.size(38.dp).background(scheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
          Icon(
              painterResource(R.drawable.ic_person_add),
              contentDescription = null,
              tint = scheme.onPrimaryContainer,
              modifier = Modifier.size(22.dp),
          )
        }
      } else {
        Spacer(Modifier.width(8.dp))
      }
    }
  }
}

@Composable
private fun ContactsRow() {
  val scheme = MaterialTheme.colorScheme
  Row(
      Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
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
          modifier = Modifier.size(22.dp),
      )
    }
    Text(
        "من جهات الاتصال",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        color = scheme.onSurface,
        modifier = Modifier.weight(1f),
    )
    Icon(
        painterResource(R.drawable.ic_chevron_start),
        contentDescription = null,
        tint = scheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun PersonListRow(person: SamplePerson) {
  val scheme = MaterialTheme.colorScheme
  val tone =
      when (person.payment) {
        true -> scheme.tertiary
        false -> scheme.error
        null -> scheme.onSurfaceVariant
      }
  Surface(
      shape = RoundedCornerShape(20.dp),
      color = scheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
          Modifier.size(40.dp).background(scheme.surfaceVariant, CircleShape),
          contentAlignment = Alignment.Center,
      ) {
        Icon(
            painterResource(R.drawable.ic_people_fill),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
      }
      Column(Modifier.weight(1f)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
              person.name,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Medium,
              color = scheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
          if (person.supplier) {
            Surface(color = scheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
              Text(
                  "مورّد",
                  style = MaterialTheme.typography.labelSmall,
                  color = scheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
              )
            }
          }
        }
        Text(
            person.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
      }
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(person.word, style = MaterialTheme.typography.bodySmall, color = tone)
        if (person.amount != null) {
          MoneyText(
              person.amount,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = tone,
          )
        }
      }
    }
  }
}

// --------------------------------------------------------------------------- palette

@Composable
fun PrototypePalette(brighter: Boolean) {
  PrototypeScaffold(
      title = if (brighter) "لوحة أبرز" else "اللوحة الحالية",
      selectedTab = PrototypeTab.HOME,
      showBottomBar = false,
  ) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
          if (brighter) "مقترح: ألوان أبرز، نص عادي 7:1 أو أكثر، أحمر الدين وأخضر الدفعة يتمايزان"
          else "الحالي: ألوان باهتة، أحمر الدين 6.5:1 على الأبيض",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      PaletteSwatches()
      PaletteExample()
    }
  }
}

@Composable
private fun PaletteSwatches() {
  val scheme = MaterialTheme.colorScheme
  val rows =
      listOf(
          Triple(
              "primary (زر/رابط)",
              scheme.primary,
              "أبيض عليه ${contrastLabel(scheme.onPrimary, scheme.primary)}",
          ),
          Triple(
              "surface (خلفية)",
              scheme.surface,
              "النص ${contrastLabel(scheme.onSurface, scheme.surface)}",
          ),
          Triple(
              "نص ثانوي",
              scheme.onSurfaceVariant,
              "على الخلفية ${contrastLabel(scheme.onSurfaceVariant, scheme.surface)}",
          ),
          Triple(
              "error (دين)",
              scheme.error,
              "على الخلفية ${contrastLabel(scheme.error, scheme.surface)}",
          ),
          Triple(
              "tertiary (دفعة)",
              scheme.tertiary,
              "على الخلفية ${contrastLabel(scheme.tertiary, scheme.surface)}",
          ),
          Triple(
              "hero container",
              scheme.primaryContainer,
              "نصه ${contrastLabel(scheme.onPrimaryContainer, scheme.primaryContainer)}",
          ),
      )
  rows.forEach { (label, color, ratio) ->
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
          shape = RoundedCornerShape(10.dp),
          color = color,
          border = BorderStroke(1.dp, scheme.outlineVariant),
          modifier = Modifier.size(34.dp),
      ) {}
      Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
        Text(
            hexOf(color),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
      }
      Text(
          ratio,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = scheme.onSurface,
      )
    }
  }
}

@Composable
private fun PaletteExample() {
  val scheme = MaterialTheme.colorScheme
  Surface(
      shape = RoundedCornerShape(24.dp),
      color = scheme.surface,
      border = BorderStroke(1.dp, scheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
          "مثال على النص والأرقام",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = scheme.onSurface,
      )
      Text(
          "الاسم ورقم الهاتف",
          style = MaterialTheme.typography.bodyMedium,
          color = scheme.onSurfaceVariant,
      )
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
          Text("دين", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
          MoneyText(
              "−₪ 250",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = scheme.error,
          )
        }
        Column(Modifier.weight(1f)) {
          Text(
              "دفعة",
              style = MaterialTheme.typography.labelMedium,
              color = scheme.onSurfaceVariant,
          )
          MoneyText(
              "+₪ 50",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = scheme.tertiary,
          )
        }
      }
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
            onClick = {},
            modifier = Modifier.height(46.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
          Text("حفظ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
        ) {
          Text(
              "تسجيل",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          )
        }
      }
    }
  }
}

// --------------------------------------------------------------------------- bottom bar screen

@Composable
fun PrototypeBottomBarScreen() {
  PrototypeScaffold(title = "الرئيسية", selectedTab = PrototypeTab.HOME) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
          "الشريط السفلي: زوايا علوية 28dp، وزر «تسجيل» أخضر دائم",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      HomeACard()
      MovementsHeader()
      MovementsList(style = MarkerStyle.CIRCLE, plain = false)
    }
  }
}

private fun contrastLabel(a: Color, b: Color): String {
  val la = a.luminance()
  val lb = b.luminance()
  val ratio = (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
  return String.format(Locale.US, "%.2f:1", ratio)
}

private fun hexOf(color: Color): String =
    String.format(Locale.US, "#%06X", color.toArgb() and 0xFFFFFF)
