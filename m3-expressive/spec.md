# Spec: Material 3 Expressive redesign of the Android app

Status: ready-for-agent

Source of decisions: `.scratch/m3-expressive/GRILL.md`, from the owner's grill on 2026-12-09 (Q1 to Q40). Where this spec and GRILL.md disagree, GRILL.md wins. Fix the spec.

Vocabulary: **Contact**, **Debt**, **Payment**, **Credit**, **Store** and **Outbox** are used as defined in GLOSSARY.md. The bottom-bar tab «الحركات» shows the **Statement** (GLOSSARY.md), one **Movement** per row. It is not the glossary's **Activity**, the change-event feed. A saved Quick Add entry inside its undo window is a **Pending entry**. Balance words are «عليه» (the contact owes the store), «له» (the store owes the contact) and «مسدد» (settled).

## Problem Statement

The store owner finds the app's look blended and dull. Surfaces, cards and containers are close shades of the same green, so nothing stands apart. A money app should be read at a glance: who owes what, and what happened today. The Home hero has a gradient, a shadow, an inner panel and a progress bar, and that much clutter hides the two numbers that matter. Recording a debt ends on a full "done" screen. That screen slows the owner down when five customers wait in a queue. Icons are a mix of hand-made vectors. Colours are hard-coded across screens, so every change is risky and agents keep adding more of them. Screens switch with no motion, which feels abrupt rather than finished.

## Solution

The app moves to Material 3 Expressive (material3 1.5.0) with a high-contrast green colour scheme. Every part is clearly distinct from the parts around it. Stock Expressive components and shapes replace custom ones. Every colour is a role of the scheme, and money colours are fixed roles: «عليه» red, «له» teal, «مسدد» neutral. Icons are Google's official Material Symbols Rounded, unchanged. Home becomes a flat hero box with the total, a simple month card, and the follow-up list. Lists across the app use the Expressive segmented style. After saving in Quick Add, a single well-made snackbar with Undo replaces the done screen. Screens enter and leave with a light, clean transition, and the back gesture previews the reverse.

## User Stories

### Theme and colour
1. As a store owner, I want every card, list and bar to stand out from the page behind it, so that I never have to guess where one part ends.
2. As a store owner, I want the app to follow my phone's light or dark setting, so that it matches the rest of my phone.
3. As a store owner, I want amounts a contact owes me («عليه») always shown in the same red, so that I spot debts instantly.
4. As a store owner, I want amounts I owe a contact («له») always shown in the same teal, so that I never mistake them for debts.
5. As a store owner, I want settled balances («مسدد») shown in a calm neutral colour, so that they do not compete with open balances.
6. As a store owner, I want warnings such as the offline banner never to use money colours, so that a warning never looks like a balance.
7. As a store owner with weaker eyesight, I want every text and icon to keep strong contrast with its background in both themes, so that I can read the app in a bright shop.
8. As a store owner, I want field borders and switch outlines to stay visible on every surface, so that I can see where to type.
9. As a developer or agent, I want colour hex values to appear in one place only, so that a theme change cannot miss a screen.

### Shape, type, icons
10. As a store owner, I want buttons, cards and dialogs to have the modern rounded Expressive shapes, so that the app feels current and premium.
11. As a store owner, I want amounts in tabular digits, so that columns of numbers line up.
12. As a store owner, I want the large balance shown in a big display size, so that it reads like a banking app.
13. As a store owner, I want every icon to be a professional, consistent icon from one family, so that the app looks polished.
14. As a store owner, I want the selected bottom-bar tab to show a filled icon and the others outlined, so that I know where I am.
15. As a developer or agent, I want to add an icon by name from Google's official set with one command, so that nobody draws or edits icon paths.
16. As a store owner, I want the WhatsApp button to show the real WhatsApp mark, so that I recognise it.

### Shell
17. As a store owner, I want the same five bottom-bar destinations as today (الرئيسية · الأشخاص · «+» تسجيل · الحركات · المتجر), so that my habits still work.
18. As a store owner, I want the centre «+» to look like a normal bar item that opens Quick Add, so that recording is one tap from anywhere.
19. As a store owner, I want one simple top bar on every screen, with the title, the bell on tab screens and back on pushed screens, so that every screen works the same way.
20. As a store owner, I want the top bar to tint slightly when content scrolls under it, so that I can see the edge.
21. As a store owner, I want the sync state badge on المتجر kept, so that I still know when entries wait to sync.

### Motion
22. As a store owner, I want a pushed screen to enter with a short fade and small slide from the reading side, so that navigation feels smooth but not slow.
23. As a store owner, I want back to play the same motion in reverse, so that I feel where I return to.
24. As a store owner, I want the back gesture to preview the previous screen while my finger moves, so that I can cancel a back halfway.
25. As a store owner, I want switching tabs to cross-fade with no slide, so that tabs feel like siblings.
26. As a store owner who turns off animations in system settings, I want the app to respect that, so that nothing moves.
27. As a store owner, I want buttons and FABs to give stock Expressive feedback when I press them, so that taps feel answered without gimmicks.

### Home
28. As a store owner, I want Home to open with one flat hero box showing the total customers owe me in large digits, so that I see my main number first.
29. As a store owner, I want the amount I owe others on one line under the total, so that I see both directions.
30. As a store owner, I want a separate month card with this month's name, debts recorded this month, and payments collected this month with their count, so that I know how the month is going.
31. As a store owner, I want no progress bar or percentage on Home, so that the screen is calm.
32. As a store owner, I want to tap the month card and see this month's movements in الحركات, so that I can check the details.
33. As a store owner, I want the follow-up list on Home as a segmented list, so that it matches the rest of the app.
34. As a store owner, I want the offline banner to be neutral with a cloud icon, so that I understand it is about the connection.
35. As a new store owner with no entries, I want a clear empty start on Home, so that I know how to record my first debt.
36. As a store owner, I want a stock Expressive loading indicator while Home loads, so that waiting looks deliberate.

### People
37. As a store owner, I want a rounded search bar at the top of People with a filter button at its end, so that I find a contact fast.
38. As a store owner, I want an active filter shown as a chip I can clear, so that I know the list is filtered.
39. As a store owner, I want each contact row to show initials in a circle, the name, the last movement date and the balance in its money colour, so that I scan who owes what.
40. As a store owner, I want suppliers marked with a small stock badge, so that I tell them from customers.
41. As a store owner, I want contacts in a segmented list, so that rows are distinct yet grouped.
42. As a store owner, I want an «إضافة شخص» FAB that shrinks to its icon when I scroll, so that it never hides rows.
43. As a store owner, I want a clear "no results" state when search finds nothing, so that I know the search worked.

### الحركات tab (History screen)
44. As a store owner, I want الحركات to open on today's movements, so that I see the day's work first.
45. As a store owner, I want my chosen period kept while I switch tabs, so that I do not lose my place.
46. As a store owner, I want الحركات back on today after the app restarts, so that each day starts fresh.
47. As a store owner, I want movements grouped under day headers, each day a segmented group, so that I read the day as a block.
48. As a store owner, I want the period presets (day, month, year, all) and a custom range kept, so that I can still look further back.
49. As a store owner, I want the export FAB kept on this screen, so that the top bar stays clean and export is easy to find.
50. As a store owner, I want a movement row to open its contact, so that I can act on it.

### Contact detail
51. As a store owner, I want a contact's balance in the same flat hero box as Home, with «عليه / له / مسدد», so that the balance is the first thing I see.
52. As a store owner, I want «دين» and «دفعة» as one connected Expressive button group, with «دين» filled and «دفعة» tonal, so that the main actions are obvious.
53. As a store owner, I want call, WhatsApp and share as stock tonal icon buttons, so that they look consistent.
54. As a store owner, I want the timeline grouped by month with segmented groups, so that history is easy to scan.
55. As a store owner, I want the overflow menu as a stock dropdown menu, so that it behaves like other apps.
56. As a store owner, I want deleting a movement to ask for confirmation with a red confirm button, then offer Undo, so that I never lose an entry by mistake.

### Quick Add
57. As a store owner, I want debt or payment chosen with a connected toggle button group, so that the mode is always clear.
58. As a store owner, I want quick chips as stock filter chips, so that they look like the rest of the app.
59. As a store owner, I want a keypad of pill-shaped tonal keys with a backspace icon, so that entry is fast and familiar.
60. As a store owner recording a queue of customers from «+», I want save to open a new blank entry at once, so that I can record the next customer without waiting.
61. As a store owner, I want a snackbar after save that names the amount, the contact and what was recorded, with «تراجع», so that I know it worked and can undo.
62. As a store owner, I want a small countdown ring on that snackbar, so that I know how long Undo stays available.
63. As a store owner, I want Undo to cancel the entry so that nothing ever reaches the outbox, so that an undone entry never syncs.
64. As a store owner, I want a second save inside the first one's undo window to commit the first at once and show the second's snackbar, so that only one snackbar shows and nothing is lost.
65. As a store owner, I want pending entries committed when the app goes to the background, so that closing the app never loses an entry.
66. As a store owner using TalkBack, I want the snackbar announced and its window longer, so that I can still reach Undo.
67. As a store owner recording from a contact's «دين / دفعة», I want to return to that contact after save with the snackbar there, so that I see the new balance at once.
68. As a store owner, I want the unusual-amount warning still shown before save, so that typos are caught.
69. As a store owner, I want the snackbar above the bottom bar and the keyboard, so that it never hides behind them.

### المتجر (Store screen)
70. As a store owner, I want المتجر settings in segmented groups of stock list items with switches and chevrons, so that settings are tidy.
71. As a store owner, I want the theme choice (system, light, dark) as a connected toggle button group, so that I can change it in one tap.
72. As a store owner, I want no search bar on المتجر, so that the short list stays simple.

### Dialogs and feedback
73. As a store owner, I want every dialog to be a stock rounded dialog, so that they look consistent.
74. As a store owner, I want one snackbar host for the whole app, so that messages appear in one place.

## Implementation Decisions

### Order of work
1. **Compose BOM bump, alone.** Move the Compose BOM from 2026.09.00 to 2026.12.00. That pins material3 1.5.0 stable; other Compose libraries move with it. One small change, green CI, no visual work. Opt in to the experimental Expressive API only at call sites that still need it.
2. **Theme foundation.** Colour schemes, shapes, type scale, motion scheme, money roles, icon import, NavHost transitions, CI style rules, and the rewritten theme doc.
3. **Screens.** Shell (bars, snackbar host), Home, People, الحركات, Contact detail, Quick Add, المتجر, then the remaining screens. These fold into the existing tickets 202, 205, 208 and 210, plus 203 for the Quick Add snackbar and 204 for the export FAB. to-tickets rewrites those bodies for Expressive.

### Theme module
- The app theme wraps `MaterialExpressiveTheme` with a light and a dark `ColorScheme`, chosen by the system setting or by the owner's theme preference. There is no dynamic (wallpaper) colour.
- Colour roles use the high-contrast green values from the canvas prompt (in GRILL.md and the prompt text), with these changes:
  - `outlineVariant` is lighter than `outline` in both themes, for dividers only. `outline` stays at least 3:1 against every surface role.
  - Money colours are roles: «عليه» = `error` / `errorContainer`, «له» = `tertiary` / `tertiaryContainer` (teal), «مسدد» = `onSurfaceVariant`. Set `tertiary` and the dark `tertiaryContainer` so these pairs pass contrast; the prompt gives only the containers.
  - Every `on*` pair is at least 4.5:1.
- **Forced consequences** of these values:
  - Light `primaryContainer` is now dark green (#12512E) with white text, so the hero box, tonal FAB and avatar circles turn dark in light mode.
  - Dark `primaryContainer` is light green with black text.
  - `onSurface` is pure black in light mode.
  - Credit moves from amber to teal everywhere.
- `SadadPalette`, `sadadPalette` and the money and hero fields of the brand object are deleted. Any brand value left must be one with no Material slot (sync-dot colours, logo) and lives only in the theme module.
- Shapes are stock Expressive defaults: pill buttons, 20dp cards, 28dp dialogs, 16dp FAB. The old 12dp override is removed.
- Typography is the stock M3 type scale in the system face (Roboto for Latin, Noto for Arabic). `tnum` is set on every style. The old six-size custom scale is removed. Large money figures use `displayMedium`.
- Motion uses `MotionScheme.expressive()`.
- The theme doc is rewritten fully for the new roles. The old ticket-201 role table goes.

### Icons
- Every icon is a Material Symbols Rounded Android vector, downloaded from Google's official source and committed unchanged. Selected tabs use the fill-1 file, the others use fill-0.
- A small repo script fetches an icon by name and fill. Agent instructions gain a rule: icons only through that script, never edit path data, never draw an icon.
- All current hand-made `ic_*` icons are replaced. The WhatsApp icon is the official WhatsApp brand glyph, unchanged. The launcher icon and the logo are out of this rule.

### Shell
- One stock small `TopAppBar` for all screens: 64dp, `titleLarge`, tint to `surfaceContainer` on scroll. Bell trailing on tab roots, back leading on pushed screens. No menu icon, no flexible or large bars.
- Stock `NavigationBar` with the same five destinations. The centre «+» is a stock `NavigationBarItem` («تسجيل», filled `add_circle`) that opens Quick Add. The indicator is `secondaryContainer`. The sync badge stays on المتجر.
- One app-wide snackbar host in the shell scaffold (from 202).
- Navigation transitions are set once on the `NavHost`:
  - Push: fade in plus a slide of about 10% of the width from inline-end (from the left in RTL). The old screen fades out slightly.
  - Pop: exact reverse.
  - Specs come from the expressive motion scheme's fast spatial and effects specs, about 250 to 300 ms, with little or no bounce.
  - Tab switches: fade-through of about 150 ms, no slide.
  - Predictive back scrubs the pop transition. The manifest already enables it, and no custom back code is added.
- No custom press-scale, no custom list stagger, no number count-up. Only stock component motion.

### Lists
- One shared segmented-list treatment for People, الحركات, Contact detail timeline, Home follow-ups and المتجر:
  - stock `ListItem` on `surfaceContainerLow`
  - 3dp gaps; 28dp outer corners and 8dp inner corners by position
  - leading 40dp `primaryContainer` circle (initials or icon)
  - headline `bodyLarge`, supporting `bodyMedium` in `onSurfaceVariant`
  - trailing amount in its money role
- Use the library's segmented shapes if material3 1.5.0 provides them. Otherwise apply shapes by position to stock `ListItem`. Nothing is custom-drawn.

### Home
- Layout, top to bottom: offline banner (only when offline), hero box, month card, follow-up list. The empty start replaces the hero, month card and list when the store has no entries.
- Hero box: flat `primaryContainer`, 28dp corners, no gradient, no shadow. Label for what customers owe, the total in `displayMedium`, then one line with what the store owes.
- Month card: `surfaceContainer`, 20dp corners. Title = this month's Arabic name. One row with two figures: month debts, and month collection with the payment count. A trailing chevron. The whole card is tappable and opens الحركات with this month selected.
- The collection percentage is deleted from the Home state, its string and its bar. The custom soft shadow and the hard-coded hero colours are deleted.
- Offline banner: `secondaryContainer` with a `cloud_off` icon.
- Loading: stock Expressive `LoadingIndicator`.

### People
- Stock `SearchBar` (56dp, `surfaceContainerHigh`, leading search, trailing `filter_alt` button). The active filter is a stock `InputChip` with clear.
- Rows: segmented list with initials, name, last movement date and money-coloured balance. Suppliers carry a stock badge.
- Extended tonal FAB «إضافة شخص» with `person_add`. It collapses to the icon on scroll.

### الحركات tab
- The route gains an optional period argument. The bottom-bar tab passes none, which means today (Day preset). The Home month card passes this month.
- The chosen period survives tab switches through existing back-stack state restore. A cold start opens on today.
- Day headers in `titleSmall`; each day is one segmented group.
- The export FAB stays.

### Contact detail
- Balance hero matches Home's hero, with «عليه / له / مسدد».
- «دين» (filled) and «دفعة» (tonal) in a stock Expressive `ButtonGroup`.
- Call, WhatsApp and share become stock `FilledTonalIconButton`s. The overflow is a stock `DropdownMenu`.
- Timeline: month headers, segmented groups.
- Delete: stock confirm dialog with an `error` confirm button, then a stock snackbar with Undo.

### Quick Add
- It stays a full-screen route.
- Debt or payment mode becomes a stock connected `ToggleButton` group. Chips become stock `FilterChip`s. Keypad keys are stock `FilledTonalButton`s (pill), and delete uses the `backspace` Symbol.
- The done step, its tags and its strings are deleted. Ticket 203's decisions apply unchanged:
  - An app-scoped pending-entries holder owns the 8-second undo timer and the commit, so it survives the screen.
  - Nothing reaches the outbox before the window ends; Undo means no append, ever.
  - A new save commits the previous pending entry at once.
  - Background (`ON_STOP`) or a trim request commits every pending entry.
  - With TalkBack, the window is longer (the platform's recommended timeout) and the text is announced.
  - Undo of a new contact's first debt behaves as today.
  - The unusual-amount dialog still comes before save.
- After save:
  - Opened from «+» (no contact): a new blank entry with the contact step and search focused.
  - Opened from a contact's «دين / دفعة»: go back to that contact, with the snackbar shown there.
- Snackbar: stock `Snackbar` in the shared host. The text names the amount, the contact and the verb (the existing save sentence), with a «تراجع» action and a thin determinate stock progress ring for the countdown. It sits above the bottom bar and the keyboard.

### المتجر
- No search bar. Sections are segmented groups of stock `ListItem`s with `Switch` or a chevron.
- The theme choice is a connected `ToggleButton` group: system, light, dark.

### Dialogs
- The existing confirm dialog wraps the stock `AlertDialog` (28dp). Destructive confirms use `error` colours.

### Rules enforced in CI
- No colour literal outside the theme module's colour schemes.
- No hand-made shadow helper.
- Every drawable named `ic_*` is listed in the icon script's manifest, so it comes from the official set.

## Testing Decisions

- A good test checks behaviour that someone outside the module can see: role values and contrast ratios, what a screen shows for a given state (by test tag and text), where navigation goes, and what reaches the outbox. It never checks private composables, modifier chains or animation frames.
- Seams, all existing; no new seam:
  1. **Theme roles test** (pure JVM, prior art: the current theme roles test). Pin the new light and dark role values. Check `outline` at least 3:1 on every surface, every `on*` pair at least 4.5:1, distinct ordered surface containers, and distinct money roles. Replaces the old 201 pins.
  2. **Style scan test** (source scan, prior art: the current style scan test). Add rules: no `Color(0x` outside the theme module, no soft-shadow helper, every `ic_*` drawable present in the icon manifest.
  3. **Screen content tests** (Robolectric Compose, prior art: the Home, People, History, Contact detail and Settings screen tests). Home shows the hero total, the store-owes line and the month card with debts, collection and count, and no percentage. Tapping the month card calls open-الحركات with the month. Offline banner and empty start. People keeps search, filter chip, rows and FAB. Contact detail keeps the button group actions and confirm-before-delete. المتجر has the theme toggle and no search.
  4. **ViewModel tests** (prior art: the Home, History and Quick Add ViewModel tests). History starts on Day with no argument and on Month with the month argument. Home state has no percentage. Quick Add uses ticket 203's test list: save gives a blank entry plus one pending and an empty outbox; window end gives one append; undo gives no append; save inside a window commits the first; `ON_STOP` commits.
  5. **Navigation test** (prior art: the current navigation test). Save from «+» stays on Quick Add with a blank entry. Save from a contact returns to that contact. The month card opens الحركات with Month. Tab switches keep the الحركات period.
- Transitions and the Expressive look are not unit-tested. They are checked once on a device after the screen tickets land: screenshots in light and dark, plus predictive back in RTL.
- Heavy suites run in CI. Locally, run single test classes only.

## Out of Scope

- New features beyond the redesign: analytics tab (209), onboarding (211), navigation rail and list-detail (213), kept-alive tabs (182 to 188).
- Dynamic (wallpaper) colour.
- Flexible, medium or large top bars, and the navigation drawer.
- Custom press-scale, list stagger, number count-up and shared-element transitions.
- Launcher icon and logo redesign.
- The admin web dashboard.
- Server, ledger, Room schema and sync changes. The pending-entries holder only changes when the device writes to the outbox, not what it writes.
- The canvas prompt's greenfield parts: placeholder names, sample-data rules, "no device check", and a local one-shot signed APK. Release builds still go through the release workflow.

## Further Notes

- The canvas prompt (m3e-canvas export) gave visual direction only. The owner decided every product behaviour in the grill.
- These decisions replace the 2026-11-21 audit choices of 12dp buttons, no press feedback, and a custom stock-20sp title. The audit's rule that `outline` is at least 3:1 and separate from `outlineVariant` is kept.
- Still to verify while implementing:
  - which Expressive APIs still need opt-in in material3 1.5.0
  - whether material3 1.5.0 ships segmented list shapes
  - the Arabic month-name format on the month card
  - how predictive back looks with the RTL slide
- Ticket 202 is assigned to the owner. 203, 204, 205, 208 and 210 are open and blocked. to-tickets rewrites them and adds the BOM ticket and the theme ticket ahead of them.
