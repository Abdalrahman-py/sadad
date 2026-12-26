package com.sadad.app.feature.quickadd

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sadad.app.R
import com.sadad.app.data.db.ContactSummaryEntity
import com.sadad.app.data.ledger.Refusal
import com.sadad.app.data.ledger.toContactView
import com.sadad.app.data.ledger.traced
import com.sadad.app.feature.contactform.ContactFormState
import com.sadad.app.feature.contactpicker.ContactNumberRow
import com.sadad.app.feature.contactpicker.ContactPickerRows
import com.sadad.app.feature.contactpicker.ContactRow
import com.sadad.app.feature.contactpicker.DeviceContact
import com.sadad.app.feature.contactpicker.NumberStatus
import com.sadad.app.feature.contactpicker.SadadPeople
import com.sadad.app.ui.components.balanceWord
import com.sadad.app.ui.components.formatAmount
import com.sadad.app.ui.components.isolated
import com.sadad.app.ui.components.parseCents
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.ContactKind
import com.sadad.ledger.ContactView
import com.sadad.ledger.CreditAllocation
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.LedgerView
import com.sadad.ledger.PaymentAllocation
import com.sadad.ledger.PaymentMethod
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the one recording flow stands. */
enum class QuickAddStep {
  PICKER,
  /** A person who is not in Sadad yet: name, phone, code and kind, then the amount. */
  NEW_PERSON,
  AMOUNT,
}

data class QuickAddState(
    val step: QuickAddStep = QuickAddStep.PICKER,
    val loaded: Boolean = false,
    /** A restored draft that may already be saved: nothing is saved until the store answers. */
    val unchecked: Boolean = false,
    /** What became of an earlier save of the draft, said where [error] is. */
    @StringRes val notice: Int? = null,
    /** A save is being written, so this entry is no longer a draft to keep. */
    val saving: Boolean = false,
    /** The device is not approved, so it may not write. A lapsed offline lease never blocks. */
    val blocked: Boolean = false,
    /** The installation may not register payments, so payment mode is not offered at all. */
    val restricted: Boolean = false,
    val query: String = "",
    /** The picker's rows: everyone when the query is empty, the matches otherwise. */
    val people: List<QuickAddPerson> = emptyList(),
    /** The person just saved in this flow: first in the picker, tagged «الآن». */
    val recentId: String? = null,
    val selected: QuickAddPerson? = null,
    /** True when the amount being entered is a payment; false for a debt. */
    val payment: Boolean = false,
    val amount: String = "",
    /** The amounts the «+» key has already added up; [amount] is the one being typed. */
    val terms: List<String> = emptyList(),
    val method: PaymentMethod = PaymentMethod.CASH,
    /** `yyyy-MM-dd`, exactly as the wire carries it. */
    val dueDate: String? = null,
    val note: String = "",
    /** «بدون بيان» was chosen: an empty note is deliberate, so a Debt may be saved without one. */
    val noNote: Boolean = false,
    /** An unusually large amount waiting for «المبلغ صحيح، احفظ»; nothing is queued yet. */
    val anomaly: Cents? = null,
    /** The selected Contact's open Debts: a payment above this is refused inline. */
    val overBalance: Cents = Cents.ZERO,
    val error: String? = null,
    val busy: Boolean = false,
    /** Opened for a Contact and still on that first entry: the bar's back returns to them. */
    val fromContact: Boolean = false,
    /** The new person's fields; kept through the amount step, saved with the debt as one batch. */
    val newPerson: ContactFormState? = null,
    /** A picked number belongs to someone in the archive: the screen leaves for the trash. */
    val openTrash: Boolean = false,
    /** The bottom bar's «+» would drop what is typed: «تجاهل المدخل الحالي؟» is open. */
    val restartAsk: Boolean = false,
) {
  /** The saved person the entry is about. */
  val personName: String
    get() = selected?.name.orEmpty()

  /** What the entry adds up to: every added amount plus the one being typed. */
  val total: Cents
    get() =
        (terms + amount).fold(Cents.ZERO) { sum, text -> sum + (parseCents(text) ?: Cents.ZERO) }

  /** The whole entry as typed, to tell an edit from a repeat tap on save. */
  val entry: String
    get() = (terms + amount).joinToString("+")

  /**
   * A typed amount, running total, note, due date or new person's name or phone: what a blank entry
   * would lose.
   */
  val typed: Boolean
    get() =
        !saving &&
            (amount.isNotEmpty() ||
                terms.isNotEmpty() ||
                note.isNotBlank() ||
                noNote ||
                dueDate != null ||
                newPerson?.let { it.name.isNotBlank() || it.phone.isNotBlank() } == true)

  /**
   * Whether the amount on screen may be saved: a positive amount, a Debt with a note or a
   * deliberate «بدون بيان», and a supplier payment within the debt. A customer's payment above what
   * is open becomes credit instead of being refused; a Payment's note stays optional.
   */
  val canSave: Boolean
    get() {
      val value = total
      if (value <= Cents.ZERO) return false
      // Until the store is read, a restored entry may be one it already has.
      if (!loaded || unchecked || blocked) return false
      if (!payment && note.isBlank() && !noNote) return false
      if (payment && value > overBalance && selected?.kind != ContactKind.CUSTOMER) return false
      return true
    }
}

/**
 * The one flow that records anything: pick a saved person, type the amount, save with a sentence
 * that states what will be recorded. The save holds the commands in the outbox (ticket 181), so a
 * process death inside the undo window cannot lose them, and hands them to [pending], which owns
 * the window. Then the flow starts a blank entry, or returns to the Contact it was opened for.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QuickAddViewModel(
    private val source: QuickAddSource,
    private val contactId: String?,
    private val payment: Boolean,
    private val saved: SavedStateHandle,
    private val pending: PendingEntries = PendingEntries(),
    /**
     * The picker's searches, named so a test can record the thread they run on: finding the rows is
     * heavy and must run on [Dispatchers.Default], never on the main thread.
     */
    private val personSearch: (List<QuickAddPerson>, String) -> List<QuickAddPerson> =
        { people, query ->
          PersonSearch.search(people, query)
        },
) : ViewModel() {
  private val mutable = MutableStateFlow(restored())
  val state: StateFlow<QuickAddState> = mutable.asStateFlow()

  /**
   * The typed query; the rows for it are found off the main thread, so typing never waits. The
   * second is a trigger counter: a projection that moves under the query re-emits the same query so
   * the rows are found again for the new people.
   */
  private val queries = MutableStateFlow("" to 0)

  /** A save reading the chosen person's ledger; a new pick or save replaces it. */
  private var saveJob: Job? = null

  /** New people whose first entry is held, until the store's summaries list them. */
  @Volatile private var held: List<PendingEntries.Entry> = emptyList()

  /** Every visible person, for the new-person checks and the phone-contacts lookup. */
  @Volatile private var allContacts: List<ContactView> = emptyList()

  /** The trash's contacts, for telling an archived phone from an importable one. */
  @Volatile private var archivedPeople: List<ContactView> = emptyList()

  /**
   * Each Contact's open receivable total, kept so a pick can show it without waiting for a re-emit.
   */
  @Volatile private var openBalances: Map<String, Cents> = emptyMap()

  /** Everyone the store holds and everyone [held], before the picker's query narrows it. */
  @Volatile private var allPeople: List<QuickAddPerson> = emptyList()

  /**
   * The id the entry's Debt or first Payment will carry, kept with the draft: a restored one the
   * store already has was saved as the app died.
   */
  private var entryId: String = saved.get<String>(ENTRY) ?: newId().also { saved[ENTRY] = it }

  /** The entity id the new person's contact.create will carry. */
  private var newPersonId: String =
      saved.get<String>(PERSON)?.takeIf { mutable.value.newPerson != null } ?: newId()

  /**
   * The saved person the amount waits for: the one on screen when the process died, else the
   * Contact the flow was opened for. Null once they, or anyone else, are the subject.
   */
  private var startId: String? =
      if (mutable.value.newPerson != null || savedStep() == QuickAddStep.PICKER) null
      else saved.get<String>(PERSON) ?: contactId

  /** The hold write of a save; a second tap while it runs saves nothing. */
  @Volatile private var holdJob: Job? = null
  private var anomalyApproved: String? = null

  /** The entry just saved, while its person carries «الآن». */
  private var recentEntry: PendingEntries.Entry? = null

  init {
    viewModelScope.launch { state.collect(::keep) }
    viewModelScope.launch { pending.current.collect { entry -> entry?.let(::keepHeld) } }
    viewModelScope.launch {
      pending.undone.collect { entry ->
        if (entry == null) return@collect
        // Not only while in [held]: the summaries list a held person until their rewrite lands.
        if (entry.newPerson != null) {
          held -= entry
          allPeople = allPeople.filter { it.id != entry.contactId }
        }
        if (entry === recentEntry) mutable.update { it.copy(recentId = null) }
        findRows()
      }
    }
    viewModelScope.launch {
      queries
          .mapLatest { (query, _) ->
            val searched = allPeople
            SearchResult(query, searched, personSearch(searched, query))
          }
          .flowOn(Dispatchers.Default)
          .collect { found ->
            mutable.update { current ->
              // A newer keystroke, or a newer store projection, already replaced this result: the
              // first search runs before the people are loaded and must not blank the list after.
              if (current.query != found.query || found.searched !== allPeople) {
                current
              } else {
                current.copy(people = members(found.people, current))
              }
            }
          }
    }
    viewModelScope.launch {
      combine(source.summaryReady, permissions(), availability()) { ready, permissions, blocked ->
            Triple(ready, permissions, blocked)
          }
          .flatMapLatest { (ready, permissions, blocked) ->
            if (ready) {
              combine(source.summaries, source.archived) { rows, archived ->
                projectSummaries(rows, archived, permissions, blocked)
              }
            } else {
              // The ledger view this fell back to is gone (ticket 168): loading until the fill.
              flowOf(
                  Facts(
                      blocked = blocked,
                      restricted = permissions["registerPayments"] == false,
                  )
              )
            }
          }
          .map { facts ->
            val query = mutable.value.query
            facts.copy(shownPeople = personSearch(facts.people, query), searchedQuery = query)
          }
          .flowOn(Dispatchers.Default)
          .collect { facts ->
            // An entry typed for one store must not be saved in the next one opened.
            val store = source.storeId()
            if (store != null) {
              if ((saved.get<String>(STORE) ?: store) != store) startOver()
              saved[STORE] = store
            }
            if (facts.loaded) check()
            // A closed store queues its held rows itself; its people are not the next store's.
            held = held.filter { entry ->
              entry.store.jobs.isActive && facts.people.none { it.id == entry.contactId }
            }
            val people = facts.people + held.mapNotNull { it.newPerson }
            allPeople = people
            // Applied once, on the first projection that can resolve them: going back to the picker
            // must not drag the flow to the amount step again.
            val started = startId?.let { id -> people.firstOrNull { it.id == id } }
            // Before they show as selected: it may clear a note, never one typed after.
            started?.let { subjectIs(it.id) }
            mutable.update { current ->
              val stored =
                  current.selected?.let { chosen ->
                    people.firstOrNull { it.id == chosen.id }
                  }
              val selected =
                  stored
                      // A new person is not in the store until the batch commits; keep them
                      // selected.
                      ?: current.selected?.takeIf {
                        current.newPerson != null || it.id == newPersonId
                      }
                      ?: started
              // The rows were found off the main thread for the query as it stood then; if it moved
              // since, the queries collector finds the new rows.
              val searched = current.query == facts.searchedQuery
              current.copy(
                  loaded = facts.loaded,
                  blocked = facts.blocked,
                  restricted = facts.restricted,
                  people = if (searched) members(facts.shownPeople, current) else current.people,
                  // While saving, the store already counts the entry still on screen.
                  selected = if (current.saving) current.selected else selected,
                  // Restored after their save landed: creating them again would be refused.
                  newPerson = current.newPerson.takeIf { current.saving || stored == null },
                  overBalance =
                      if (current.saving) current.overBalance
                      else selected?.let { person -> facts.openBalances[person.id] } ?: Cents.ZERO,
                  step =
                      when {
                        current.step == QuickAddStep.PICKER && started != null ->
                            QuickAddStep.AMOUNT
                        else -> current.step
                      },
              )
            }
            // The rows found upstream know only the store's people.
            if (mutable.value.query != facts.searchedQuery || held.isNotEmpty()) findRows()
          }
    }
  }

  /**
   * Asks whether the draft was already saved: a restored one, or one sent before whose write may
   * have landed since. An unknown answer changes nothing, so a restored one stays unchecked.
   */
  private suspend fun check() {
    if (!mayBeRecorded()) return
    val asked = entryId
    val recorded = isRecorded(asked)
    // A restart or another check during the read already answered.
    if (asked != entryId || !mayBeRecorded()) return
    if (recorded == true) alreadyRecorded()
    if (recorded == false && mutable.value.unchecked) {
      mutable.update { it.copy(unchecked = false, notice = null) }
    }
  }

  private fun mayBeRecorded(): Boolean =
      mutable.value.unchecked || (!mutable.value.saving && saved.get<Any>(SENT) != null)

  /** The screen resumed: an unanswered check is asked again. */
  fun recheck() {
    if (mutable.value.loaded) viewModelScope.launch { check() }
  }

  /** What a save of [state] sends; the person comes first, a new person's fields last. */
  private fun fingerprint(state: QuickAddState): ArrayList<String> {
    val sent =
        arrayListOf(
            saved.get<String>(PERSON).orEmpty(),
            state.payment.toString(),
            state.entry,
            state.note.trim(),
            state.dueDate.orEmpty(),
            state.method.name,
        )
    state.newPerson?.let {
      sent.addAll(listOf(it.name.trim(), it.prefix, it.phone.trim(), it.kind.name))
    }
    return sent
  }

  /**
   * The entry's id is recorded. A draft unchanged since it was sent, or blank, gives way to the
   * picker; an edited one stays as another entry, not saved yet.
   */
  private fun alreadyRecorded() {
    val current = mutable.value
    val sent = saved.get<ArrayList<String>>(SENT)
    // Once the new person is stored their fields leave the draft, so only the rest is compared.
    val now = fingerprint(current)
    if (sent?.take(now.size) == now || !current.typed) {
      startOver(notice = R.string.quickadd_recorded)
      return
    }
    entryId = newId()
    saved[ENTRY] = entryId
    saved[SENT] = null
    // A new person the earlier save created is now a saved one: creating them again is refused.
    val created = current.newPerson?.takeIf { sent?.first() == newPersonId }
    mutable.update {
      it.copy(
          unchecked = false,
          error = null,
          notice = R.string.quickadd_recorded_edited,
          newPerson = if (created == null) it.newPerson else null,
          selected = created?.toQuickAddPerson(newPersonId) ?: it.selected,
          step = if (created == null) it.step else QuickAddStep.AMOUNT,
      )
    }
  }

  /** [QuickAddSource.isRecorded], with a failed read as unknown. */
  private suspend fun isRecorded(id: String): Boolean? =
      try {
        source.isRecorded(id)
      } catch (error: CancellationException) {
        throw error
      } catch (error: Exception) {
        Log.w("QuickAdd", "the entry stays unchecked", error)
        null
      }

  /** The entry as it was when the process died; a saved person is selected once they are read. */
  private fun restored(): QuickAddState {
    val newPerson =
        saved.get<ArrayList<String>>(NEW_PERSON)?.let { (name, prefix, phone, kind) ->
          ContactFormState(
              name = name,
              prefix = prefix,
              phone = phone,
              kind = ContactKind.valueOf(kind),
          )
        }
    val step = savedStep()?.takeIf { newPerson != null } ?: QuickAddStep.PICKER
    return QuickAddState(
        step = step,
        unchecked = saved.contains(STEP),
        payment = saved.get<Boolean>(PAYMENT) ?: payment,
        fromContact = saved.get<Boolean>(FROM_CONTACT) ?: (contactId != null),
        amount = saved.get<String>(AMOUNT).orEmpty(),
        terms = saved.get<String>(TERMS)?.split(',')?.filter { it.isNotEmpty() }.orEmpty(),
        note = saved.get<String>(NOTE).orEmpty(),
        noNote = saved.get<Boolean>(NO_NOTE) ?: false,
        dueDate = saved.get<String>(DUE),
        method = saved.get<String>(METHOD)?.let(::methodOf) ?: PaymentMethod.CASH,
        newPerson = newPerson,
        selected =
            newPerson
                ?.takeIf { step == QuickAddStep.AMOUNT }
                ?.toQuickAddPerson(checkNotNull(saved.get<String>(PERSON))),
    )
  }

  private fun savedStep(): QuickAddStep? =
      saved.get<String>(STEP)?.let { name -> QuickAddStep.entries.firstOrNull { it.name == name } }

  /** The one place the entry is saved, so process death brings back what the screen showed. */
  private fun keep(current: QuickAddState) {
    // Still waiting for [startId]'s row: the entry belongs to the amount step.
    saved[STEP] = (if (startId != null) QuickAddStep.AMOUNT else current.step).name
    saved[PAYMENT] = current.payment
    saved[FROM_CONTACT] = current.fromContact
    saved[AMOUNT] = current.amount
    saved[TERMS] = current.terms.joinToString(",")
    saved[NOTE] = current.note
    saved[NO_NOTE] = current.noNote
    saved[DUE] = current.dueDate
    saved[METHOD] = current.method.name
    saved[NEW_PERSON] =
        current.newPerson?.let { arrayListOf(it.name, it.prefix, it.phone, it.kind.name) }
  }

  /** A new person of [entry] is one of the store's people from the moment their rows are held. */
  private fun keepHeld(entry: PendingEntries.Entry) {
    val person = entry.newPerson ?: return
    if (entry === pending.undone.value || allPeople.any { it.id == person.id }) return
    held += entry
    allPeople += person
    findRows()
  }

  /** The store's people and the [held] ones, for the phone and person-limit checks. */
  private fun knownContacts(): List<ContactView> =
      allContacts + held.mapNotNull { it.newPerson?.toContactView() }

  fun onQueryChange(value: String) {
    mutable.update { it.copy(query = value, error = null, notice = null) }
    findRows()
  }

  /** Asks for the picker's rows again, for the query and the people as they are now. */
  private fun findRows() {
    queries.value = mutable.value.query to queries.value.second + 1
  }

  fun clearQuery() = onQueryChange("")

  /**
   * The entry is now about [personId]. The note, «بدون بيان» and the due date belong to one person:
   * a different one starts without them. Saved, so a restored draft knows whose it was. An entry of
   * theirs still inside its undo window is queued, so the balance here counts it.
   */
  private fun subjectIs(personId: String) {
    startId = null
    pending.commitFor(personId)
    val before = saved.get<String>(PERSON)
    saved[PERSON] = personId
    if (before == null || before == personId) return
    clearNote()
    onDueDateChange(null)
  }

  private fun clearNote() {
    mutable.update { it.copy(note = "", noNote = false) }
  }

  /** The picker's tap: the flow continues at the amount with that person's debts in view. */
  fun pick(personId: String) {
    subjectIs(personId)
    mutable.update { current ->
      // Everyone, not only the query's rows: a phone contact can name someone the query missed.
      val person =
          allPeople.firstOrNull { it.id == personId }
              ?: current.selected?.takeIf { it.id == personId }
      current.copy(
          selected = person,
          step = if (person == null) current.step else QuickAddStep.AMOUNT,
          amount = "",
          terms = emptyList(),
          overBalance = openBalances[personId] ?: Cents.ZERO,
          anomaly = null,
          error = null,
          notice = null,
      )
    }
    saveJob?.cancel()
  }

  fun toDebt() = setPayment(false)

  fun toPayment() {
    val current = mutable.value
    // A person created in this flow has nothing to pay yet.
    if (current.restricted || current.newPerson != null) return
    setPayment(true)
  }

  /** What a Debt was for says nothing about a Payment, so a real change drops the note. */
  private fun setPayment(payment: Boolean) {
    if (mutable.value.payment != payment) clearNote()
    mutable.update { it.copy(payment = payment, anomaly = null, error = null) }
  }

  fun backToPicker() {
    mutable.update {
      // A new person's amount goes back to their fields, not past them.
      val step = if (it.newPerson != null) QuickAddStep.NEW_PERSON else QuickAddStep.PICKER
      it.copy(
          step = step,
          amount = "",
          terms = emptyList(),
          anomaly = null,
          error = null,
      )
    }
  }

  /** The system picker's contact: someone the store keeps opens them, anyone else a new person. */
  fun pickPhoneContact(contact: DeviceContact) {
    val people = SadadPeople(knownContacts(), archivedPeople)
    val row = ContactPickerRows.build(listOf(contact), people).singleOrNull() ?: return
    resolvePhoneContact(row, row.numbers.first())
  }

  /** The screen has opened the trash for an archived match. */
  fun onTrashHandled() = mutable.update { it.copy(openTrash = false) }

  private fun resolvePhoneContact(row: ContactRow, number: ContactNumberRow) {
    when (val status = number.status) {
      is NumberStatus.InLedger -> pick(status.contactId)
      is NumberStatus.InArchive -> mutable.update { it.copy(openTrash = true) }
      is NumberStatus.Invalid -> startNewPerson(row.name, "", "970")
      is NumberStatus.Importable ->
          startNewPerson(row.name, checkNotNull(number.phone), number.code ?: "970")
    }
  }

  /** «إضافة «X» كشخص جديد»: the typed name, an empty phone. */
  fun addNewPerson() = startNewPerson(mutable.value.query.trim(), "", "970")

  /**
   * Opens the new-person step, unless the store is already at its person limit: the server stays
   * the authority, but a full store is told at once instead of after an offline save is refused.
   */
  private fun startNewPerson(name: String, phone: String, code: String) {
    val limit = source.contactLimit()
    if (limit != null && knownContacts().size >= limit) {
      mutable.update { it.copy(error = source.refusalText("contact_limit_reached")) }
      return
    }
    // One id per new person, so saving again after «تراجع» names the same person.
    newPersonId = newId()
    subjectIs(newPersonId)
    mutable.update {
      it.copy(
          step = QuickAddStep.NEW_PERSON,
          payment = false,
          selected = null,
          newPerson = ContactFormState(name = name, phone = phone, prefix = code),
          error = null,
      )
    }
  }

  fun onNewPersonName(value: String) = newPerson { copy(name = value, nameError = null) }

  fun onNewPersonPrefix(value: String) = newPerson { copy(prefix = value, phoneError = null) }

  fun onNewPersonPhone(value: String) = newPerson {
    copy(phone = value, phoneError = null, duplicate = null)
  }

  fun onNewPersonKind(value: ContactKind) = newPerson { copy(kind = value) }

  private fun newPerson(change: ContactFormState.() -> ContactFormState) =
      mutable.update { current ->
        current.copy(newPerson = current.newPerson?.change())
      }

  /** «متابعة»: the fields are checked as the contact form checks them, then the amount opens. */
  fun confirmNewPerson(context: Context) {
    val current = mutable.value
    val fields = current.newPerson ?: return
    when (val check = checkNewPerson(fields, knownContacts(), context)) {
      is NewPersonCheck.Invalid -> mutable.update { it.copy(newPerson = check.fields) }
      is NewPersonCheck.Valid -> {
        val checked = fields.copy(name = check.name, phone = check.phone.orEmpty())
        mutable.update {
          it.copy(
              step = QuickAddStep.AMOUNT,
              newPerson = checked,
              // The id the batch's contact.create will carry, so the debt and «فتح السجل» agree.
              selected = checked.toQuickAddPerson(newPersonId),
              amount = "",
              terms = emptyList(),
              overBalance = Cents.ZERO,
              error = null,
          )
        }
      }
    }
  }

  /** «فتح سجل الشخص»: the typed phone is someone's already; record for them instead. */
  fun openDuplicate() {
    val id = mutable.value.newPerson?.duplicate?.contactId ?: return
    mutable.update { it.copy(newPerson = null, selected = null) }
    pick(id)
  }

  /** Back from the new-person step: the picker, with nothing kept. */
  fun leaveNewPerson() = mutable.update {
    it.copy(step = QuickAddStep.PICKER, newPerson = null, selected = null, error = null)
  }

  /** One key of the on-screen keypad: a digit, or «.» for the decimal mark. */
  fun press(key: String) {
    if (mutable.value.step != QuickAddStep.AMOUNT) return
    if (key == "+") {
      addTerm()
      return
    }
    val next =
        when (key) {
          "." -> {
            val amount = mutable.value.amount
            when {
              amount.contains('.') -> amount
              amount.isEmpty() -> "0."
              else -> "$amount."
            }
          }
          else -> {
            val amount = mutable.value.amount
            val dot = amount.indexOf('.')
            when {
              dot >= 0 && amount.length - dot > 2 -> amount
              dot < 0 && amount.trimStart('0').length >= MAX_INTEGER_DIGITS -> amount
              amount == "0" -> key
              else -> amount + key
            }
          }
        }
    if (next == mutable.value.amount) return
    anomalyApproved = null
    mutable.update { it.copy(amount = next, anomaly = null, error = null) }
  }

  /**
   * The «+» key: the typed amount joins the total and the next one starts. Nothing typed, or a
   * zero, adds nothing.
   */
  private fun addTerm() {
    val current = mutable.value
    val typed = parseCents(current.amount) ?: return
    if (typed <= Cents.ZERO || current.terms.size >= MAX_TERMS) return
    val terms = current.terms + current.amount
    anomalyApproved = null
    mutable.update { it.copy(terms = terms, amount = "", anomaly = null, error = null) }
  }

  fun delete() {
    if (mutable.value.step != QuickAddStep.AMOUNT) return
    val current = mutable.value
    // With nothing typed, delete reopens the last added amount instead of doing nothing.
    val (terms, next) =
        if (current.amount.isEmpty() && current.terms.isNotEmpty()) {
          current.terms.dropLast(1) to current.terms.last()
        } else {
          current.terms to current.amount.dropLast(1)
        }
    anomalyApproved = null
    mutable.update { it.copy(terms = terms, amount = next, anomaly = null, error = null) }
  }

  fun onMethodChange(method: PaymentMethod) = mutable.update { it.copy(method = method) }

  fun onNoteChange(value: String) = mutable.update { it.copy(note = value, noNote = false) }

  /** «بدون بيان»: an empty note on purpose, so a Debt may be saved without one. */
  fun chooseNoNote() = mutable.update { it.copy(note = "", noNote = true) }

  /**
   * One frequent-item chip: sets the note when it is empty, and appends with «، » when a note is
   * already there. Tapping an item already in the note changes nothing.
   */
  fun tapFrequentItem(item: String) {
    val word = item.trim()
    if (word.isEmpty()) return
    onNoteChange(noteWith(mutable.value.note, word))
  }

  fun onDueDateChange(value: String?) = mutable.update { it.copy(dueDate = value) }

  /**
   * The save button is the review: it either asks about an unusually large amount or records the
   * sentence and holds the commands for the undo window.
   */
  fun save(context: Context) {
    val current = mutable.value
    // Saving is the amount step's action; a second tap while the hold runs saves nothing.
    if (current.step != QuickAddStep.AMOUNT || holdJob?.isActive == true) return
    val amount = current.total
    if (current.unchecked) {
      // Say why nothing is saved, and ask again.
      mutable.update { it.copy(error = null, notice = R.string.quickadd_unchecked) }
      recheck()
      return
    }
    if (!current.canSave) return
    if (amount >= ANOMALY_LIMIT && anomalyApproved != current.entry) {
      mutable.update { it.copy(anomaly = amount) }
      return
    }
    val chosen = current.selected ?: return
    val store = source.open()
    if (store == null) {
      mutable.update { it.copy(error = context.getString(R.string.quickadd_failed)) }
      return
    }
    // The commands are built from a fresh read of the person, after anything of theirs still held
    // is queued: an older view would pay the same Debt twice. On the store's jobs, like the hold.
    saveJob?.cancel()
    // From the tap on, not from the write: the app can die while the reads below still run.
    val asked = entryId
    val before = saved.get<ArrayList<String>>(SENT)
    if (before == null) saved[SENT] = fingerprint(current)
    // Nothing was written, so an edit from here on is still this entry.
    fun notSent() {
      if (asked == entryId) saved[SENT] = before
    }
    saveJob =
        store.jobs.launch(Dispatchers.Main.immediate) {
          // A person created in this flow has no ledger yet.
          var view: LedgerView? = null
          if (current.newPerson == null) {
            if (!pending.settle(chosen.id)) {
              notSent()
              mutable.update { it.copy(error = context.getString(R.string.quickadd_failed)) }
              return@launch
            }
            view = source.personView(chosen.id)
          }
          // Before any balance check: an earlier hold of this entry has already paid from it.
          val recorded = isRecorded(asked)
          if (asked != entryId) return@launch
          when (recorded) {
            true -> return@launch alreadyRecorded()
            null -> {
              notSent()
              mutable.update { it.copy(error = null, notice = R.string.quickadd_unchecked) }
              return@launch
            }
            false -> {}
          }
          // Save what was tapped: an edit made while reading needs its own tap.
          val now = mutable.value
          if (
              now.selected?.id == chosen.id &&
                  now.entry == current.entry &&
                  now.payment == current.payment &&
                  now.canSave
          ) {
            if (!hold(context, store, now, view, before)) notSent()
          } else {
            notSent()
          }
        }
  }

  /**
   * Writes the entry's commands held and starts its undo window; false when there was nothing to
   * write. [before] is what an earlier save of this entry sent.
   */
  private fun hold(
      context: Context,
      store: QuickAddStore,
      current: QuickAddState,
      view: LedgerView?,
      before: ArrayList<String>?,
  ): Boolean {
    val person = current.selected ?: return false
    if (current.payment && person.kind == ContactKind.SUPPLIER && view != null) {
      // The balance on screen can be a moment older than the view.
      val open = PaymentAllocation.openBalance(view, person.id, person.kind.debtDirection)
      if (current.total > open) {
        mutable.update { it.copy(overBalance = open) }
        return false
      }
    }
    val creditNote = context.getString(R.string.quickadd_credit_note)
    val commands = commandsFor(current, current.total, creditNote, view)
    if (commands.isEmpty()) {
      mutable.update { it.copy(error = context.getString(R.string.quickadd_failed)) }
      return false
    }
    val sentence = sentence(context)
    val failed = context.getString(R.string.quickadd_failed)
    val id = entryId
    saved[SENT] = fingerprint(current)
    mutable.update { it.copy(saving = true, notice = null) }
    // The hold runs on the store's jobs, not the screen's: a screen torn down mid-write still gets
    // its window. A store closed mid-write leaves the row held; the next open queues it.
    holdJob =
        store.jobs.launch {
          val written =
              try {
                traced("save_debt") { store.hold(commands, id) }
              } catch (error: CancellationException) {
                // The store closed mid-write: the entry is a draft again.
                mutable.update { it.copy(saving = false) }
                throw error
              } catch (error: Exception) {
                withContext(Dispatchers.Main.immediate) {
                  if (id == entryId) {
                    saved[SENT] = before
                    mutable.update { it.copy(saving = false) }
                  }
                  // Said even after «+» began another entry: this one was not saved.
                  mutable.update {
                    it.copy(error = (error as? Refusal.Invalid)?.message ?: failed)
                  }
                }
                return@launch
              }
          if (!written) {
            // A screen made again during an earlier hold: that one landed.
            withContext(Dispatchers.Main.immediate) {
              holdJob = null
              if (id == entryId) {
                // With no earlier save to compare, this one is what landed.
                if (before != null) saved[SENT] = before
                mutable.update { it.copy(saving = false) }
                alreadyRecorded()
              }
            }
            return@launch
          }
          val entry =
              pending.add(
                  store,
                  person.id,
                  commands.map { it.operationId },
                  sentence,
                  newPerson = person.takeIf { current.newPerson != null },
              )
          // Inside the hold job, so a tap before the reset lands cannot save the entry twice.
          withContext(Dispatchers.Main.immediate) {
            // Written: from here a tap is the next entry's, even before this job ends.
            holdJob = null
            keepHeld(entry)
            // A «+» during the write already began another entry: it is not wiped.
            if (id == entryId) {
              startOver(person.id)
              recentEntry = entry
            }
          }
        }
    return true
  }

  fun confirmAnomaly() {
    val current = mutable.value
    if (current.anomaly == null) return
    anomalyApproved = current.entry
    mutable.update { it.copy(anomaly = null) }
  }

  fun dismissAnomaly() = mutable.update { it.copy(anomaly = null) }

  /**
   * A new blank entry at the picker; the undo window of a saved one runs on in [pending]. After a
   * save, [recentId] is the person just recorded for: first and tagged «الآن» until «تراجع».
   * [notice] says why the old entry went.
   */
  private fun startOver(recentId: String? = null, notice: Int? = null) {
    anomalyApproved = null
    startId = null
    entryId = newId()
    saved[ENTRY] = entryId
    saved[PERSON] = null
    saved[SENT] = null
    recentEntry = null
    mutable.update {
      QuickAddState(
          step = QuickAddStep.PICKER,
          loaded = it.loaded,
          blocked = it.blocked,
          restricted = it.restricted,
          people = withRecent(it.people, recentId, query = ""),
          recentId = recentId,
          notice = notice,
      )
    }
    // The rows above may still be a search's.
    findRows()
  }

  /**
   * The bottom bar's «+» on this screen: a new blank entry. A typed amount, a running total, a note
   * or a due date would be lost, so it asks first.
   */
  fun requestRestart() {
    val current = mutable.value
    if (current.typed) {
      mutable.update { it.copy(restartAsk = true, anomaly = null) }
    } else {
      startOver()
    }
  }

  /** «تجاهل»: the typed entry is dropped and the picker starts empty. */
  fun confirmRestart() = startOver()

  /** «متابعة»: the entry stays as it was. */
  fun dismissRestart() = mutable.update { it.copy(restartAsk = false) }

  /** The sentence the save button states and the undo snackbar repeats. */
  fun sentence(context: Context): String {
    val current = mutable.value
    val name = current.personName
    val amount = formatAmount(current.total)
    val supplier = current.selected?.kind == ContactKind.SUPPLIER
    val note = current.note.trim()
    val template =
        when {
          supplier && !current.payment ->
              if (note.isEmpty()) R.string.quickadd_sentence_supplier_debt
              else R.string.quickadd_sentence_supplier_debt_note
          supplier ->
              if (note.isEmpty()) R.string.quickadd_sentence_supplier_payment
              else R.string.quickadd_sentence_supplier_payment_note
          current.payment ->
              if (note.isEmpty()) R.string.quickadd_sentence_payment
              else R.string.quickadd_sentence_payment_note
          note.isNotEmpty() -> R.string.quickadd_sentence_debt_note
          else -> R.string.quickadd_sentence_debt
        }
    return if (note.isEmpty()) {
      context.getString(template, amount, name)
    } else {
      context.getString(template, amount, name, note)
    }
  }

  /** The line under the amount that states what the entry does to the balance. */
  fun preview(context: Context): String {
    val current = mutable.value
    val amount = current.total
    if (amount <= Cents.ZERO) return context.getString(R.string.quickadd_preview_empty)
    val supplier = current.selected?.kind == ContactKind.SUPPLIER
    val owed = current.overBalance
    if (current.payment && supplier && amount > owed) {
      return context.getString(R.string.quickadd_preview_over, formatAmount(owed))
    }
    val words =
        previewWords(
            before = current.selected?.net ?: Cents.ZERO,
            amount = amount,
            payment = current.payment,
            supplier = supplier,
        )
    val after = after(context, words.after)
    val line =
        when {
          words.deduct != null ->
              context.getString(R.string.quickadd_preview_deduct, formatAmount(words.deduct), after)
          // A customer's excess is kept as credit: the line says what settles, then what is left.
          current.payment && owed > Cents.ZERO && amount > owed ->
              context.getString(R.string.quickadd_preview_overpay, formatAmount(owed), after)
          else -> after
        }
    return if (!current.payment && amount >= ANOMALY_LIMIT) {
      context.getString(R.string.quickadd_preview_large, line)
    } else {
      line
    }
  }

  /** «يصبح مسددًا» / «يصبح دين ₪ 85» / «يصبح رصيد ₪ +85». */
  private fun after(context: Context, after: Cents): String {
    val balance = balanceWord(after.value)
    val amount = balance.amount ?: return context.getString(R.string.quickadd_preview_settled)
    return context.getString(R.string.quickadd_preview_after, balance.word, isolated(amount))
  }

  /**
   * The commands one save will queue, built from the person's own [view], null for a new person.
   * The mode on screen decides what is recorded; a debt names its pending Contact parent in
   * `dependsOn`.
   *
   * A customer's payment above what is open records the excess as a payable Debt that marks itself
   * `overpayment` (the credit), and a new Debt on a person holding credit is settled from it with
   * one `debt.offset` per credit Debt, oldest first — the compound the ticket asks for.
   */
  private fun commandsFor(
      current: QuickAddState,
      amount: Cents,
      creditNote: String,
      view: LedgerView?,
  ): List<LedgerCommand> {
    val origin = source.open()?.origin() ?: return emptyList()
    val person = current.selected ?: return emptyList()
    val at = Instant.now()
    val note = current.note.trim().ifEmpty { null }
    if (current.payment) {
      val contact = view?.contacts?.firstOrNull { it.id == person.id } ?: return emptyList()
      val direction = contact.kind.debtDirection
      val allocation =
          if (contact.kind == ContactKind.CUSTOMER) {
            PaymentAllocation.allocateWithCredit(view, person.id, amount, direction)
          } else {
            // Only a customer keeps credit; a supplier payment above the balance is refused.
            CreditAllocation(
                PaymentAllocation.allocate(view, person.id, amount, direction),
                Cents.ZERO,
            )
          }
      // With a credit the parts form a chain the credit ends, so one refusal takes all that follow.
      // A chain, not a list on the credit: the server caps a command at 100 dependencies.
      val chained = allocation.creditCents > Cents.ZERO
      val payments = mutableListOf<LedgerCommand>()
      allocation.parts.forEachIndexed { index, part ->
        payments +=
            Commands.paymentCreate(
                origin,
                at,
                part.debtId,
                part.amount,
                current.method,
                note,
                entityId = if (index == 0) entryId else derivedId("payment-$index"),
                dependsOn =
                    listOfNotNull(
                        payments.lastOrNull()?.operationId.takeIf { chained },
                        part.debtOperationId.takeIf { part.debtPending },
                    ),
            )
      }
      if (allocation.creditCents <= Cents.ZERO) return payments
      return payments +
          Commands.debtCreate(
              origin,
              at,
              person.id,
              Direction.PAYABLE,
              allocation.creditCents,
              // With no parts, the credit is the whole payment: it carries the owner's note.
              if (payments.isEmpty()) note ?: creditNote else creditNote,
              debtOrigin = DebtOrigin.OVERPAYMENT,
              entityId = if (payments.isEmpty()) entryId else derivedId("credit"),
              dependsOn = listOfNotNull(payments.lastOrNull()?.operationId),
          )
    }
    // A person created in this flow travels in the same batch, ahead of their first debt.
    val fields = current.newPerson
    val create = fields?.let {
      Commands.contactCreate(
          origin,
          at,
          person.name,
          phone = person.phone.ifEmpty { null },
          kind = person.kind,
          whatsappCode = it.prefix,
          entityId = person.id,
      )
    }
    // A Debt on a Contact the server has not confirmed must name the command that creates it.
    val parent =
        create?.operationId
            ?: view?.contacts?.firstOrNull { it.id == person.id && it.pending }?.operationId
    // A summed entry keeps its parts («خبز (1+30+8)»): the owner can read back how it added up.
    val parts = (current.terms + current.amount).filter { it.isNotBlank() }
    val sum = parts.takeIf { it.size > 1 }?.joinToString("+")
    val debtNote = if (sum == null) note else note?.let { "$it ($sum)" } ?: sum
    val debt =
        Commands.debtCreate(
            origin,
            at,
            person.id,
            person.kind.debtDirection,
            amount,
            debtNote,
            if (person.kind == ContactKind.CUSTOMER) current.dueDate else null,
            entityId = entryId,
            dependsOn = listOfNotNull(parent),
        )
    val credit =
        if (view != null && person.kind == ContactKind.CUSTOMER) {
          PaymentAllocation.allocateCredit(view, person.id, amount)
        } else {
          emptyList()
        }
    val offsets = credit.mapIndexed { index, part ->
      Commands.debtOffset(
          origin,
          at,
          receivableDebtId = debt.entityId,
          payableDebtId = part.debtId,
          amount = part.amount,
          entityId = derivedId("offset-$index"),
          dependsOn =
              listOfNotNull(debt.operationId) +
                  if (part.debtPending) listOf(part.debtOperationId) else emptyList(),
      )
    }
    return listOfNotNull(create) + debt + offsets
  }

  /**
   * The entity ids of a save's batch come from [entryId], so a repeat of one the server has is
   * refused row by row. Operation ids stay random: a seen one with another body stops the batch.
   */
  private fun derivedId(name: String): String =
      UUID.nameUUIDFromBytes("$entryId:$name".toByteArray()).toString()

  private fun members(people: List<QuickAddPerson>, current: QuickAddState): List<QuickAddPerson> {
    val selected = current.selected
    val merged =
        if (selected == null || people.any { it.id == selected.id }) people else people + selected
    return withRecent(merged, current.recentId, current.query)
  }

  /**
   * The person just saved in this flow sorts first. Without a [query] they always show: the picker
   * holds a limited number of people, and a search can have found someone outside it.
   */
  private fun withRecent(
      people: List<QuickAddPerson>,
      recentId: String?,
      query: String,
  ): List<QuickAddPerson> {
    val recent =
        people.firstOrNull { it.id == recentId }
            ?: allPeople.firstOrNull { it.id == recentId && query.isBlank() }
            ?: return people
    return listOf(recent) + people.filter { it.id != recentId }
  }

  /** A search and the lists it ran over, so a result from lists since replaced can be dropped. */
  private class SearchResult(
      val query: String,
      val searched: List<QuickAddPerson>,
      val people: List<QuickAddPerson>,
  )

  private data class Facts(
      val loaded: Boolean = false,
      val blocked: Boolean = false,
      val restricted: Boolean = false,
      val people: List<QuickAddPerson> = emptyList(),
      val openBalances: Map<String, Cents> = emptyMap(),
      /** The picker's rows for [searchedQuery], found off the main thread upstream. */
      val shownPeople: List<QuickAddPerson> = emptyList(),
      val searchedQuery: String = "",
  )

  private fun projectSummaries(
      rows: List<ContactSummaryEntity>?,
      archived: List<ContactView>,
      permissions: Map<String, Boolean>,
      blocked: Boolean,
  ): Facts {
    val restricted = permissions["registerPayments"] == false
    if (rows == null) return Facts(blocked = blocked, restricted = restricted)
    allContacts = rows.map { it.toContactView() }
    archivedPeople = archived
    val people = rows.map { row ->
      QuickAddPerson(
          id = row.contactId,
          name = row.name,
          phone = row.phone,
          kind = row.kind,
          net = Cents(row.net),
          lastActivity = row.lastEntryAt,
      )
    }
    val open = rows.associate { row ->
      row.contactId to
          Cents((if (row.kind == ContactKind.CUSTOMER) row.openReceivable else row.openPayable))
    }
    openBalances = open
    return Facts(
        loaded = true,
        blocked = blocked,
        restricted = restricted,
        people = people,
        openBalances = open,
    )
  }

  private fun permissions(): Flow<Map<String, Boolean>> = source.permissions

  private fun availability(): Flow<Boolean> = source.blocked

  private fun methodOf(name: String): PaymentMethod? =
      PaymentMethod.entries.firstOrNull { it.name == name }

  companion object {
    private const val MAX_INTEGER_DIGITS = 7

    private const val STORE = "quickadd:store"
    private const val ENTRY = "quickadd:entry-id"
    private const val STEP = "quickadd:step"
    private const val PAYMENT = "quickadd:payment"
    private const val FROM_CONTACT = "quickadd:from-contact"
    private const val NEW_PERSON = "quickadd:new-person"
    private const val AMOUNT = "quickadd:amount"
    private const val TERMS = "quickadd:terms"
    private const val MAX_TERMS = 30
    private const val METHOD = "quickadd:method"
    private const val NOTE = "quickadd:note"
    private const val NO_NOTE = "quickadd:no-note"
    private const val PERSON = "quickadd:person"
    private const val DUE = "quickadd:due-date"
    private const val SENT = "quickadd:sent"
  }
}

internal const val NOTE_MAX_CHARS = 200

/** [note] with [word] added after «، »; a word it already holds changes nothing. */
internal fun noteWith(note: String, word: String): String {
  val text = note.trim()
  return when {
    text.isEmpty() -> word
    word in noteTokens(text) -> text
    else -> "$text، $word".take(NOTE_MAX_CHARS)
  }
}

/** The note's chips: the words of a note joined with «، ». */
internal fun noteTokens(note: String): List<String> =
    note.split('،').map { it.trim() }.filter { it.isNotEmpty() }

private fun newId(): String = UUID.randomUUID().toString()

/** «من هذا المبلغ فصاعدًا يسأل التطبيق قبل الحفظ» — the old forms' rule, kept in one place. */
val ANOMALY_LIMIT: Cents = Cents(500_000)

/**
 * What the preview line says about an entry, before it is worded: a customer debt written on
 * somebody who is already in credit eats that credit first, so the line names the part deducted and
 * then the balance left. Supplier debts and payments never deduct.
 */
internal data class PreviewWords(val deduct: Cents?, val after: Cents)

internal fun previewWords(
    before: Cents,
    amount: Cents,
    payment: Boolean,
    supplier: Boolean,
): PreviewWords {
  val sign = if (supplier) (if (payment) 1 else -1) else (if (payment) -1 else 1)
  val after = if (sign > 0) before + amount else before - amount
  val deduct =
      if (!supplier && !payment && before < Cents.ZERO) {
        Cents(minOf(-before.value, amount.value))
      } else {
        null
      }
  return PreviewWords(deduct, after)
}

/** The amount typed so far as the screen shows it: «0» until it is positive, then «4,999.99». */
internal fun typedAmountLabel(typed: String): String = parseCents(typed)?.let(::formatAmount) ?: "0"
