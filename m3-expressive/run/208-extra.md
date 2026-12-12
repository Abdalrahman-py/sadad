# Extra items for 208 (parent, from earlier tickets' reports)
Scope: ui/SadadApp.kt added to #378 by the parent.
1. Pushed screens that still draw their own header must use the shared stock top bar via `pushedTitle` in SadadApp.kt: ContactDetail, ContactForm, ContactPicker, QuickAdd, PasswordChange (opened from المتجر, today has no bar and no back). (202 notes; 220 notes.) ContactDetailScreen.kt and QuickAddScreen.kt are added to #378 so you can remove their in-screen headers.
2. HeroBox (ui/components/HeroBox.kt): optional label colour so the contact hero's balance word shows its role colour (error for عليه, tertiary for له); check contrast on primaryContainer. Wire the contact call site only if trivial; otherwise report.
3. Lock screen keypad: `SadadKeypad` in Blocks.kt is used only by the lock screen; its long-press parameters are dead code (221 notes). Remove the dead parameters.
4. EntrySign: the + now shows teal on a green circle (219 notes); give the circle a role pairing (tertiaryContainer/onTertiaryContainer).
Leave the final palette deletion to 223.
