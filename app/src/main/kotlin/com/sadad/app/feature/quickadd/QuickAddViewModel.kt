package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sadad.app.R
import com.sadad.app.data.db.ContactSummaryEntity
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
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
   * Whether the amount on screen may be saved: a positive amount, a Debt with a note or a
   * deliberate «بدون بيان», and a supplier payment within the debt. A customer's payment above what
   * is open becomes credit instead of being refused; a Payment's note stays optional.
   */
  val canSave: Boolean
    get() {
      val value = total
      if (value <= Cents.ZERO) return false
      if (blocked) return false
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
  private val mutable =
      MutableStateFlow(
          QuickAddState(
              payment = payment,
              fromContact = contactId != null,
              amount = saved.get<String>(AMOUNT).orEmpty(),
              terms = saved.get<String>(TERMS)?.split(',')?.filter { it.isNotEmpty() }.orEmpty(),
              note = saved.get<String>(NOTE).orEmpty(),
              noNote = saved.get<Boolean>(NO_NOTE) ?: false,
              dueDate = saved.get<String>(DUE),
              method = saved.get<String>(METHOD)?.let(::methodOf) ?: PaymentMethod.CASH,
          )
      )
  val state: StateFlow<QuickAddState> = mutable.asStateFlow()

  /**
   * The typed query; the rows for it are found off the main thread, so typing never waits. The
   * second is a trigger counter: a projection that moves under the query re-emits the same query so
   * the rows are found again for the new people.
   */
  private val queries = MutableStateFlow("" to 0)

  /** A save reading the chosen person's ledger; a new pick or save replaces it. */
  private var saveJob: Job? = null

  /** A new person whose first entry is still held, so the store's people do not list them yet. */
  @Volatile private var heldPerson: QuickAddPerson? = null

  /** Every visible person, for the new-person checks and the phone-contacts lookup. */
  @Volatile private var allContacts: List<ContactView> = emptyList()

  /** The trash's contacts, for telling an archived phone from an importable one. */
  @Volatile private var archivedPeople: List<ContactView> = emptyList()

  /**
   * Each Contact's open receivable total, kept so a pick can show it without waiting for a re-emit.
   */
  @Volatile private var openBalances: Map<String, Cents> = emptyMap()

  /** Everyone the store holds, before the picker's query narrows it. */
  @Volatile private var allPeople: List<QuickAddPerson> = emptyList()

  /** The entity id the new person's contact.create will carry. */
  private var newPersonId: String = newId()

  /** Whether the Contact this flow was opened for has been made the subject already. */
  private var startContactApplied = false

  /** The hold write of a save; a second tap while it runs saves nothing. */
  @Volatile private var holdJob: Job? = null
  private var anomalyApproved: String? = null

  /** The entry just saved, while its person carries «الآن». */
  private var recentEntry: PendingEntries.Entry? = null

  init {
    viewModelScope.launch {
      pending.undone.collect { entry ->
        if (entry == null || entry !== recentEntry) return@collect
        heldPerson = null
        mutable.update { it.copy(recentId = null) }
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
            if (facts.people.any { it.id == heldPerson?.id }) heldPerson = null
            allPeople = facts.people
            var startedNow = false
            mutable.update { current ->
              val people = facts.people
              // A new person is not in the store until the batch commits; keep them selected.
              val chosen =
                  current.selected?.let { selected -> people.firstOrNull { it.id == selected.id } }
                      ?: current.selected?.takeIf {
                        current.newPerson != null || it.id == heldPerson?.id
                      }
              // The route's Contact is applied once, on the first projection that can resolve it:
              // going back to the picker must not drag the flow to the amount step again.
              val started =
                  if (chosen == null && !startContactApplied) {
                    facts.startContact?.let { id -> people.firstOrNull { it.id == id } }
                  } else {
                    null
                  }
              if (started != null) startContactApplied = true
              startedNow = started != null
              val selected = chosen ?: started
              // The rows were found off the main thread for the query as it stood then; if it moved
              // since, the queries collector finds the new rows.
              val searched = current.query == facts.searchedQuery
              current.copy(
                  loaded = facts.loaded,
                  blocked = facts.blocked,
                  restricted = facts.restricted,
                  people = if (searched) members(facts.shownPeople, current) else current.people,
                  selected = selected,
                  overBalance =
                      selected?.let { person -> facts.openBalances[person.id] } ?: Cents.ZERO,
                  step =
                      when {
                        current.step == QuickAddStep.PICKER && started != null ->
                            QuickAddStep.AMOUNT
                        else -> current.step
                      },
              )
            }
            if (startedNow && contactId != null) subjectIs(contactId)
            if (mutable.value.query != facts.searchedQuery) findRows()
          }
    }
  }

  fun onQueryChange(value: String) {
    mutable.update { it.copy(query = value, error = null) }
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
    pending.commitFor(personId)
    val before = saved.get<String>(PERSON)
    saved[PERSON] = personId
    if (before == null || before == personId) return
    clearNote()
    onDueDateChange(null)
  }

  private fun clearNote() {
    saved[NOTE] = ""
    saved[NO_NOTE] = false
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
              ?: heldPerson?.takeIf { it.id == personId }
      current.copy(
          selected = person,
          step = if (person == null) current.step else QuickAddStep.AMOUNT,
          amount = "",
          terms = emptyList(),
          overBalance = openBalances[personId] ?: Cents.ZERO,
          anomaly = null,
          error = null,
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
    val people = SadadPeople(allContacts, archivedPeople)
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
    if (limit != null && allContacts.size >= limit) {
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
    when (val check = checkNewPerson(fields, allContacts, context)) {
      is NewPersonCheck.Invalid -> mutable.update { it.copy(newPerson = check.fields) }
      is NewPersonCheck.Valid ->
          mutable.update {
            it.copy(
                step = QuickAddStep.AMOUNT,
                newPerson = fields.copy(name = check.name, phone = check.phone.orEmpty()),
                // The id the batch's contact.create will carry, so the debt and «فتح السجل» agree.
                selected =
                    QuickAddPerson(
                        id = newPersonId,
                        name = check.name,
                        phone = check.phone.orEmpty(),
                        kind = fields.kind,
                        net = Cents.ZERO,
                        lastActivity = null,
                    ),
                amount = "",
                terms = emptyList(),
                overBalance = Cents.ZERO,
                error = null,
            )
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
    saved[AMOUNT] = next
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
    saved[TERMS] = terms.joinToString(",")
    saved[AMOUNT] = ""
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
    saved[AMOUNT] = next
    saved[TERMS] = terms.joinToString(",")
    anomalyApproved = null
    mutable.update { it.copy(terms = terms, amount = next, anomaly = null, error = null) }
  }

  fun onMethodChange(method: PaymentMethod) {
    saved[METHOD] = method.name
    mutable.update { it.copy(method = method) }
  }

  fun onNoteChange(value: String) {
    saved[NOTE] = value
    saved[NO_NOTE] = false
    mutable.update { it.copy(note = value, noNote = false) }
  }

  /** «بدون بيان»: an empty note on purpose, so a Debt may be saved without one. */
  fun chooseNoNote() {
    saved[NOTE] = ""
    saved[NO_NOTE] = true
    mutable.update { it.copy(note = "", noNote = true) }
  }

  /**
   * One frequent-item chip: sets the note when it is empty, and appends with «، » when a note is
   * already there. Tapping an item already in the note changes nothing.
   */
  fun tapFrequentItem(item: String) {
    val word = item.trim()
    if (word.isEmpty()) return
    onNoteChange(noteWith(mutable.value.note, word))
  }

  fun onDueDateChange(value: String?) {
    saved[DUE] = value
    mutable.update { it.copy(dueDate = value) }
  }

  /**
   * The save button is the review: it either asks about an unusually large amount or records the
   * sentence and holds the commands for the undo window.
   */
  fun save(context: Context) {
    val current = mutable.value
    // Saving is the amount step's action; a second tap while the hold runs saves nothing.
    if (current.step != QuickAddStep.AMOUNT || holdJob?.isActive == true) return
    val amount = current.total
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
    saveJob =
        store.jobs.launch(Dispatchers.Main.immediate) {
          // A person created in this flow has no ledger yet.
          var view: LedgerView? = null
          if (current.newPerson == null) {
            if (!pending.settle(chosen.id)) {
              mutable.update { it.copy(error = context.getString(R.string.quickadd_failed)) }
              return@launch
            }
            view = source.personView(chosen.id).first()
          }
          // Save what was tapped: an edit made while reading needs its own tap.
          val now = mutable.value
          if (
              now.selected?.id == chosen.id &&
                  now.entry == current.entry &&
                  now.payment == current.payment &&
                  now.canSave
          ) {
            hold(context, store, now, view)
          }
        }
  }

  /** Writes the entry's commands held and starts its undo window. */
  private fun hold(
      context: Context,
      store: QuickAddStore,
      current: QuickAddState,
      view: LedgerView?,
  ) {
    val person = current.selected ?: return
    if (current.payment && person.kind == ContactKind.SUPPLIER && view != null) {
      // The balance on screen can be a moment older than the view.
      val open = PaymentAllocation.openBalance(view, person.id, person.kind.debtDirection)
      if (current.total > open) {
        mutable.update { it.copy(overBalance = open) }
        return
      }
    }
    val creditNote = context.getString(R.string.quickadd_credit_note)
    val commands = commandsFor(current, current.total, creditNote, view)
    if (commands.isEmpty()) {
      mutable.update { it.copy(error = context.getString(R.string.quickadd_failed)) }
      return
    }
    val sentence = sentence(context)
    val failed = context.getString(R.string.quickadd_failed)
    // The hold runs on the store's jobs, not the screen's: a screen torn down mid-write still gets
    // its window. A store closed mid-write leaves the row held; the next open queues it.
    holdJob =
        store.jobs.launch {
          try {
            traced("save_debt") { store.hold(commands) }
          } catch (error: CancellationException) {
            throw error
          } catch (error: Exception) {
            mutable.update { it.copy(error = failed) }
            return@launch
          }
          val entry = pending.add(store, person.id, commands.map { it.operationId }, sentence)
          // Inside the hold job, so a tap before the reset lands cannot save the entry twice.
          withContext(Dispatchers.Main.immediate) {
            // Written: from here a tap is the next entry's, even before this job ends.
            holdJob = null
            if (current.newPerson != null) heldPerson = person
            startOver(person.id)
            recentEntry = entry
          }
        }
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
   */
  private fun startOver(recentId: String? = null) {
    anomalyApproved = null
    saved[AMOUNT] = ""
    saved[TERMS] = ""
    saved[NOTE] = ""
    saved[NO_NOTE] = false
    saved[DUE] = null
    saved[PERSON] = null
    recentEntry = null
    mutable.update {
      QuickAddState(
          step = QuickAddStep.PICKER,
          loaded = it.loaded,
          blocked = it.blocked,
          restricted = it.restricted,
          people = withRecent(it.people, recentId, query = ""),
          recentId = recentId,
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
    val typed =
        current.amount.isNotEmpty() ||
            current.terms.isNotEmpty() ||
            current.note.isNotBlank() ||
            current.noNote ||
            current.dueDate != null
    if (typed) {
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
    // Isolated, or the Arabic line moves ₪ and the sign around the digits.
    return context.getString(R.string.quickadd_preview_after, balance.word, "\u2066$amount\u2069")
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
      val payments =
          allocation.parts.map { part ->
            Commands.paymentCreate(
                origin,
                at,
                part.debtId,
                part.amount,
                current.method,
                note,
                dependsOn = if (part.debtPending) listOf(part.debtOperationId) else emptyList(),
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
            dependsOn = listOfNotNull(parent),
        )
    val credit =
        if (view != null && person.kind == ContactKind.CUSTOMER) {
          PaymentAllocation.allocateCredit(view, person.id, amount)
        } else {
          emptyList()
        }
    val offsets = credit.map { part ->
      Commands.debtOffset(
          origin,
          at,
          receivableDebtId = debt.entityId,
          payableDebtId = part.debtId,
          amount = part.amount,
          dependsOn =
              listOfNotNull(debt.operationId) +
                  if (part.debtPending) listOf(part.debtOperationId) else emptyList(),
      )
    }
    return listOfNotNull(create) + debt + offsets
  }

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
            ?: (allPeople + listOfNotNull(heldPerson)).firstOrNull {
              it.id == recentId && query.isBlank()
            }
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
      val startContact: String? = null,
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
        startContact = contactId?.takeIf { id -> people.any { it.id == id } },
    )
  }

  private fun permissions(): Flow<Map<String, Boolean>> = source.permissions

  private fun availability(): Flow<Boolean> = source.blocked

  private fun methodOf(name: String): PaymentMethod? =
      PaymentMethod.entries.firstOrNull { it.name == name }

  companion object {
    private const val MAX_INTEGER_DIGITS = 7

    private const val AMOUNT = "quickadd:amount"
    private const val TERMS = "quickadd:terms"
    private const val MAX_TERMS = 30
    private const val METHOD = "quickadd:method"
    private const val NOTE = "quickadd:note"
    private const val NO_NOTE = "quickadd:no-note"
    private const val PERSON = "quickadd:person"
    private const val DUE = "quickadd:due-date"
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
