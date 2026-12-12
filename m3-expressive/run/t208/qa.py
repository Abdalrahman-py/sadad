import re
f="/home/jade/sadad-t208/app/src/main/kotlin/com/sadad/app/feature/quickadd/QuickAddScreen.kt"; s=open(f).read()
R=[
("          containerColor = p.card,\n",""),
("      QuickAddStep.PICKER -> PickerStep(state, viewModel, onClose)","      QuickAddStep.PICKER -> PickerStep(state, viewModel)"),
('''private fun PickerStep(
    state: QuickAddState,
    model: QuickAddViewModel,
    onClose: () -> Unit,
) {''','''private fun PickerStep(state: QuickAddState, model: QuickAddViewModel) {'''),
('''    Row(
        Modifier.fillMaxWidth().height(60.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      RoundIconButton(description = stringResource(R.string.quickadd_close), onClick = onClose) {
        XGlyph(p.text)
      }
      Text(
          stringResource(R.string.quickadd_picker_title),
          style = MaterialTheme.typography.titleLarge,
          color = p.text,
      )
      Spacer(Modifier.width(44.dp))
    }

''','''    // Close and the flow's title are the shell's bar.
    Text(
        stringResource(R.string.quickadd_picker_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 8.dp),
    )
'''),
('''  Surface(
      color = p.card,
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(2.dp, if (p.isDark) p.accent else p.primary),''','''  Surface(
      color = scheme.surfaceContainerHigh,
      shape = CircleShape,'''),
("      SearchGlyph(p.muted)","      Icon(painterResource(R.drawable.ic_search), null, tint = scheme.onSurfaceVariant)"),
("          XGlyph(p.muted, size = 18)","          Icon(\n              painterResource(R.drawable.ic_close),\n              null,\n              tint = scheme.onSurfaceVariant,\n              modifier = Modifier.size(20.dp),\n          )"),
("          cursorBrush = SolidColor(p.primary),","          cursorBrush = SolidColor(scheme.primary),"),
('''  val link = if (p.isDark) p.accent else p.primary
  Surface(''','''  val link = scheme.primary
  Surface('''),
("        PlusGlyph(link)","        Icon(painterResource(R.drawable.ic_person_add), null, tint = link)"),
("        BackGlyph(p.text)","        Icon(painterResource(R.drawable.ic_back), null)"),
('''                color =
                    when (balance.tone) {
                      BalanceTone.OWES -> p.owes
                      BalanceTone.CREDIT -> p.credit
                      BalanceTone.SETTLED -> p.muted
                    },''','''                color = toneColor(balance.tone),'''),
("          color = if (over) p.creditSoft else Color.Transparent,","          color = if (over) scheme.tertiaryContainer else Color.Transparent,"),
("            color = if (over) p.credit else p.muted,","            color = if (over) scheme.onTertiaryContainer else scheme.onSurfaceVariant,"),
('''          fontSize = 13.sp,
          color = p.credit,''','''          fontSize = 13.sp,
          color = scheme.error,'''),
('''/**
 * The board's save button: `--owesBtn` for a debt, `--primary` for a payment, `--soft` when idle.
 */
@Composable
private fun SaveButton(text: String, payment: Boolean, enabled: Boolean, onClick: () -> Unit) {
  val p = sadadPalette
  val scheme = MaterialTheme.colorScheme
  val fill =
      when {
        !enabled -> p.soft
        payment -> scheme.primary
        else -> scheme.error
      }
  val ink =
      when {
        !enabled -> p.muted
        payment -> scheme.onPrimary
        else -> scheme.onError
      }
  Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(12.dp),
      color = fill,
      contentColor = ink,
      modifier =
          Modifier.fillMaxWidth().height(56.dp).testTag(QuickAddTags.SAVE).semantics {
            role = Role.Button
          },
  ) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text(text, style = MaterialTheme.typography.titleMedium, color = ink)
    }
  }
}''','''/** The stock save button: `error` for a debt, `primary` for a payment. */
@Composable
private fun SaveButton(text: String, payment: Boolean, enabled: Boolean, onClick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Button(
      onClick = onClick,
      enabled = enabled,
      shapes = ButtonDefaults.shapes(),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = if (payment) scheme.primary else scheme.error,
              contentColor = if (payment) scheme.onPrimary else scheme.onError,
          ),
      modifier = Modifier.fillMaxWidth().height(56.dp).testTag(QuickAddTags.SAVE),
  ) {
    Text(text, style = MaterialTheme.typography.titleMedium)
  }
}'''),
('''  val p = sadadPalette
  val shape = if (supplier) RoundedCornerShape(12.dp) else CircleShape
  Box(Modifier.size(40.dp).clip(shape).background(p.soft), contentAlignment = Alignment.Center) {
    Text(
        initials,
        color = if (p.isDark) p.accent else p.primary,''','''  val scheme = MaterialTheme.colorScheme
  val shape = if (supplier) RoundedCornerShape(12.dp) else CircleShape
  Box(
      Modifier.size(40.dp).clip(shape).background(scheme.primaryContainer),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        initials,
        color = scheme.onPrimaryContainer,'''),
]
for a,b in R:
    assert a in s, a[:80]; s=s.replace(a,b)
s=s.replace("  val p = sadadPalette\n","  val scheme = MaterialTheme.colorScheme\n")
for a,b in [("p.text","scheme.onSurface"),("p.muted","scheme.onSurfaceVariant"),("p.card","scheme.surfaceContainerLowest"),("p.line","scheme.outlineVariant"),("p.soft","scheme.surfaceContainerHighest"),("p.surface","scheme.surfaceVariant"),("p.creditSoft","scheme.surfaceContainerHighest")]:
    s=re.sub(r"(?<![\w.])"+re.escape(a)+r"\b", b, s)
open(f,'w').write(s)
