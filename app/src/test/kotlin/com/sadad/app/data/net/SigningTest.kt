package com.sadad.app.data.net

import com.sadad.app.data.crypto.Base64Url
import com.sadad.app.data.crypto.Der
import com.sadad.app.data.crypto.SoftwareSigner
import com.sadad.app.data.crypto.toPublicKey
import com.sadad.ledger.LedgerJson
import com.sadad.ledger.OperationsRequest
import com.sadad.ledger.ProofText
import com.sadad.ledger.ReceiptStatus
import java.security.Signature
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class SigningTest {
  @Test
  fun operationsSignsTheExactArabicBodyAndReadsEveryReceipt() = runTest {
    MockWebServer().use { server ->
      server.start()
      server.enqueue(MockResponse.Builder().body(envelope("receipts", receipts())).build())
      val signer = SoftwareSigner(INSTALLATION_ID)
      val batch =
          LedgerJson.decodeFromJsonElement(
              OperationsRequest.serializer(),
              fixture("operations").getValue("request"),
          )
      val result =
          LedgerApi(OkHttpClient(), server.url("/functions/v1/api").toString(), "publishable")
              .operations(SESSION, signer, batch.operations, recoveryPermit = "permit-id")
      assertEquals(3, result.size)
      assertEquals(ReceiptStatus.ACCEPTED, result[0].status)
      assertEquals(3L, result[2].sequence)
      assertEquals(EPOCH, result[2].epoch)
      val request = server.takeRequest()
      assertEquals("POST", request.method)
      assertEquals("permit-id", request.headers["x-sadad-recovery"])
      assertEquals(
          batch,
          LedgerJson.decodeFromString(OperationsRequest.serializer(), request.body!!.utf8()),
      )
      assertTrue(request.body!!.utf8().contains("أبو خالد"))
      verifyProof(request, signer, "/v1/mobile/operations")
    }
  }

  @Test
  fun changesSignsTheQueryAndAnEmptyBody() = runTest {
    MockWebServer().use { server ->
      server.start()
      server.enqueue(MockResponse.Builder().body(envelope("changes", changes())).build())
      val signer = SoftwareSigner(INSTALLATION_ID)
      val page =
          LedgerApi(OkHttpClient(), server.url("/functions/v1/api").toString(), "publishable")
              .changes(SESSION, signer, after = 1, limit = 200)
      assertEquals(3L, page.nextCursor)
      assertEquals(2, page.events.size)
      val request = server.takeRequest()
      assertEquals("/functions/v1/api/v1/mobile/changes?after=1&limit=200", request.target)
      assertEquals(0L, request.bodySize)
      verifyProof(request, signer, "/v1/mobile/changes?after=1&limit=200")
    }
  }

  @Test
  fun aWrongPhoneClockIsCorrectedFromTheRefusalsDateAndSignedOnceMore() = runTest {
    MockWebServer().use { server ->
      server.start()
      val serverNow = Instant.now().plus(Duration.ofHours(3)).truncatedTo(ChronoUnit.SECONDS)
      server.enqueue(refusedProof(serverNow))
      server.enqueue(
          MockResponse.Builder()
              .addHeader("Date", httpDate(serverNow))
              .body(envelope("changes", changes()))
              .build()
      )
      val signer = SoftwareSigner(INSTALLATION_ID)

      val page = api(server).changes(SESSION, signer, after = 1, limit = 200)

      assertEquals(3L, page.nextCursor)
      val first = server.takeRequest()
      val second = server.takeRequest()
      assertTrue(abs(signedTime(first) - System.currentTimeMillis()) < 60_000)
      assertTrue(abs(signedTime(second) - serverNow.toEpochMilli()) < 60_000)
      assertNotEquals(first.headers["x-sadad-nonce"], second.headers["x-sadad-nonce"])
      verifyProof(second, signer, "/v1/mobile/changes?after=1&limit=200")
    }
  }

  @Test
  fun aRefusedProofOnARightClockIsNotRetried() = runTest {
    MockWebServer().use { server ->
      server.start()
      server.enqueue(refusedProof(Instant.now()))

      val refused = runCatching {
        api(server).changes(SESSION, SoftwareSigner(INSTALLATION_ID), after = 1, limit = 200)
      }

      assertEquals("invalid_proof", (refused.exceptionOrNull() as ApiException).code)
      assertEquals(1, server.requestCount)
    }
  }

  @Test
  fun aRetriedProofThatIsAlsoRefusedIsNotSentAThirdTime() = runTest {
    MockWebServer().use { server ->
      server.start()
      val serverNow = Instant.now().plus(Duration.ofHours(3)).truncatedTo(ChronoUnit.SECONDS)
      server.enqueue(refusedProof(serverNow))
      server.enqueue(refusedProof(serverNow))
      val signer = SoftwareSigner(INSTALLATION_ID)

      val refused = runCatching {
        api(server).changes(SESSION, signer, after = 1, limit = 200)
      }

      assertEquals("invalid_proof", (refused.exceptionOrNull() as ApiException).code)
      assertEquals(2, server.requestCount)
      val first = server.takeRequest()
      val second = server.takeRequest()
      assertTrue(abs(signedTime(second) - serverNow.toEpochMilli()) < 60_000)
      assertNotEquals(first.headers["x-sadad-nonce"], second.headers["x-sadad-nonce"])
      verifyProof(second, signer, "/v1/mobile/changes?after=1&limit=200")
    }
  }

  @Test
  fun aPhoneAheadOfTheServerIsCorrectedFromTheRefusalsDateToo() = runTest {
    MockWebServer().use { server ->
      server.start()
      val serverNow = Instant.now().minus(Duration.ofHours(3)).truncatedTo(ChronoUnit.SECONDS)
      server.enqueue(refusedProof(serverNow))
      server.enqueue(okChanges(serverNow))
      val signer = SoftwareSigner(INSTALLATION_ID)

      val page = api(server).changes(SESSION, signer, after = 1, limit = 200)

      assertEquals(3L, page.nextCursor)
      val first = server.takeRequest()
      val second = server.takeRequest()
      assertTrue(abs(signedTime(first) - System.currentTimeMillis()) < 60_000)
      assertTrue(abs(signedTime(second) - serverNow.toEpochMilli()) < 60_000)
      verifyProof(second, signer, "/v1/mobile/changes?after=1&limit=200")
    }
  }

  @Test
  fun aRefusalWithoutAUsableDateHeaderIsNotRetried() = runTest {
    for (date in listOf(null, "not-a-date")) {
      MockWebServer().use { server ->
        server.start()
        server.enqueue(refusedProofHeader(date))

        val refused = runCatching {
          api(server).changes(SESSION, SoftwareSigner(INSTALLATION_ID), after = 1, limit = 200)
        }

        assertEquals("invalid_proof", (refused.exceptionOrNull() as ApiException).code)
        assertEquals(1, server.requestCount)
      }
    }
  }

  @Test
  fun theOffsetFromARefusalIsKeptForLaterCalls() = runTest {
    MockWebServer().use { server ->
      server.start()
      val serverNow = Instant.now().plus(Duration.ofHours(3)).truncatedTo(ChronoUnit.SECONDS)
      server.enqueue(refusedProof(serverNow))
      server.enqueue(okChanges(serverNow))
      server.enqueue(okChanges(serverNow))
      val signer = SoftwareSigner(INSTALLATION_ID)
      val ledger = api(server)

      ledger.changes(SESSION, signer, after = 1, limit = 200)
      ledger.changes(SESSION, signer, after = 1, limit = 200)

      assertEquals(3, server.requestCount)
      server.takeRequest()
      server.takeRequest()
      val third = server.takeRequest()
      assertTrue(abs(signedTime(third) - serverNow.toEpochMilli()) < 60_000)
      verifyProof(third, signer, "/v1/mobile/changes?after=1&limit=200")
    }
  }

  private fun api(server: MockWebServer) =
      LedgerApi(OkHttpClient(), server.url("/functions/v1/api").toString(), "publishable")

  private fun httpDate(time: Instant): String =
      DateTimeFormatter.RFC_1123_DATE_TIME.format(time.atOffset(ZoneOffset.UTC))

  private fun okChanges(serverNow: Instant): MockResponse =
      MockResponse.Builder()
          .addHeader("Date", httpDate(serverNow))
          .body(envelope("changes", changes()))
          .build()

  private fun refusedProof(serverNow: Instant): MockResponse =
      MockResponse.Builder()
          .code(401)
          .addHeader("Date", httpDate(serverNow))
          .body("""{"ok":false,"code":"invalid_proof","message":"x"}""")
          .build()

  private fun refusedProofHeader(date: String?): MockResponse =
      MockResponse.Builder()
          .code(401)
          .apply { if (date != null) addHeader("Date", date) }
          .body("""{"ok":false,"code":"invalid_proof","message":"x"}""")
          .build()

  private fun signedTime(request: RecordedRequest): Long =
      request.headers["x-sadad-time"]!!.toLong()

  private fun verifyProof(request: RecordedRequest, signer: SoftwareSigner, route: String) {
    assertEquals("publishable", request.headers["apikey"])
    assertEquals("Bearer access-token", request.headers["Authorization"])
    assertEquals(INSTALLATION_ID, request.headers["x-sadad-installation"])
    val time = request.headers["x-sadad-time"]!!
    assertTrue(time.matches(Regex("[0-9]{13}")))
    UUID.fromString(request.headers["x-sadad-nonce"]!!)
    val proof =
        ProofText.of(
            request.method,
            route,
            request.body?.utf8().orEmpty(),
            time.toLong(),
            request.headers["x-sadad-nonce"]!!,
            INSTALLATION_ID,
        )
    val verifier = Signature.getInstance("SHA256withECDSA")
    verifier.initVerify(signer.publicKey.toPublicKey())
    verifier.update(proof.toByteArray())
    assertTrue(verifier.verify(Der.toDer(Base64Url.decode(request.headers["x-sadad-signature"]!!))))
  }
}
