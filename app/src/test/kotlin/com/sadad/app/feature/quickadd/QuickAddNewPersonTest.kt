package com.sadad.app.feature.quickadd

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sadad.app.data.db.ContactSummaryEntity
import com.sadad.app.data.db.Events
import com.sadad.app.feature.auth.MainDispatcherRule
import com.sadad.app.feature.contactpicker.DeviceContact
import com.sadad.app.ui.UiTestApplication
import com.sadad.ledger.Cents
import com.sadad.ledger.CommandType
import com.sadad.ledger.ContactCreate
import com.sadad.ledger.ContactKind
import com.sadad.ledger.ContactView
import com.sadad.ledger.DebtCreate
import com.sadad.ledger.Direction
import com.sadad.ledger.LedgerCommand
import com.sadad.ledger.LedgerView
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val KHALED = "0a1b2c3d-4e5f-4a6b-8c7d-8e9f0a1b2c3d"
private const val SARA = "1b2c3d4e-5f6a-4b7c-8d8e-9f0a1b2c3d4e"

/**
 * Quick add creating a person who is not in Sadad yet (ticket 137): from the phone's contacts or a
 * typed name, through the new-person step, saved with the debt as one batch after the undo window.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UiTestApplication::class)
class QuickAddNewPersonTest {
  @get:Rule val main = MainDispatcherRule()
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val jobs = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  @After
  fun tearDown() {
    jobs.cancel()
  }

  private class FakeSource(
      val jobs: CoroutineScope,
      private val view: LedgerView,
      private val limit: Int? = null,
  ) : QuickAddSource {
    val appended = CompletableDeferred<List<LedgerCommand>>()
    val held = java.util.concurrent.ConcurrentLinkedQueue<LedgerCommand>()
    override val summaries =
        MutableStateFlow<List<ContactSummaryEntity>?>(view.contacts.map(::summaryOf))
    override val summaryReady = MutableStateFlow(true)
    override val archived = flowOf(view.archivedContacts)
    override val permissions = flowOf(emptyMap<String, Boolean>())
    override val blocked = flowOf(false)

    override suspend fun personView(contactId: String): LedgerView? = view

    override fun contactLimit() = limit

    override suspend fun isRecorded(entryId: String) = held.any { it.entityId == entryId }

    override fun refusalText(code: String) = "refused:$code"

    override fun open(): QuickAddStore =
        object : QuickAddStore {
          override val jobs = this@FakeSource.jobs

          override fun origin() = Events.origin

          override fun isOnline() = true

          override suspend fun hold(commands: List<LedgerCommand>, entryId: String): Boolean {
            held += commands
            return true
          }

          override suspend fun release(operationIds: List<String>) {
            appended.complete(held.filter { it.operationId in operationIds })
          }

          override suspend fun discard(operationIds: List<String>) {
            held.removeAll { it.operationId in operationIds }
          }
        }
  }

  private fun model(source: QuickAddSource, pending: PendingEntries = PendingEntries(100)) =
      QuickAddViewModel(source, null, false, SavedStateHandle(), pending)

  /** The store's people must be loaded before a picked number can be matched against them. */
  private suspend fun QuickAddViewModel.pickOnceLoaded(contact: DeviceContact) {
    state.first { it.loaded }
    pickPhoneContact(contact)
  }

  @Test
  fun aPhoneContactGoesThroughTheNewPersonStepAndSavesThePersonAndTheDebtTogether() = runBlocking {
    withTimeout(5_000) {
      val source =
          FakeSource(
              jobs,
              ledger(contact(KHALED, "خالد")),
          )
      val model = model(source)

      model.pickOnceLoaded(DeviceContact("منى", listOf("+972 59 912 3456")))
      val step = model.state.value
      assertEquals(QuickAddStep.NEW_PERSON, step.step)
      assertEquals("منى", step.newPerson?.name)
      assertEquals("0599123456", step.newPerson?.phone)
      assertEquals("972", step.newPerson?.prefix)

      model.confirmNewPerson(context)
      assertEquals(QuickAddStep.AMOUNT, model.state.value.step)
      model.press("4")
      model.press("0")
      assertFalse(source.appended.isCompleted)
      model.chooseNoNote()
      model.save(context)

      val commands = source.appended.await()
      assertEquals(
          listOf(CommandType.CONTACT_CREATE, CommandType.DEBT_CREATE),
          commands.map { it.type },
      )
      val person = commands[0].payload() as ContactCreate
      val debt = commands[1].payload() as DebtCreate
      assertEquals("منى", person.name)
      assertEquals("0599123456", person.phone)
      assertEquals("972", person.whatsappCode)
      assertEquals(commands[0].entityId, debt.contactId)
      assertEquals(listOf(commands[0].operationId), commands[1].dependsOn)
      assertEquals(Direction.RECEIVABLE, debt.direction)
      assertEquals(Cents(4_000), debt.amountCents)
    }
  }

  @Test
  fun aSupplierGetsAPayableDebt() = runBlocking {
    withTimeout(5_000) {
      val source = FakeSource(jobs, ledger())
      val model = model(source)
      model.state.first { it.loaded }
      model.onQueryChange("مخبز الأمل")
      model.addNewPerson()
      model.onNewPersonKind(ContactKind.SUPPLIER)
      model.confirmNewPerson(context)
      model.press("9")
      model.chooseNoNote()
      model.save(context)

      val commands = source.appended.await()
      assertEquals(ContactKind.SUPPLIER, (commands[0].payload() as ContactCreate).kind)
      assertEquals(Direction.PAYABLE, (commands[1].payload() as DebtCreate).direction)
    }
  }

  @Test
  fun undoInsideTheWindowCreatesNeitherThePersonNorTheDebt() = runBlocking {
    withTimeout(5_000) {
      val source = FakeSource(jobs, ledger())
      val pending = PendingEntries(300)
      val model = model(source, pending)
      model.state.first { it.loaded }
      model.onQueryChange("منى")
      model.addNewPerson()
      model.confirmNewPerson(context)
      model.press("5")
      model.chooseNoNote()
      model.save(context)
      // «تراجع» exists only once the hold returned.
      val entry = pending.current.first { it != null }!!
      assertTrue(pending.undo(entry))
      delay(600)

      assertFalse("the person and the debt were one held batch", source.appended.isCompleted)
      assertEquals(QuickAddStep.PICKER, model.state.value.step)
    }
  }

  /** Ticket 252: the store's summaries list a held new person, and «تراجع» still drops them. */
  @Test
  fun undoDropsANewPersonTheSummariesAlreadyList() = runBlocking {
    withTimeout(5_000) {
      val source = FakeSource(jobs, ledger())
      val pending = PendingEntries(60_000)
      val model = model(source, pending)
      model.state.first { it.loaded }
      model.onQueryChange("منى")
      model.addNewPerson()
      model.confirmNewPerson(context)
      model.press("5")
      model.chooseNoNote()
      model.save(context)
      val entry = pending.current.first { it != null }!!
      val id = source.held.first().entityId
      model.state.first { it.step == QuickAddStep.PICKER }
      // A name only the summary has, so the rows below are the summaries' and not the held entry.
      source.summaries.value = listOf(summaryOf(contact(id, "منى المحفوظة")))
      model.state.first { it.people.any { person -> person.name == "منى المحفوظة" } }

      assertTrue(pending.undo(entry))

      model.state.first { it.people.none { person -> person.id == id } }
      Unit
    }
  }

  @Test
  fun aTypedNameOpensTheStepWithAnEmptyPhone() = runBlocking {
    withTimeout(5_000) {
      val model = model(FakeSource(jobs, ledger()))
      model.state.first { it.loaded }
      model.onQueryChange("  سعيد  ")
      model.addNewPerson()

      val step = model.state.value
      assertEquals(QuickAddStep.NEW_PERSON, step.step)
      assertEquals("سعيد", step.newPerson?.name)
      assertEquals("", step.newPerson?.phone)
      assertEquals("970", step.newPerson?.prefix)
    }
  }

  @Test
  fun aPhoneContactThatIsInTheStoreSelectsThatPersonAndSkipsTheStep() = runBlocking {
    withTimeout(5_000) {
      val source =
          FakeSource(
              jobs,
              ledger(contact(KHALED, "خالد", "0599123456")),
          )
      val model = model(source)

      model.pickOnceLoaded(DeviceContact("أبو محمد", listOf("0599123456")))

      assertEquals(QuickAddStep.AMOUNT, model.state.value.step)
      assertEquals(KHALED, model.state.value.selected?.id)
      assertNull(model.state.value.newPerson)
    }
  }

  @Test
  fun anArchivedMatchLeavesForTheTrash() = runBlocking {
    withTimeout(5_000) {
      val archived = contact(SARA, "سارة", "0599888777")
      val source =
          FakeSource(
              jobs,
              ledger().copy(archivedContacts = listOf(archived)),
          )
      val model = model(source)

      model.pickOnceLoaded(DeviceContact("سارة", listOf("0599888777")))

      assertTrue(model.state.value.openTrash)
      assertEquals(QuickAddStep.PICKER, model.state.value.step)
    }
  }

  @Test
  fun aDuplicatePhoneTypedInTheStepOffersTheExistingRecord() = runBlocking {
    withTimeout(5_000) {
      val model = model(FakeSource(jobs, ledger(contact(KHALED, "خالد", "0599123456"))))
      model.state.first { it.loaded }
      model.onQueryChange("خالد الثاني")
      model.addNewPerson()
      model.onNewPersonPhone("0599123456")
      model.confirmNewPerson(context)

      val step = model.state.value
      assertEquals(QuickAddStep.NEW_PERSON, step.step)
      assertEquals(KHALED, step.newPerson?.duplicate?.contactId)

      model.openDuplicate()
      assertEquals(QuickAddStep.AMOUNT, model.state.value.step)
      assertEquals(KHALED, model.state.value.selected?.id)
      assertNull(model.state.value.newPerson)
    }
  }

  @Test
  fun atThePersonLimitTheStepDoesNotOpen() = runBlocking {
    withTimeout(5_000) {
      val people = ledger(contact(KHALED, "خالد"), contact(SARA, "سارة", "0599000001"))
      val full = model(FakeSource(jobs, people, limit = 2))
      full.state.first { it.loaded }
      full.onQueryChange("منى")
      full.addNewPerson()
      assertEquals(QuickAddStep.PICKER, full.state.value.step)
      assertEquals("refused:contact_limit_reached", full.state.value.error)

      val room = model(FakeSource(jobs, people, limit = 3))
      room.state.first { it.loaded }
      room.onQueryChange("منى")
      room.addNewPerson()
      assertEquals(QuickAddStep.NEW_PERSON, room.state.value.step)

      val noLease = model(FakeSource(jobs, people, limit = null))
      noLease.state.first { it.loaded }
      noLease.onQueryChange("منى")
      noLease.addNewPerson()
      assertEquals(QuickAddStep.NEW_PERSON, noLease.state.value.step)
    }
  }

  /** منى, new, saved with a first Debt that is still inside [pending]'s undo window. */
  private suspend fun QuickAddViewModel.saveNewMona(pending: PendingEntries): String {
    state.first { it.loaded }
    onQueryChange("منى")
    addNewPerson()
    onNewPersonPhone("0599123456")
    confirmNewPerson(context)
    press("5")
    chooseNoNote()
    save(context)
    checkNotNull(pending.current.first { it != null })
    return checkNotNull(state.first { it.recentId != null }.recentId)
  }

  @Test
  fun aHeldNewPersonIsFoundByTheirName() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val source = FakeSource(jobs, ledger(contact(KHALED, "خالد")))
      val model = model(source, pending)
      val id = model.saveNewMona(pending)

      model.onQueryChange("مني")
      assertEquals(
          listOf(id),
          model.state.first { state -> state.people.none { it.id == KHALED } }.people.map { it.id },
      )
    }
  }

  @Test
  fun aHeldNewPersonsPhoneContactOpensThemAndNotASecondNewPerson() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val source = FakeSource(jobs, ledger(contact(KHALED, "خالد")))
      val id = model(source, pending).saveNewMona(pending)

      // «+» after another tab: a new Quick Add over the same undo window.
      val model = model(source, pending)
      model.pickOnceLoaded(DeviceContact("منى", listOf("0599123456")))
      assertEquals(QuickAddStep.AMOUNT, model.state.value.step)
      assertEquals(id, model.state.value.selected?.id)
      assertNull(model.state.value.newPerson)
    }
  }

  @Test
  fun aHeldNewPersonsPhoneTypedAgainIsADuplicate() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val source = FakeSource(jobs, ledger(contact(KHALED, "خالد")))
      val model = model(source, pending)
      val id = model.saveNewMona(pending)

      model.onQueryChange("منى أحمد")
      model.addNewPerson()
      model.onNewPersonPhone("0599123456")
      model.confirmNewPerson(context)
      assertEquals(QuickAddStep.NEW_PERSON, model.state.value.step)
      assertEquals(id, model.state.value.newPerson?.duplicate?.contactId)
    }
  }

  /** Undone, they were never created: a Debt on them would name nobody. */
  @Test
  fun anUndoneNewPersonIsNotFoundAgain() = runBlocking {
    withTimeout(5_000) {
      val pending = PendingEntries(60_000)
      val source = FakeSource(jobs, ledger(contact(KHALED, "خالد")))
      val model = model(source, pending)
      val id = model.saveNewMona(pending)
      model.requestRestart()

      assertTrue(pending.undo(checkNotNull(pending.current.value)))
      model.onQueryChange("منى")
      model.state.first { it.people.isEmpty() }
      model.clearQuery()
      val everyone = model.state.first { it.people.isNotEmpty() }.people
      assertFalse(everyone.any { it.id == id })
      model.pickPhoneContact(DeviceContact("منى", listOf("0599123456")))
      assertEquals(QuickAddStep.NEW_PERSON, model.state.value.step)
    }
  }

  private fun contact(id: String, name: String, phone: String = "0599000000") =
      ContactView(
          id = id,
          name = name,
          phone = phone,
          category = "",
          note = "",
          version = 1,
          pending = false,
          createdAt = Instant.parse("2026-09-01T00:00:00Z"),
          createdBy = "",
          operationId = "op-$id",
          kind = ContactKind.CUSTOMER,
      )

  private fun ledger(vararg contacts: ContactView) =
      LedgerView(
          contacts = contacts.toList(),
          archivedContacts = emptyList(),
          debts = emptyList(),
          payments = emptyList(),
          receivable = Cents.ZERO,
          payable = Cents.ZERO,
          confirmedReceivable = Cents.ZERO,
          confirmedPayable = Cents.ZERO,
          pendingContacts = 0,
          pendingDebts = 0,
          pendingPayments = 0,
          excludedOperations = emptySet(),
      )
}

private fun summaryOf(contact: ContactView) =
    ContactSummaryEntity(
        contactId = contact.id,
        name = contact.name,
        phone = contact.phone,
        kind = contact.kind,
        category = contact.category,
        pending = contact.pending,
        createdAt = contact.createdAt,
        net = 0,
        openReceivable = 0,
        openPayable = 0,
        earliestOpenDue = null,
        lastEntryAt = contact.createdAt,
        searchKey = PersonSearch.normalize(contact.name),
    )
