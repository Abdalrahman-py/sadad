package com.sadad.app.data.net

import com.sadad.ledger.LedgerJson
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request

internal val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

/** No server body (which may contain credentials) is included in the exception message. */
class ApiException(val status: Int, val code: String) :
    Exception("API request failed (HTTP $status)")

internal class ApiTransport(private val client: OkHttpClient, private val publishableKey: String) {
  /**
   * Server time minus phone time, from the last response's `Date` header. The server accepts a
   * proof only within 5 minutes of its own clock, so a phone with a wrong date signs with this.
   */
  @Volatile private var clockOffsetMs = 0L

  suspend fun json(request: Request): JsonObject =
      withContext(Dispatchers.IO) {
        val offset = clockOffsetMs
        try {
          send(request)
        } catch (refused: ApiException) {
          // The refusal's Date header just corrected a wrong phone clock: sign once more with it.
          val corrected = abs(clockOffsetMs - offset) >= RETRY_SKEW_MS
          if (refused.code != "invalid_proof" || !corrected) throw refused
          send(request)
        }
      }

  private fun send(request: Request): JsonObject {
    val outgoing =
        SigningInterceptor.intercept(
            request.newBuilder().header("apikey", publishableKey).build(),
            System.currentTimeMillis() + clockOffsetMs,
        )
    return client.newCall(outgoing).execute().use { response ->
      response.headers.getDate("Date")?.let { clockOffsetMs = it.time - System.currentTimeMillis() }
      val raw = response.body.string()
      val json =
          try {
            if (raw.isBlank()) buildJsonObject {} else LedgerJson.parseToJsonElement(raw).jsonObject
          } catch (_: RuntimeException) {
            throw ApiException(response.code, "temporary_service_failure")
          }
      if (!response.isSuccessful) {
        val code =
            (json["code"] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: "temporary_service_failure"
        throw ApiException(response.code, code)
      }
      json
    }
  }

  private companion object {
    /** Well inside the server's 5-minute window, well above the header's 1-second rounding. */
    const val RETRY_SKEW_MS = 60_000L
  }
}
