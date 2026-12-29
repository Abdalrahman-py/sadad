package com.sadad.app.feature.contacts

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sadad.app.R
import com.sadad.app.data.db.ContactSummaryEntity
import com.sadad.app.data.ledger.PaymentMovement
import com.sadad.app.data.ledger.Refusal
import com.sadad.app.data.ledger.WhatsAppPhone
import com.sadad.app.data.ledger.paymentMovements
import com.sadad.app.export.MovementKind
import com.sadad.app.export.StatementExport
import com.sadad.app.export.StatementHeader
import com.sadad.app.feature.quickadd.PendingEntries
import com.sadad.app.ui.components.followDays
import com.sadad.app.ui.components.formatShekels
import com.sadad.ledger.Cents
import com.sadad.ledger.Commands
import com.sadad.ledger.ContactKind
import com.sadad.ledger.DebtOrigin
import com.sadad.ledger.DebtView
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerView
import com.sadad.ledger.PaymentMethod
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [StatementExport.sharePdf]'s shape: the statement share seam of the contact page. */
typealias StatementShareCall =
    suspend (Context, StatementHeader, LedgerView, String?, Instant?, Instant?) -> Unit

/** Where «رمز واتساب» was asked from: a reminder goes on to open WhatsApp, the ⋯ menu does not. */
enum class CodeQuestion {
  MENU,
  REMINDER,
}

/** One row of a Contact's history: a Debt or a Payment, newest first. */
data class ContactMovement(
    val id: String,
    val kind: MovementKind,
    val direction: Direction,
    val amount: Cents,
    val method: PaymentMethod?,
    val note: String,
    val createdAt: Instant,
    val pending: Boolean,
    /** The payment ids this row stands for: a compound's parts, so a reversal names them all. */
    val parts: List<String> = listOf(id),
    /** The credit Debt the payment left, when it overpaid; it is never a row of its own. */
    val creditDebtId: String? = null,
    /** The part of [amount] that settled Debts, when the row is an overpayment. */
    val settled: Cents? = null,
    /** The part of [amount] the store now holds as credit. */
    val credit: Cents? = null,
    /** The credit a later Debt took, on a Debt that was paid from credit. */
    val offsetted: Cents? = null,
    /** What is still open on a partly paid Debt (ticket 429); null on every other row. */
    val left: Cents? = null,
    /** Whether «حذف» may run on this row. */
    val canDelete: Boolean = false,
    /** Why it may not, said when the delete is tried; null where no delete is offered at all. */
    val blockedReason: String? = null,
    val deletePending: Boolean = false,
    /** Nothing left on it (ticket 428): a paid Debt, or a Payment whose Debts and Credit are. */
    val isSettled: Boolean = false,
)

/** A movement as the timeline shows it, with the balance it left behind. */
data class ContactRow(val movement: ContactMovement, val balanceAfter: Long)

/** One day of the timeline: its heading's date and its rows. */
data class ContactDay(val day: LocalDate, val rows: List<ContactRow>)

data class ContactDetailState(
    val loaded: Boolean = false,
    val missing: Boolean = false,
    val syncFailure: String? = null,
    val savedDebts: List<com.sadad.ledger.DebtCreate> = emptyList(),
    val name: String = "",
    val phone: String = "",
    /** The WhatsApp country code: `970` or `972`. */
    val whatsappCode: String = "970",
    val category: String = "",
    val note: String = "",
    val balance: Cents = Cents.ZERO,
    val payable: Cents = Cents.ZERO,
    val movements: List<ContactMovement> = emptyList(),
    /** The open rows by day; [settledTimeline] holds the rest. */
    val timeline: List<ContactDay> = emptyList(),
    val settledTimeline: List<ContactDay> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val settledCount: Int = 0,
    val isSupplier: Boolean = false,
    val canRegisterPayments: Boolean = true,
    val canDeleteContacts: Boolean = true,
    /** The amount to settle before deleting, when deleting is refused. */
    val settleFirst: Cents? = null,
    val confirmDelete: Boolean = false,
    /** «حذف المسودة» waits for its confirm dialog. */
    val confirmDiscard: Boolean = false,
    /** The row whose delete dialog is open. */
    val deleting: ContactMovement? = null,
    /**
     * The kind of the row whose delete waits in its undo window; nothing is queued until it ends.
     */
    val undoMovement: MovementKind? = null,
    /** The Contact waiting in the undo banner; nothing is queued until the banner expires. */
    val undoName: String? = null,
    val error: String? = null,
    /** The archive was queued: the screen goes back to the list. */
    val done: Boolean = false,
    /** The 970/972 choice, while it is open. */
    val codeQuestion: CodeQuestion? = null,
) {
  internal fun netAfterDeleting(movement: ContactMovement): Long {
    val receivable = movement.direction == Direction.RECEIVABLE
    val removesDebt = movement.kind == MovementKind.DEBT
    val delta = if (receivable == removesDebt) -movement.amount.value else movement.amount.value
    return balance.value - payable.value + delta
  }
}

/**
 * One Contact's balance from their stored summary and history from their [LedgerView], the delete
 * flow (settle first, then confirm, then undo before the archive is queued), and the two ways out
 * of the app: WhatsApp and the statement share sheet.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ContactDetailViewModel(
    private val source: ContactDetailSource,
    private val contactId: String,
    private val appContext: Context,
    /** The Java banner's five seconds; tests shorten it. */
    private val undoWindowMs: Long = UNDO_WINDOW_MS,
    /**
     * The undo window runs here, not in the screen's composition, like the Java banner on the
     * Activity: leaving the Contact during the five seconds must not drop a delete the dialog
     * already promised. It runs off the Main dispatcher so a test dispatcher's virtual clock cannot
     * fire it early, and it is a parameter so a test can hold the job and join it instead of racing
     * a background thread it cannot see (#168).
     */
    private val undoScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    /**
     * The one seam the page shares through, a parameter so a test captures the view a statement is
     * built from without PDFs or Android's share sheet.
     */
    private val shareStatement: StatementShareCall = StatementExport::sharePdf,
    private val pending: PendingEntries = PendingEntries(),
    private val clock: Clock? = null,
) : ViewModel() {
  private data class Dialogs(
      val settleFirst: Cents? = null,
      val confirmDelete: Boolean = false,
      val confirmDiscard: Boolean = false,
      val deleting: String? = null,
      val undoMovement: String? = null,
      val undoMovementKind: MovementKind? = null,
      val submittingDelete: String? = null,
      val undoName: String? = null,
      val error: String? = null,
      val done: Boolean = false,
      val codeQuestion: CodeQuestion? = null,
  )

  private val dialogs = MutableStateFlow(Dialogs())
  private val today = MutableStateFlow(dayOf(clockNow().instant()))

  private val mutable = MutableStateFlow(ContactDetailState())
  val state: StateFlow<ContactDetailState> = mutable.asStateFlow()

  /**
   * The Contacts whose code was picked here. The record cannot say: it stores 970 when nobody
   * chose. shortcut: per phone, so another phone asks once more; a ledger field would need the
   * server.
   */
  private suspend fun <T> pickedCodes(use: (SharedPreferences) -> T): T =
      withContext(Dispatchers.IO) {
        use(appContext.getSharedPreferences("whatsapp_codes", Context.MODE_PRIVATE))
      }

  /** Read before the page counts as loaded, so [remind] never waits for the disk. */
  private var codePicked = false

  private var undoJob: Job? = null
  private var undoMovementJob: Job? = null
  private var endContactUndo: () -> Unit = {}
  private var endMovementUndo: () -> Unit = {}

  @Volatile private var currentView: LedgerView? = null

  init {
    viewModelScope.launch {
      codePicked = pickedCodes { it.getBoolean(contactId, false) }
      combine(
              source.records(contactId),
              source.summary(contactId),
              dialogs,
              source.permissions,
          ) { records, summary, ui, allowed ->
            currentView = records?.ledger
            val draft = records?.failed?.firstOrNull { it.contact.id == contactId }
            if (draft == null)
                project(
                    records?.ledger,
                    summary,
                    ui,
                    allowed,
                    records?.pendingMovementDeletes.orEmpty(),
                )
            else
                ContactDetailState(
                    loaded = true,
                    name = draft.contact.name,
                    phone = draft.contact.phone,
                    whatsappCode = draft.contact.whatsappCode,
                    category = draft.contact.category,
                    note = draft.contact.note,
                    isSupplier = draft.contact.kind == ContactKind.SUPPLIER,
                    syncFailure = source.refusalText(draft.code),
                    savedDebts = draft.debts,
                    canRegisterPayments = false,
                    canDeleteContacts = false,
                    confirmDiscard = ui.confirmDiscard,
                    error = ui.error,
                    done = ui.done,
                )
          }
          .combine(today) { state, day -> state.copy(today = day) }
          .flowOn(Dispatchers.Default)
          .collect { mutable.value = it }
    }
  }

  /** «حذف المسودة» on a refused new person's page: asks first. */
  fun askDiscard() = dialogs.update { it.copy(confirmDiscard = true) }

  fun dismissDiscard() = dialogs.update { it.copy(confirmDiscard = false) }

  /** Deletes the draft's outbox rows; the person leaves the list and the page closes. */
  fun confirmDiscard() {
    if (!dialogs.value.confirmDiscard) return
    dialogs.update { it.copy(confirmDiscard = false) }
    val store = source.open() ?: return
    viewModelScope.launch {
      val result = store.discardDraft(contactId)
      dialogs.update {
        if (result.isSuccess) it.copy(done = true)
        else it.copy(error = appContext.getString(R.string.contacts_discard_draft_failed))
      }
    }
  }

  fun requestDelete() {
    val current = mutable.value
    if (
        !current.loaded ||
            current.missing ||
            !current.canDeleteContacts ||
            dialogs.value.undoName != null
    )
        return
    val settling = maxOf(current.balance, current.payable)
    if (settling > Cents.ZERO) {
      dialogs.update { it.copy(settleFirst = settling) }
    } else {
      dialogs.update { it.copy(confirmDelete = true) }
    }
  }

  fun dismissSettleFirst() = dialogs.update { it.copy(settleFirst = null) }

  fun dismissConfirm() = dialogs.update { it.copy(confirmDelete = false) }

  fun confirmDelete() {
    if (!dialogs.value.confirmDelete || !mutable.value.canDeleteContacts) return
    dialogs.update { it.copy(confirmDelete = false, undoName = mutable.value.name) }
    undoJob?.cancel()
    endContactUndo = source.open()?.openUndoWindow() ?: {}
    undoJob = undoScope.launch {
      delay(undoWindowMs)
      commitDelete()
    }
  }

  fun undoDelete() {
    undoJob?.cancel()
    undoJob = null
    clearUndo()
  }

  /** The banner is gone without an undo: nothing is queued. */
  fun clearUndo() {
    dialogs.update { it.copy(undoName = null) }
    endContactUndo()
  }

  /** The undo window ended: queue the archive now, keeping the rows if the server refuses it. */
  fun commitDelete() {
    undoJob?.cancel()
    undoJob = null
    if (dialogs.value.undoName == null) return
    dialogs.update { it.copy(undoName = null) }
    val endUndo = endContactUndo
    val store = source.open()
    if (store == null) {
      endUndo()
      dialogs.update {
        it.copy(undoName = null, error = appContext.getString(R.string.contacts_session_closed))
      }
      return
    }
    // The outbox write is not cancelled with this screen: it is one short write, not background
    // work, and the dialog the user confirmed already promised it.
    val job = undoScope.launch {
      if (!pending.settle(contactId)) {
        reportError(appContext.getString(R.string.contacts_delete_failed))
        return@launch
      }
      store
          .archive(contactId, ARCHIVE_REASON)
          .fold(
              onSuccess = {
                dialogs.update { current -> current.copy(undoName = null, done = true) }
              },
              onFailure = { failure ->
                dialogs.update { current ->
                  current.copy(undoName = null, error = refusalText(failure))
                }
              },
          )
    }
    job.invokeOnCompletion { endUndo() }
  }

  fun clearError() = dialogs.update { it.copy(error = null) }

  fun askDeleteMovement(movementId: String) = dialogs.update {
    val row = mutable.value.movements.firstOrNull { row -> row.id == movementId }
    when {
      it.submittingDelete != null || it.undoMovement != null || row == null -> it
      row.canDelete -> it.copy(deleting = movementId)
      else -> it.copy(error = row.blockedReason ?: it.error)
    }
  }

  fun dismissDeleteMovement() = dialogs.update { it.copy(deleting = null) }

  /** The confirm opens the undo window; the delete is queued only when it ends. */
  fun confirmDeleteMovement() {
    val movementId = dialogs.value.deleting ?: return
    val movement = mutable.value.movements.firstOrNull { it.id == movementId }
    dismissDeleteMovement()
    if (movement == null || !movement.canDelete) return
    // Said now, not after the window: an Undo for a delete that cannot be sent would mislead.
    if (source.open()?.isOnline() != true) {
      reportError(appContext.getString(R.string.contacts_delete_entry_offline))
      return
    }
    dialogs.update { it.copy(undoMovement = movementId, undoMovementKind = movement.kind) }
    undoMovementJob?.cancel()
    endMovementUndo = source.open()?.openUndoWindow() ?: {}
    undoMovementJob = undoScope.launch {
      delay(undoWindowMs)
      commitMovementDelete()
    }
  }

  fun undoMovementDelete() {
    undoMovementJob?.cancel()
    undoMovementJob = null
    dialogs.update { it.copy(undoMovement = null, undoMovementKind = null) }
    endMovementUndo()
  }

  /** The undo window ended: queue the delete now. */
  fun commitMovementDelete() {
    undoMovementJob?.cancel()
    undoMovementJob = null
    val movementId = dialogs.value.undoMovement ?: return
    dialogs.update { it.copy(undoMovement = null, undoMovementKind = null) }
    val endUndo = endMovementUndo
    val job = deleteMovement(movementId)
    if (job == null) endUndo() else job.invokeOnCompletion { endUndo() }
  }

  /**
   * History on the server is append-only, so a delete is the ledger's own undo. A Debt is corrected
   * to zero, refused while Payments or credit stand on it. A Payment zeroes the credit Debt it
   * left, refused once any of that credit was used, then reverses every part of the compound. Each
   * reversal depends on that correction, so a refused one reverses nothing.
   */
  private fun deleteMovement(movementId: String): Job? {
    val movement = mutable.value.movements.firstOrNull { it.id == movementId } ?: return null
    if (!movement.canDelete || dialogs.value.submittingDelete != null) return null
    val scope = source.open() ?: return null
    if (!scope.isOnline()) {
      dialogs.update {
        it.copy(error = appContext.getString(R.string.contacts_delete_entry_offline))
      }
      return null
    }
    val origin = scope.origin() ?: return null
    val view = currentView
    val at = Instant.now()
    fun zeroed(debtId: String?) =
        view
            ?.debts
            ?.firstOrNull { it.id == debtId }
            ?.let { debt ->
              Commands.debtCorrect(origin, at, debt.id, debt.version, Cents.ZERO, DELETE_REASON)
            }
    val commands =
        if (movement.kind == MovementKind.DEBT) {
          listOfNotNull(zeroed(movement.id))
        } else {
          val correction = zeroed(movement.creditDebtId)
          // Reversals sent without their correction would leave the credit standing.
          if (movement.creditDebtId != null && correction == null) {
            reportError(appContext.getString(R.string.contacts_delete_failed))
            return null
          }
          val after = listOfNotNull(correction?.operationId)
          listOfNotNull(correction) +
              movement.parts.map {
                Commands.paymentReverse(origin, at, it, DELETE_REASON, dependsOn = after)
              }
        }
    if (commands.isEmpty()) return null
    dialogs.update { it.copy(submittingDelete = movementId) }
    // One short write, like the archive: the user already confirmed it, so it outlives the screen.
    return undoScope.launch {
      try {
        if (pending.settle(contactId)) scope.append(commands)
        else reportError(appContext.getString(R.string.contacts_delete_failed))
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        reportError(
            (error as? Refusal.Invalid)?.message
                ?: appContext.getString(R.string.contacts_delete_failed)
        )
      } finally {
        dialogs.update { it.copy(submittingDelete = null) }
      }
    }
  }

  fun reportError(text: String) = dialogs.update { it.copy(error = text) }

  /**
   * The digits `wa.me` needs: the WhatsApp code, then the phone without its 0; null without one.
   */
  fun whatsAppNumber(): String? =
      mutable.value.phone
          .takeIf { it.isNotBlank() }
          ?.let {
            WhatsAppPhone.waNumber(it, mutable.value.whatsappCode)
          }

  /**
   * The number to open for «تذكير واتساب». Null after saying why there is none, or after asking for
   * the code first: a 970 nobody picked is only the default.
   */
  fun remind(): String? {
    val number = whatsAppNumber()
    if (number == null) {
      reportError(appContext.getString(R.string.contacts_whatsapp_invalid))
    } else if (mutable.value.whatsappCode == DEFAULT_CODE && !codePicked) {
      dialogs.update { it.copy(codeQuestion = CodeQuestion.REMINDER) }
      return null
    }
    return number
  }

  /** What the reminder says: the Debt they owe. Null, so an empty chat, when they owe nothing. */
  fun reminderText(): String? {
    val current = mutable.value
    val net = current.balance - current.payable
    if (current.isSupplier || net <= Cents.ZERO) return null
    return appContext.getString(
        R.string.contacts_reminder_text,
        current.name,
        source.account()?.storeName?.ifBlank { null }
            ?: appContext.getString(R.string.contacts_default_store),
        formatShekels(net),
    )
  }

  fun askCode() = dialogs.update { it.copy(codeQuestion = CodeQuestion.MENU) }

  fun dismissCode() = dialogs.update { it.copy(codeQuestion = null) }

  /** Saves the picked code; returns the number to open when a reminder was waiting for it. */
  suspend fun chooseCode(code: String): String? {
    val question = dialogs.value.codeQuestion ?: return null
    dismissCode()
    val contact = currentView?.contacts?.firstOrNull { it.id == contactId } ?: return null
    // The code it already has needs no edit, so it also works offline.
    if (code != contact.whatsappCode) {
      val store = source.open()
      if (store == null) {
        reportError(appContext.getString(R.string.contacts_session_closed))
        return null
      }
      // A new person still in the undo window is unknown to a write until their rows are queued.
      if (!pending.settle(contactId)) {
        reportError(appContext.getString(R.string.contacts_code_failed))
        return null
      }
      val failure = store.setWhatsAppCode(contact, code).exceptionOrNull()
      if (failure != null) {
        reportError(codeRefusalText(failure))
        return null
      }
    }
    codePicked = true
    pickedCodes { it.edit().putBoolean(contactId, true).apply() }
    return if (question == CodeQuestion.REMINDER) WhatsAppPhone.waNumber(contact.phone, code)
    else null
  }

  private fun codeRefusalText(error: Throwable): String =
      when (error) {
        is Refusal.OnlineOnly,
        is Refusal.OfflineNotAllowed -> appContext.getString(R.string.contacts_code_offline)
        is Refusal.Invalid -> error.message ?: appContext.getString(R.string.contacts_code_failed)
        else -> appContext.getString(R.string.contacts_code_failed)
      }

  suspend fun share(context: Context) {
    val view = currentView ?: return
    val account = source.account()
    val header =
        StatementHeader(
            store =
                account?.storeName?.ifBlank { null }
                    ?: context.getString(R.string.contacts_default_store),
            owner = account?.ownerName.orEmpty(),
            periodLabel = context.getString(R.string.contacts_all_periods),
        )
    runCatching { shareStatement(context, header, view, contactId, null, null) }
        .onFailure { failure ->
          if (failure is CancellationException) throw failure
          dialogs.update { current ->
            current.copy(error = context.getString(R.string.contacts_share_failed))
          }
        }
  }

  /** One row per Payment: its parts and any credit it left. */
  private fun paymentRow(
      payment: PaymentMovement,
      debts: Map<String, DebtView>,
      allowedPayments: Boolean,
      allowedRecords: Boolean,
  ): ContactMovement {
    val credit = payment.credit
    // An offset, or a correction, out of the credit means the delete belongs to a later step.
    val spent = credit != null && credit.remaining < credit.amount
    val mayDelete = allowedPayments && (credit == null || allowedRecords) && !payment.pending
    return ContactMovement(
        id = payment.id,
        kind = MovementKind.PAYMENT,
        direction = payment.direction,
        amount = payment.amount,
        method = payment.method,
        note = payment.note,
        createdAt = payment.createdAt,
        pending = payment.pending,
        parts = payment.parts.map { it.id },
        creditDebtId = credit?.id,
        settled = payment.settled.takeIf { credit != null },
        credit = credit?.amount,
        canDelete = mayDelete && !spent,
        blockedReason =
            if (mayDelete && spent) appContext.getString(R.string.contacts_delete_credit_used)
            else null,
        isSettled =
            payment.parts.all { debts.getValue(it.debtId).remaining == Cents.ZERO } &&
                (credit == null || credit.remaining == Cents.ZERO),
    )
  }

  private fun project(
      view: LedgerView?,
      summary: ContactSummaryEntity?,
      dialogs: Dialogs,
      permissions: Map<String, Boolean>,
      pendingMovementDeletes: Set<String>,
  ): ContactDetailState {
    val allowedPayments = permissions["registerPayments"] != false
    val allowedDelete = permissions["deleteContacts"] != false
    val allowedRecords = permissions["deleteRecords"] != false
    val contact = view?.contacts?.firstOrNull { it.id == contactId }
    if (contact == null) {
      return ContactDetailState(
          loaded = view != null,
          missing = view != null,
          canRegisterPayments = allowedPayments,
          canDeleteContacts = allowedDelete,
          settleFirst = dialogs.settleFirst,
          confirmDelete = dialogs.confirmDelete,
          undoName = dialogs.undoName,
          error = dialogs.error,
          done = dialogs.done,
      )
    }
    // The row is written just after a new person's rows: still loading, never a zero balance.
    if (summary == null) return ContactDetailState()
    val own = view.debts.filter { it.contactId == contactId }
    val visible = view.payments.filter { it.contactId == contactId && !it.reversed }
    val debtsById = own.associateBy { it.id }
    val movements =
        own.filter { debt ->
              // A credit belongs to the payment that left it, never a row of its own.
              debt.amount > Cents.ZERO && debt.origin != DebtOrigin.OVERPAYMENT
            }
            .map { debt ->
              val pending = debt.pending || debt.hasPendingPayments
              val blocked =
                  when {
                    debt.paid > Cents.ZERO -> R.string.contacts_delete_debt_paid
                    debt.offsetted > Cents.ZERO -> R.string.contacts_delete_debt_offset
                    else -> null
                  }
              ContactMovement(
                  id = debt.id,
                  kind = MovementKind.DEBT,
                  direction = debt.direction,
                  amount = debt.amount,
                  method = null,
                  note = debt.note,
                  createdAt = debt.createdAt,
                  pending = pending,
                  offsetted = debt.offsetted.takeIf { it > Cents.ZERO },
                  left = debt.remaining.takeIf { it > Cents.ZERO && it < debt.amount },
                  canDelete = allowedRecords && !pending && blocked == null,
                  blockedReason =
                      blocked?.takeIf { allowedRecords && !pending }?.let(appContext::getString),
                  isSettled = debt.remaining == Cents.ZERO,
              )
            } +
            paymentMovements(visible, debtsById).map {
              paymentRow(it, debtsById, allowedPayments, allowedRecords)
            }
    val ordered =
        movements
            .map { movement ->
              val deleting =
                  movement.id == dialogs.submittingDelete ||
                      movement.parts.any { it in pendingMovementDeletes } ||
                      movement.creditDebtId in pendingMovementDeletes
              if (deleting)
                  movement.copy(canDelete = false, blockedReason = null, deletePending = true)
              else movement
            }
            .sortedWith(compareByDescending<ContactMovement> { it.createdAt }.thenBy { it.id })
    val after = balancesAfter(ordered)
    val (settled, open) = ordered.partition { it.isSettled }
    return ContactDetailState(
        loaded = true,
        name = contact.name,
        phone = contact.phone,
        whatsappCode = contact.whatsappCode,
        category = contact.category,
        note = contact.note,
        balance = Cents(summary.openReceivable),
        payable = Cents(summary.openPayable),
        movements = ordered,
        timeline = timelineDays(open, after),
        settledTimeline = timelineDays(settled, after),
        settledCount = settled.size,
        // The saved kind, which the edit form changes: a customer's «له» credit is payable too.
        isSupplier = contact.kind == ContactKind.SUPPLIER,
        deleting = ordered.firstOrNull { it.id == dialogs.deleting && it.canDelete },
        undoMovement = dialogs.undoMovementKind,
        canRegisterPayments = allowedPayments,
        canDeleteContacts = allowedDelete,
        settleFirst = dialogs.settleFirst,
        confirmDelete = dialogs.confirmDelete,
        undoName = dialogs.undoName,
        error = dialogs.error,
        done = dialogs.done,
        codeQuestion = dialogs.codeQuestion,
    )
  }

  /** [movements] in their order, grouped by day. */
  private fun timelineDays(movements: List<ContactMovement>, after: Map<String, Long>) =
      movements
          .groupBy { dayOf(it.createdAt) }
          .map { (day, sameDay) ->
            ContactDay(day, sameDay.map { ContactRow(it, after[it.id] ?: 0L) })
          }

  /** The screen cancels this wait when hidden and restarts it on return. */
  suspend fun followToday() = followDays(::clockNow) { today.value = dayOf(clockNow().instant()) }

  private fun clockNow(): Clock = clock ?: Clock.systemDefaultZone()

  private fun dayOf(instant: Instant): LocalDate = instant.atZone(clockNow().zone).toLocalDate()

  private fun refusalText(error: Throwable): String =
      when (error) {
        // Archiving needs a connection, and an offline write without a lease means the same fix.
        is Refusal.OnlineOnly,
        is Refusal.OfflineNotAllowed -> appContext.getString(R.string.contacts_delete_offline)
        is Refusal.Invalid -> error.message
        else -> appContext.getString(R.string.contacts_delete_failed)
      }

  /**
   * The balance each entry left, owner's side (`> 0` they owe the store), replayed oldest first: a
   * receivable debt adds and its payment settles; a payable debt is the store's and its payment
   * settles that. The last value equals the contact's net balance.
   */
  private fun balancesAfter(movements: List<ContactMovement>): Map<String, Long> {
    var running = 0L
    return movements
        .sortedWith(compareBy<ContactMovement> { it.createdAt }.thenBy { it.id })
        .associate { movement ->
          val sign =
              when {
                movement.kind == MovementKind.DEBT && movement.direction == Direction.RECEIVABLE ->
                    1
                movement.kind == MovementKind.DEBT -> -1
                movement.direction == Direction.RECEIVABLE -> -1
                else -> 1
              }
          running += sign * movement.amount.value
          movement.id to running
        }
  }

  private companion object {
    const val ARCHIVE_REASON = "حذف الزبون من التطبيق"

    /** The reason a delete carries on the wire, so the log says why. */
    const val DELETE_REASON = "حذف حركة من التطبيق"

    const val DEFAULT_CODE = "970"

    /** The Java banner's undo window. */
    const val UNDO_WINDOW_MS = 5_000L
  }
}
