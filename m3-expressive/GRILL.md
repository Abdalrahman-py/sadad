# M3 Expressive canvas prompt vs Sadad (grill started 2026-12-09)

Source: m3e-canvas export (generic greenfield prompt, placeholder "Title"/"Contact" text).

## Conflicts found
- Prompt is greenfield ("build complete app", "no dummy data", "signed release APK", "no device verify"); Sadad exists.
- Prompt outline == outlineVariant (#28332B / #D8E6DC): same collapse the 2026-11-21 audit rejected (outline >= 3:1, outlineVariant decorative).
- Prompt light primaryContainer #12512E dark green; current #B5E6D2 pale. Hero, FAB, list circles flip.
- Prompt error #B3261E vs brand debt #AB323A; owes/credit brand roles have no slot in prompt.
- Nav in sketch inconsistent across screens (4 vs 5 items, Search/Saved). Sadad nav: Home, People, +, Activity, Store (209 -> Analytics).
- Press-scale + pill buttons: owner said no press-scale, buttons 12dp (2026-11-21).
- Material Symbols Rounded: app uses own vector drawables (ic_home...), no icons lib.
- Menu (drawer) icon: Sadad has no drawer; 202 = one-row bar, title next to bell.
- Open tickets touching this: 202 #373 (claimed), 205 #376, 208 #378, 209 #379, 210 #380, 213 #385.


## Round 1 answers (2026-12-09)
- Q1: canvas was a test; use it only as design notes for Sadad. Owner calls current UI blended, boring; wants finance-app clarity, every element distinct.
- Q2: adopt high-contrast scheme direction from prompt.
- Q3: keep current nav, restyle Expressive.
- Q4: Home=hub hero box, Contacts=People (person_add FAB), History=Activity, Settings=Store.
- Q5: drop menu icon.
- Q6: stock Expressive shapes + motion, no custom press-scale.
- Q7: icons only from official libraries, nothing hand-drawn. Asked for library advice.
- Q8: rework tickets for Expressive after grill; owner runs to-spec then to-tickets then implements today.

## Facts
- material3 resolves 1.4.0 (BOM 2026.09.00). Expressive APIs (MaterialExpressiveTheme, MotionScheme.expressive) are experimental; need to confirm 1.4.0 vs 1.5 alpha.
- 43 app icons in res/drawable as ic_*.xml, origin unknown.
- Typography: system face, tnum on every style, 6 sizes. Prompt Roboto = system Latin face.
- Official icon set: Material Symbols (Google, google/material-design-icons). Material Icons (androidx material-icons-extended) frozen 2022.

## Round 2 answers (2026-12-09)
- Q9: icons = Material Symbols Rounded XML from Google, unchanged, fetched by script; replace all 43 ic_*; WhatsApp = official brand glyph.
- Q10: owner right, material3 1.5.0 is stable. BOM 2026.11.01 and 2026.12.00 both pin material3 1.5.0.
- Q11: عليه=error roles, له=tertiary teal roles, مسدد=onSurfaceVariant; sadadBrand money fields go.
- Q12: flat primaryContainer hero, no gradient; REMOVE month progress bar; month = plain box with this month's details; simpler, less clutter.
- Q13: segmented lists on People, Activity, Store, Home.
- Q14: stock M3 type scale, system face, tnum.
- Q15: replace docs/ui-theme.md fully; keep outline >= 3:1 separate from outlineVariant.
- Home today: OfflineBanner, HeroCard (owed + store owes + month panel with CollectionBar + %), FollowUpSection, EmptyStart.

## Round 3 answers (2026-12-09): all yes
- Q16 BOM 2026.12.00 first, own PR, green CI. Q17 Home: hero (owed displayMedium + store owes line), separate month card (month name, debts | collection+count, tap -> Activity month), follow-ups segmented.
- Q18 delete collectionPercent fully. Q19 offline banner secondaryContainer + cloud_off. Q20 no custom shadows. Q21 no Color(0x) outside theme schemes, CI grep.

## Round 4 answers (2026-12-09)
- Q22, Q24, Q26, Q27, Q28: no objection, taken as yes.
- Q23: KEEP ExportFab on Activity (keeps top bar clean); ticket 204 stays. Activity defaults to DAY (today), not Month (HistoryViewModel initialPeriod = Month today).
- Q29: no transition work now; maybe later for premium feel. Owner asked how back stack works (answered).
- Q30: yes.
- Q25: done step must go; one well-made snackbar. Ticket 203 (#374) already specifies this (blank entry, 8 s undo ring, app-scoped PendingEntries, ON_STOP commit).
- Back stack facts: single Navigation-Compose 2.10 NavHost inside SadadShell Scaffold; type-safe @Serializable routes (Routes.kt); tabs via navigateTab (popUpTo start, saveState/restoreState, launchSingleTop; Home never restored); pushed screens via navigate(); back = navigateUp(); QuickAdd/ContactForm replace themselves (popUpTo inclusive) when opening ContactDetail/Trash; no enter/exit transitions defined.

## Round 5 (2026-12-09)
- Owner: transitions IN scope now. Light and clean, nothing heavy. (Replaces Q36 "later".)
- Manifest enableOnBackInvokedCallback: 18:        android:enableOnBackInvokedCallback="true"
- Q31-Q35 asked, not yet answered.
- Q31-Q35: all yes.

## Round 6 (2026-12-09): all yes. Grill done.
- Q37 push/pop: fade + ~10% slide from inline-end (RTL: left), reverse on back, MotionScheme.expressive fast specs, set once on NavHost.
- Q38 tab switch: fade-through ~150 ms, no slide. Q39 predictive back scrubs NavHost pop transition, no custom code.
- Q40 in-screen: stock part motion only; no stagger, no count-up.
Next: owner runs to-spec, then to-tickets, then implements (target 2026-12-09).
