package com.sadad.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.sadad.app.BuildConfig
import com.sadad.app.LocalGraph
import com.sadad.app.R
import com.sadad.app.export.MovementKind
import com.sadad.app.feature.activity.ActivityScreen
import com.sadad.app.feature.auth.AwaitingApprovalScreen
import com.sadad.app.feature.auth.LoginScreen
import com.sadad.app.feature.auth.PasswordChangeScreen
import com.sadad.app.feature.auth.navigateAuth
import com.sadad.app.feature.contactform.ContactFormScreen
import com.sadad.app.feature.contactpicker.ContactPickerScreen
import com.sadad.app.feature.contactpicker.PickedContact
import com.sadad.app.feature.contacts.ContactDetailScreen
import com.sadad.app.feature.history.HistoryScreen
import com.sadad.app.feature.history.HistoryViewModel
import com.sadad.app.feature.history.Period
import com.sadad.app.feature.history.statementSource
import com.sadad.app.feature.home.HomeScreen
import com.sadad.app.feature.lock.LockGate
import com.sadad.app.feature.notifications.NotificationsScreen
import com.sadad.app.feature.people.PeopleScreen
import com.sadad.app.feature.people.peopleViewModel
import com.sadad.app.feature.quickadd.PendingEntrySnackbar
import com.sadad.app.feature.quickadd.QUICK_ADD_RESTART
import com.sadad.app.feature.quickadd.QUICK_ADD_TYPED
import com.sadad.app.feature.quickadd.QuickAddScreen
import com.sadad.app.feature.recovery.RecoveryScreen
import com.sadad.app.feature.settings.StoreScreen
import com.sadad.app.feature.trash.TrashScreen
import com.sadad.app.feature.updates.AppUpdateScreen
import com.sadad.app.feature.updates.UpdateCenter
import com.sadad.app.feature.updates.UpdateState
import com.sadad.app.rememberGraph
import com.sadad.app.requireGraph
import com.sadad.app.ui.components.AppSnackbarHost
import com.sadad.app.ui.components.sadadPageBackground
import com.sadad.app.ui.theme.SadadTheme
import com.sadad.app.ui.theme.sadadBrand
import java.time.LocalDate
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

@Composable
fun SadadApp(
    startDestination: Any = Home,
    dark: Boolean = isSystemInDarkTheme(),
    navController: NavHostController = rememberNavController(),
) {
  val graph = rememberGraph()
  if (graph == null) {
    // The Keystore read behind the first graph runs off main; until it lands there is nothing to
    // show but the page.
    SadadTheme(dark = dark) { Box(Modifier.fillMaxSize().sadadPageBackground()) }
    return
  }
  val syncDot by remember(graph) { syncDot(graph) }.collectAsStateWithLifecycle(SyncDot.NONE)
  // One step back, or nowhere when this is the first screen.
  val back: () -> Unit = { navController.navigateUp() }
  SadadTheme(dark = dark) {
    LockGate {
      // Arabic-first, so the shell mirrors like the Java app did, whatever the device locale.
      CompositionLocalProvider(
          LocalLayoutDirection provides LayoutDirection.Rtl,
          LocalGraph provides graph,
      ) {
        SadadShell(
            navController,
            startDestination,
            syncDot,
            listPane = { peopleEntry ->
              // The People entry's own view model, so the search and filter are the same list's.
              CompositionLocalProvider(LocalViewModelStoreOwner provides peopleEntry) {
                PeopleScreen(
                    viewModel = peopleViewModel(),
                    onOpenContact = navController::openBesideList,
                    onAdd = { navController.navigate(ContactForm()) { popUpTo<People>() } },
                )
              }
            },
        ) {
          composable<Login> {
            LoginScreen(
                onNavigate = navController::navigateAuth,
                // Adding a store from the Store tab keeps that tab underneath, so back returns.
                onBack = if (navController.previousBackStackEntry != null) back else null,
            )
          }
          composable<PasswordChange> {
            PasswordChangeScreen(onNavigate = navController::navigateAuth)
          }
          composable<AwaitingApproval> {
            AwaitingApprovalScreen(onNavigate = navController::navigateAuth)
          }
          composable<Home> {
            HomeScreen(
                onOpenContact = { navController.navigate(ContactDetail(it)) },
                onRecord = navController::record,
                onOpenYesterday = navController::openYesterday,
                onOpenToday = navController::openToday,
            )
          }
          composable<People> {
            // Beside the list, which the shell draws, this page is only the empty detail pane.
            if (LocalListDetail.current) NoPersonChosen()
            else
                PeopleScreen(
                    onOpenContact = { navController.navigate(ContactDetail(it)) },
                    onAdd = { navController.navigate(ContactForm()) },
                )
          }
          composable<ContactDetail> {
            val contactId = it.toRoute<ContactDetail>().contactId
            ContactDetailScreen(
                contactId = contactId,
                // A Contact opened from a reminder is the first screen: back goes to People.
                onBack = { if (!navController.navigateUp()) navController.navigateTab(People()) },
                onRecord = { id, payment -> navController.navigate(QuickAdd(id, payment)) },
                onEdit = { navController.navigate(ContactForm(contactId)) },
            )
          }
          composable<ContactForm> { entry ->
            val editing = entry.toRoute<ContactForm>().contactId
            ContactFormScreen(
                contactId = editing,
                initialName = entry.toRoute<ContactForm>().initialName,
                // The contacts picker's result comes back through the form's own entry.
                picked = entry.savedStateHandle.get<PickedContact>(PICKED),
                onPickDelivered = { entry.savedStateHandle.remove<PickedContact>(PICKED) },
                onOpenPicker = { navController.navigate(ContactPicker) },
                onOpenContact = { id ->
                  if (editing != null) {
                    // Editing came from that person's page: saving goes back to it.
                    back()
                  } else {
                    // «حفظ فقط» on a new person: their page replaces the form.
                    navController.openSavedContact(id)
                  }
                },
                // The picked number belongs to someone in the archive: the trash lists them.
                onOpenTrash = {
                  navController.navigate(Trash) {
                    popUpTo<ContactForm> { inclusive = true }
                  }
                },
                // «حفظ وتسجيل دين» on a new person: QuickAdd records their first debt.
                onRecord = { id -> navController.openFirstDebtRecording(id) },
            )
          }
          composable<ContactPicker> {
            ContactPickerScreen(
                onResult = { result ->
                  // Back to the form with the result in its entry; it never re-enters the form.
                  navController.previousBackStackEntry?.savedStateHandle?.set(PICKED, result)
                  navController.popBackStack()
                },
                onBack = back,
            )
          }
          composable<QuickAdd> {
            val route = it.toRoute<QuickAdd>()
            QuickAddScreen(
                contactId = route.contactId,
                payment = route.payment,
                // A picked number of someone in the archive: they are restored from the trash.
                onOpenTrash = {
                  navController.navigate(Trash) { popUpTo<QuickAdd> { inclusive = true } }
                },
            )
          }
          composable<Activity> {
            val openContact: (String) -> Unit = { navController.navigate(ContactDetail(it)) }
            val route = it.toRoute<Activity>()
            if (route.isVisit) {
              HistoryScreen(onOpenContact = openContact, historyViewModel = visitStatement(route))
            } else {
              ActivityScreen(onOpenContact = openContact)
            }
          }
          composable<Store> {
            StoreScreen(
                onOpenTrash = { navController.navigate(Trash) },
                onOpenRecovery = { navController.navigate(Recovery) },
                onChangePassword = { navController.navigate(PasswordChange) },
                // Not navigateAuth: that empties the stack, and adding a store can be cancelled.
                onAddStore = { navController.navigate(Login) { launchSingleTop = true } },
                onNeedsLogin = { navController.navigateAuth(Login) },
                onOpenUpdates = { navController.navigate(AppUpdate) { launchSingleTop = true } },
            )
          }
          composable<Notifications> {
            NotificationsScreen(onOpenContact = { navController.navigate(ContactDetail(it)) })
          }
          composable<Trash> { TrashScreen() }
          composable<Recovery> { RecoveryScreen() }
          if (BuildConfig.SELF_UPDATE) composable<AppUpdate> { AppUpdateScreen(onBack = back) }
        }
        // Only on the home tab: a release never interrupts someone in the middle of an entry.
        val onHome =
            navController.currentBackStackEntryAsState().value?.destination?.hasRoute<Home>() ==
                true
        if (onHome && BuildConfig.SELF_UPDATE) {
          UpdatePrompt(onOpen = { navController.navigate(AppUpdate) { launchSingleTop = true } })
        }
      }
    }
  }
}

/**
 * «تحديث سداد» at app start, as Seal and Mihon do — but «لاحقاً» only silences it for a week, and
 * the settings row keeps the release in view until it is installed.
 */
@Composable
private fun UpdatePrompt(onOpen: () -> Unit) {
  val context = LocalContext.current
  val center = remember(context) { UpdateCenter.get(context.applicationContext) }
  val state by center.state.collectAsStateWithLifecycle()
  val manifest = state.manifest
  if (manifest == null || !state.prompts || state.phase != UpdateState.Phase.AVAILABLE) return
  AlertDialog(
      onDismissRequest = center::snooze,
      title = { Text(stringResource(R.string.updates_prompt_title)) },
      text = { Text(stringResource(R.string.updates_prompt_text, manifest.versionName)) },
      confirmButton = {
        TextButton(
            onClick = {
              center.dismissPrompt()
              onOpen()
            }
        ) {
          Text(stringResource(R.string.updates_prompt_open))
        }
      },
      dismissButton = {
        TextButton(onClick = center::snooze) {
          Text(stringResource(R.string.updates_later))
        }
      },
  )
}

/**
 * The bars and the padded content area every destination lives in. One stock top bar: a tab's
 * title, its actions and the bell on the four tabs, a title and back on the pushed pages listed in
 * [pushedTitle]. Edge-to-edge is on, so the Scaffold hands the system-bar and keyboard insets to
 * the content as padding; no screen handles them itself. The one snackbar host sits above the
 * bottom bar and the keyboard, and the screen transitions are set here once. `internal` so the
 * shell and inset tests can render real or stub destinations in the real shell.
 *
 * Width changes presentation only, never the back stack: from [RailWidth] a rail replaces the bar
 * and pages keep to [ReadableWidth]; from [ListDetailWidth] [listPane] stays beside People's pages.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SadadShell(
    navController: NavHostController,
    startDestination: Any,
    syncDot: SyncDot,
    listPane: (@Composable (NavBackStackEntry) -> Unit)? = null,
    destinations: NavGraphBuilder.() -> Unit,
) = BoxWithConstraints {
  val rail = maxWidth >= RailWidth
  val listDetail = listPane != null && maxWidth >= ListDetailWidth
  val entry = navController.currentBackStackEntryAsState().value
  val destination = entry?.destination
  val fromStore = navController.previousBackStackEntry?.destination?.hasRoute<Store>() == true
  val showNavigation =
      destination != null &&
          (!destination.isAny(AUTH_GATES) ||
              (fromStore && !destination.hasRoute<AwaitingApproval>()))
  // The People page under the one on screen, if any: a person opened from elsewhere has no list.
  val peopleEntry =
      remember(entry) { runCatching { navController.getBackStackEntry<People>() }.getOrNull() }
  val besideList = peopleEntry.takeIf {
    listDetail && destination.isAny(listOf(People::class, ContactDetail::class))
  }
  val storeName by rememberStoreName()
  val tabTitle =
      tabTitle(destination)?.let { res ->
        if (res == R.string.home_default_store) storeName.ifBlank { stringResource(res) }
        else stringResource(res)
      }
  val pushedTitle =
      // The contact's name heads its page, so its bar carries only back and the page's actions.
      if (destination.isAny(listOf(ContactDetail::class)))
          if (besideList != null) stringResource(R.string.people_title) else ""
      else
          pushedTitle(entry, navController.previousBackStackEntry != null)?.let {
            stringResource(it)
          }
  // Each page starts with the bar at rest, not tinted by the last page's scroll.
  val barState = remember(entry?.id) { TopAppBarState(-Float.MAX_VALUE, 0f, 0f) }
  val barScroll = TopAppBarDefaults.pinnedScrollBehavior(barState)
  val motion = MaterialTheme.motionScheme
  val snackbar = rememberAppSnackbar()
  val actions = remember { TopBarActionsHolder() }
  CompositionLocalProvider(
      LocalAppSnackbar provides snackbar,
      LocalTopBarActions provides actions,
      LocalListDetail provides listDetail,
  ) {
    PendingEntrySnackbar(snackbar.host)
    // One Scaffold and one NavHost at every width, so a resize never rebuilds a page. The rail is
    // the first child: the start side, the right in Arabic.
    Row(Modifier.sadadPageBackground()) {
      if (rail && showNavigation) SadadRail(navController, syncDot)
      Scaffold(
          modifier =
              Modifier.weight(1f)
                  .nestedScroll(barScroll.nestedScrollConnection)
                  // The rail already stands clear of the system's start edge.
                  .then(
                      if (rail && showNavigation)
                          Modifier.consumeWindowInsets(
                              NavigationRailDefaults.windowInsets.only(WindowInsetsSides.Start)
                          )
                      else Modifier
                  ),
          containerColor = Color.Transparent,
          contentColor = MaterialTheme.colorScheme.onBackground,
          topBar = {
            val title = tabTitle ?: pushedTitle
            if (title != null) {
              AppTopBar(
                  title = title,
                  onOpenNotifications = {
                    navController.navigate(Notifications) { launchSingleTop = true }
                  },
                  onBack =
                      if (tabTitle == null)
                          ({
                            // A Contact opened from a reminder is the first screen: back goes to
                            // People.
                            if (
                                !navController.navigateUp() &&
                                    destination.isAny(listOf(ContactDetail::class))
                            )
                                navController.navigateTab(People())
                          })
                      else null,
                  scrollBehavior = barScroll,
                  actions = { actions.content?.invoke(this) },
              )
            }
          },
          // The keyboard covers the bottom bar, so it hides while the keyboard is visible.
          bottomBar = {
            if (!rail && showNavigation && !WindowInsets.isImeVisible)
                SadadBottomBar(navController, syncDot)
          },
          snackbarHost = { AppSnackbarHost(snackbar.host) },
          // The keyboard hides the bottom bar, so the snackbar and the content clear the keyboard.
          contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.ime),
      ) { insets ->
        // Consumed, so a destination with its own Scaffold does not add the bar or keyboard
        // insets again; every destination clears the keyboard without handling it itself.
        Row(Modifier.padding(insets).consumeWindowInsets(insets)) {
          if (besideList != null)
              Box(Modifier.width(ListPaneWidth)) { listPane?.invoke(besideList) }
          Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier =
                    (if (rail) Modifier.widthIn(max = ReadableWidth) else Modifier).fillMaxSize(),
                // Fade through, like the tabs: the old page is gone before the pushed one fades in
                // with a
                // short slide from inline-end (the left in RTL), so the two never show through each
                // other. Back is the exact reverse, and predictive back scrubs it.
                enterTransition = {
                  if (isTabSwitch(pop = false))
                      fadeIn(tween(TAB_FADE_IN_MS, delayMillis = TAB_FADE_OUT_MS))
                  else
                      fadeIn(tween(PUSH_FADE_IN_MS, delayMillis = PUSH_FADE_OUT_MS)) +
                          slideIntoContainer(SlideDirection.Start, motion.fastSpatialSpec()) {
                            it / 10
                          }
                },
                exitTransition = {
                  if (isTabSwitch(pop = false)) fadeOut(tween(TAB_FADE_OUT_MS))
                  else fadeOut(tween(PUSH_FADE_OUT_MS))
                },
                popEnterTransition = {
                  if (isTabSwitch(pop = true))
                      fadeIn(tween(TAB_FADE_IN_MS, delayMillis = TAB_FADE_OUT_MS))
                  else fadeIn(tween(PUSH_FADE_IN_MS, delayMillis = PUSH_FADE_OUT_MS))
                },
                popExitTransition = {
                  if (isTabSwitch(pop = true)) fadeOut(tween(TAB_FADE_OUT_MS))
                  else
                      fadeOut(tween(PUSH_FADE_OUT_MS)) +
                          slideOutOfContainer(SlideDirection.End, motion.fastSpatialSpec()) {
                            it / 10
                          }
                },
                builder = destinations,
            )
          }
        }
      }
    }
  }
}

/**
 * Tabs are siblings: changing tab fades through (~150 ms), with no slide. Forward, only the tab bar
 * (navigateTab, or Home's people links) lands on a tab's own page, so any page to a tab root is a
 * tab switch. Back is a tab switch only between two roots, so back from a pushed page to its tab
 * still reverses the slide. shortcut: a tab whose saved subpage is restored (People back to a
 * contact) slides instead; tell them apart through navigateTab if that ever looks wrong.
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(pop: Boolean) =
    targetState.destination.isAny(TAB_ROOTS) && (!pop || initialState.destination.isAny(TAB_ROOTS))

private val TAB_ROOTS = listOf(Home::class, People::class, Activity::class, Store::class)

/** The page under a push only fades slightly; back brings it up from there. */
// Material fade through: the old page leaves in the first 90 ms of 300.
private const val PUSH_FADE_OUT_MS = 90
private const val PUSH_FADE_IN_MS = 210
private const val TAB_FADE_OUT_MS = 50
private const val TAB_FADE_IN_MS = 100

/** Entry gates hide navigation; account pages opened from Store remain inside the store flow. */
private val AUTH_GATES = listOf(Login::class, PasswordChange::class, AwaitingApproval::class)

/** The open store's name, as Home has always read it: the active account's saved name. */
@Composable
private fun rememberStoreName(): State<String> {
  val graph = LocalGraph.current
  return remember(graph) {
        if (graph == null) flowOf("")
        else
            combine(graph.current, graph.accounts.accounts) { scope, accounts ->
              accounts
                  .firstOrNull { it.storeUserId == scope?.account?.storeUserId }
                  ?.storeName
                  .orEmpty()
            }
      }
      .collectAsStateWithLifecycle("")
}

/** The title the bar shows on a tab's own page, beside the bell; null off the four tabs. */
private fun tabTitle(destination: NavDestination?): Int? =
    when {
      // Home carries the open store's name; this is its fallback before a name is saved.
      destination.isAny(listOf(Home::class)) -> R.string.home_default_store
      destination.isAny(listOf(People::class)) -> R.string.people_title
      destination.isAny(listOf(Activity::class)) -> R.string.title_history
      destination.isAny(listOf(Store::class)) -> R.string.nav_store
      else -> null
    }

/**
 * The title the bar shows, with back, on a pushed page; null on the entry gates. Login and the
 * password change have a bar only when opened from المتجر, with a page to go back to.
 */
private fun pushedTitle(entry: NavBackStackEntry?, hasPrevious: Boolean): Int? {
  val destination = entry?.destination
  return when {
    destination.isAny(listOf(ContactForm::class)) ->
        if (entry?.toRoute<ContactForm>()?.contactId != null) R.string.contactform_edit_title
        else R.string.contactform_add_title
    destination.isAny(listOf(ContactPicker::class)) -> R.string.contactform_pick_contacts
    destination.isAny(listOf(QuickAdd::class)) -> R.string.quickadd_title
    destination.isAny(listOf(PasswordChange::class)) && hasPrevious ->
        R.string.settings_change_password
    destination.isAny(listOf(Notifications::class)) -> R.string.reminders_title
    destination.isAny(listOf(Trash::class)) -> R.string.title_trash
    destination.isAny(listOf(Recovery::class)) -> R.string.title_recovery
    destination.isAny(listOf(AppUpdate::class)) -> R.string.updates_title
    destination.isAny(listOf(Login::class)) && hasPrevious -> R.string.login_add_store
    else -> null
  }
}

private fun NavDestination?.isAny(routes: List<KClass<*>>) =
    this != null && routes.any { route -> hierarchy.any { it.hasRoute(route) } }

private enum class Tab {
  HOME,
  PEOPLE,
  ACTIVITY,
  STORE,
}

/** The tab a destination belongs to. */
private fun activeTab(destination: NavDestination?): Tab? =
    when {
      // The bell's page belongs to no tab: lighting الرئيسية there says the owner is home.
      destination.isAny(listOf(QuickAdd::class, Notifications::class)) -> null
      destination.isAny(listOf(People::class, ContactDetail::class, ContactForm::class)) ->
          Tab.PEOPLE
      destination.isAny(listOf(Activity::class)) -> Tab.ACTIVITY
      destination.isAny(
          listOf(
              Store::class,
              Trash::class,
              Recovery::class,
              AppUpdate::class,
              Login::class,
              PasswordChange::class,
          )
      ) -> Tab.STORE
      else -> Tab.HOME
    }

/** «عرض الأمس». */
internal fun NavHostController.openYesterday() = visit(Activity(period = ROUTE_YESTERDAY))

/** One of Home's day rows: today's Movements of [kind] alone. */
internal fun NavHostController.openToday(kind: MovementKind) = visit(Activity(kind = kind.name))

/** Not navigateTab: a restored Statement entry keeps its old period and type. */
private fun NavHostController.visit(route: Activity) =
    navigate(route) {
      // Nothing is saved: a second tap in one transition would keep the first visit.
      popUpTo(graph.findStartDestination().id)
      launchSingleTop = true
    }

private val Activity.isVisit: Boolean
  get() = period != null || kind != null

/** Whether a visit from Home is open, alone or under a page opened from it. */
private fun NavHostController.holdsVisit(): Boolean =
    entryOrNull<Activity>()?.toRoute<Activity>()?.isVisit == true

private inline fun <reified T : Any> NavHostController.entryOrNull(): NavBackStackEntry? =
    try {
      getBackStackEntry<T>()
    } catch (_: IllegalArgumentException) {
      null // Not on the stack.
    }

/** Switching tabs restores their state; tapping the current section returns to its root. */
private fun NavHostController.navigateTab(destination: Any) {
  val target =
      when (destination) {
        Home -> Tab.HOME
        is People -> Tab.PEOPLE
        is Activity -> Tab.ACTIVITY
        Store -> Tab.STORE
        else -> null
      }
  // A visit from Home is its detour, not the tab's page: never kept, so the tab opens today.
  val visiting = holdsVisit()
  // Already on this tab's own page: nothing to do. Navigating again rebuilt the page under the tap.
  if (currentDestination?.hasRoute(destination::class) == true && !visiting) return
  val sameSection = activeTab(currentDestination) == target
  val adding = entryOrNull<QuickAdd>()
  if (adding != null) {
    // Kept on its own, not under the tab it was typed over, so «+» finds it from any page.
    // Navigation does not replace an older kept one, so it is cleared for a typed entry only.
    if (adding.savedStateHandle.get<Boolean>(QUICK_ADD_TYPED) != false) clearBackStack<QuickAdd>()
    popBackStack<QuickAdd>(inclusive = true, saveState = true)
  }
  navigate(destination) {
    popUpTo(graph.findStartDestination().id) { saveState = !sameSection && !visiting }
    launchSingleTop = true
    restoreState = !sameSection && destination != Home
  }
}

/** The bar's two top corners are rounded; the bottom stays flat on the screen edge. */
private val BottomBarShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** The four tabs' least row height, as the stock bar had. */
private val BottomBarHeight = 80.dp

/** The raised centre button: a 64 dp green circle whose top sits 16 dp above the bar. */
private val RecordSize = 64.dp
private val RecordLift = 16.dp

/**
 * الرئيسية · الأشخاص · «+» تسجيل · الحركات · المتجر, right to left (the Nav board). The bar has
 * rounded top corners and a flat bottom; the centre «+» is a raised green circle with no visible
 * text, spoken as [R.string.nav_record_description]. The four tabs are stock Expressive items.
 * المتجر carries the [syncDot] badge. `internal` so the shell tests can render it alone.
 */
@Composable
internal fun SadadBottomBar(navController: NavHostController, syncDot: SyncDot) {
  val active = activeTab(navController.currentBackStackEntryAsState().value?.destination)
  Box(Modifier.fillMaxWidth().testTag(ScreenTag.NAV_BAR)) {
    Surface(
        shape = BottomBarShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(top = RecordLift),
    ) {
      Row(
          modifier =
              Modifier.fillMaxWidth()
                  .windowInsetsPadding(WindowInsets.navigationBars)
                  // A minimum: at a large font a label is taller, and a fixed bar clips its icon.
                  .heightIn(min = BottomBarHeight)
                  .selectableGroup(),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        NavTab.entries.forEach { item ->
          // The centre slot: «+» is drawn above the bar, outside its rounded surface.
          if (item == NavTab.ACTIVITY) Spacer(Modifier.weight(1f))
          TabItem(item, item.tab == active, syncDot) { navController.navigateTab(item.route()) }
        }
      }
    }
    RecordItem(modifier = Modifier.align(Alignment.TopCenter), onClick = navController::record)
  }
}

/** The same tabs down the start side of a wide window, with «+» above them. */
@Composable
private fun SadadRail(navController: NavHostController, syncDot: SyncDot) {
  val active = activeTab(navController.currentBackStackEntryAsState().value?.destination)
  NavigationRail(
      modifier = Modifier.testTag(ScreenTag.NAV_RAIL),
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
      header = { RecordItem(onClick = navController::record) },
  ) {
    // A phone on its side is short: the tabs scroll rather than clip.
    Column(
        Modifier.verticalScroll(rememberScrollState()).selectableGroup(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      NavTab.entries.forEach { item ->
        val dot = item.dot(syncDot)
        val description = tabDescription(item.label, dot)
        NavigationRailItem(
            selected = item.tab == active,
            onClick = { navController.navigateTab(item.route()) },
            icon = { TabIcon(item, item.tab == active, dot) },
            label = { Text(stringResource(item.label)) },
            modifier = Modifier.semantics { contentDescription = description }.testTag(item.tag),
        )
      }
    }
  }
}

/** The four tabs in their order, for the bar and the rail alike. */
private enum class NavTab(
    val tab: Tab,
    val label: Int,
    val icon: Int,
    val selectedIcon: Int,
    val tag: String,
    val route: () -> Any,
) {
  HOME(
      Tab.HOME,
      R.string.nav_home,
      R.drawable.ic_home,
      R.drawable.ic_home_fill,
      ScreenTag.NAV_HOME,
      { Home },
  ),
  PEOPLE(
      Tab.PEOPLE,
      R.string.nav_people,
      R.drawable.ic_people,
      R.drawable.ic_people_fill,
      ScreenTag.NAV_PEOPLE,
      { People() },
  ),
  ACTIVITY(
      Tab.ACTIVITY,
      R.string.nav_activity,
      R.drawable.ic_activity,
      R.drawable.ic_activity_fill,
      ScreenTag.NAV_ACTIVITY,
      { Activity() },
  ),
  STORE(
      Tab.STORE,
      R.string.nav_store,
      R.drawable.ic_store,
      R.drawable.ic_store_fill,
      ScreenTag.NAV_STORE,
      { Store },
  );

  /** Only المتجر carries the sync badge. */
  fun dot(syncDot: SyncDot) = if (this == STORE) syncDot else SyncDot.NONE
}

private fun NavHostController.record() {
  val entry = currentBackStackEntry
  if (entry?.destination?.hasRoute<QuickAdd>() == true) {
    // Already adding an entry: the screen starts a new one, asking before typing is lost.
    entry.savedStateHandle[QUICK_ADD_RESTART] = true
  } else {
    // An entry left on a tab switch opens as it was.
    navigate(QuickAdd()) {
      launchSingleTop = true
      restoreState = true
    }
  }
}

@Composable
private fun RowScope.TabItem(
    item: NavTab,
    selected: Boolean,
    syncDot: SyncDot,
    onClick: () -> Unit,
) {
  val dot = item.dot(syncDot)
  val description = tabDescription(item.label, dot)
  NavigationBarItem(
      selected = selected,
      onClick = onClick,
      icon = { TabIcon(item, selected, dot) },
      label = { TabLabel(item.label) },
      modifier = Modifier.semantics { contentDescription = description }.testTag(item.tag),
  )
}

/** One line always: a word too wide for its tab (a large font) shrinks instead of breaking. */
@Composable
private fun TabLabel(label: Int) {
  Text(
      stringResource(label),
      modifier = Modifier.padding(horizontal = 2.dp),
      maxLines = 1,
      softWrap = false,
      autoSize =
          TextAutoSize.StepBased(
              minFontSize = 8.sp,
              maxFontSize = LocalTextStyle.current.fontSize,
          ),
  )
}

@Composable
private fun tabDescription(label: Int, syncDot: SyncDot): String =
    stringResource(
        when (syncDot) {
          SyncDot.NONE -> label
          SyncDot.PENDING -> R.string.nav_store_pending
          SyncDot.OFFLINE -> R.string.nav_store_offline
          SyncDot.STUCK -> R.string.nav_store_stuck
        }
    )

@Composable
private fun TabIcon(item: NavTab, selected: Boolean, syncDot: SyncDot) {
  BadgedBox(badge = { SyncBadge(syncDot) }) {
    Icon(painterResource(if (selected) item.selectedIcon else item.icon), null)
  }
}

/** Pending shows a clock, offline or stuck an alert mark: the state is never colour alone. */
@Composable
private fun SyncBadge(syncDot: SyncDot) {
  val brand = sadadBrand
  val (fill, ink, glyph, tag) =
      when (syncDot) {
        SyncDot.NONE -> return
        SyncDot.PENDING ->
            BadgeLook(
                brand.syncPending,
                Color.Black,
                R.drawable.ic_sync_pending,
                ScreenTag.SYNC_PENDING,
            )
        SyncDot.OFFLINE,
        SyncDot.STUCK ->
            BadgeLook(brand.syncOffline, Color.White, R.drawable.ic_alert, ScreenTag.SYNC_OFFLINE)
      }
  Badge(containerColor = fill, contentColor = ink, modifier = Modifier.testTag(tag)) {
    Icon(painterResource(glyph), null, modifier = Modifier.size(12.dp))
  }
}

private data class BadgeLook(val fill: Color, val ink: Color, val glyph: Int, val tag: String)

/**
 * «تسجيل»: the raised green «+» circle. It carries no visible text and is never selected; the same
 * look opens Quick Add and while it is open.
 */
@Composable
private fun RecordItem(modifier: Modifier = Modifier, onClick: () -> Unit) {
  val description = stringResource(R.string.nav_record_description)
  // An M3 FAB kept round (ticket 245): it sits in the bar's centre slot, not above the bar.
  FloatingActionButton(
      onClick = onClick,
      modifier =
          modifier
              .size(RecordSize)
              .semantics { contentDescription = description }
              .testTag(ScreenTag.NAV_RECORD),
      shape = CircleShape,
      // The dark green in both themes, to hold the light «+».
      containerColor =
          if (sadadBrand.isDark) MaterialTheme.colorScheme.inversePrimary
          else MaterialTheme.colorScheme.primary,
      contentColor =
          if (sadadBrand.isDark) MaterialTheme.colorScheme.inverseSurface
          else MaterialTheme.colorScheme.onPrimary,
  ) {
    Icon(painterResource(R.drawable.ic_record), null, Modifier.size(28.dp))
  }
}

/** The back-stack key the contacts picker stores its [PickedContact] result under. */
private const val PICKED = "pickedContact"

/** A tap in the list pane: that person replaces whoever was open, so one back closes the pane. */
private fun NavHostController.openBesideList(id: String) {
  val open = currentBackStackEntry?.takeIf { it.destination.hasRoute<ContactDetail>() }
  if (open?.toRoute<ContactDetail>()?.contactId == id) return
  navigate(ContactDetail(id)) { popUpTo<People>() }
}

/** The detail pane before anyone is chosen. */
@Composable
private fun NoPersonChosen() {
  Box(
      Modifier.fillMaxSize().padding(24.dp).testTag(ScreenTag.NO_PERSON),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        stringResource(R.string.people_choose_person),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** Whether the list stands beside the page. Read in the destination, never by the graph builder. */
private val LocalListDetail = staticCompositionLocalOf { false }

/** Material 3's medium and expanded window widths. */
private val RailWidth = 600.dp
private val ListDetailWidth = 840.dp
private val ListPaneWidth = 360.dp
private val ReadableWidth = 640.dp

/** «حفظ فقط» (and edit): the person's page replaces the form; back from it is the list again. */
internal fun NavHostController.openSavedContact(id: String) {
  navigate(ContactDetail(id)) {
    popUpTo<ContactForm> { inclusive = true }
    launchSingleTop = true
  }
}

/**
 * «حفظ وتسجيل دين»: QuickAdd opens for that person; the form leaves the stack, so back is People.
 */
internal fun NavHostController.openFirstDebtRecording(id: String) {
  navigate(QuickAdd(contactId = id)) {
    popUpTo<ContactForm> { inclusive = true }
    launchSingleTop = true
  }
}

/** The `Activity` route's period from Home's «عرض الأمس». */
private const val ROUTE_YESTERDAY = "yesterday"

/**
 * The Statement as Home asked for it: today with one type, or yesterday. Yesterday is a one-day
 * custom range, because the Statement names a [Period.Day] «اليوم» whatever its date.
 */
@Composable
private fun visitStatement(route: Activity): HistoryViewModel {
  val graph = requireGraph()
  return viewModel(
      factory =
          viewModelFactory {
            initializer {
              val today = LocalDate.now()
              val yesterday = today.minusDays(1)
              HistoryViewModel(
                  graph.statementSource(),
                  createSavedStateHandle(),
                  initialPeriod =
                      if (route.period == ROUTE_YESTERDAY) Period.Custom(yesterday, yesterday)
                      else Period.Day(today),
                  initialKind = route.kind?.let(MovementKind::valueOf),
              )
            }
          }
  )
}
