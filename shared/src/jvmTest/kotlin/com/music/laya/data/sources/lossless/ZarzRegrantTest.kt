package com.music.laya.data.sources.lossless

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.serialization.json.buildJsonObject

/**
 * A 428 VERIFY_REQUIRED on a download, from a broker that still grants this install a session without a
 * captcha, must not drop the session; one that answers with a challenge must. A retry carries a fresh ticket.
 */
class ZarzRegrantTest {

    @Test
    fun repeatedLookupsShareOnlySuccessfulLiveLinks() = runBlocking {
        var time = 1000L
        val cache = BrokerStreams("test") { time }
        var calls = 0
        suspend fun lookup(id: String) = cache.get(id) {
            calls++
            LosslessStream("https://example.invalid/$id", com.music.laya.data.sources.StreamFormat(codec = "flac"))
        }
        lookup("a")
        time += 15000
        lookup("a")
        assertEquals(1, calls)
        lookup("b")
        assertEquals(2, calls)
        time += 21000
        lookup("a")
        assertEquals(3, calls)
        cache.clear()
        lookup("a")
        assertEquals(4, calls)
        lookup("short?exp=40")
        lookup("short?exp=40")
        assertEquals(6, calls)
        assertEquals(null, cache.get("missing") { null })
        assertTrue(lookup("missing") != null)
    }

    @Test
    fun concurrentCallersShareOneLookup() = runBlocking {
        val cache = BrokerStreams("test")
        val count = AtomicInteger()
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        suspend fun lookup() = cache.get("same") {
            count.incrementAndGet()
            release.await()
            LosslessStream("https://example.invalid/a", com.music.laya.data.sources.StreamFormat(codec = "flac"))
        }
        val a = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { lookup() }
        val b = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { lookup() }
        release.complete(Unit)
        assertEquals(a.await(), b.await())
        assertEquals(1, count.get())
    }

    private val store = mutableMapOf<String, String?>()

    @Test
    fun completedLinkGetsFullHandoffWindow() = runBlocking {
        var time = 0L
        var requests = 0
        val cache = BrokerStreams("slow") { time }
        suspend fun lookup() = cache.get("same") {
            requests++
            time += 10_000
            LosslessStream("https://example.invalid/song", com.music.laya.data.sources.StreamFormat(codec = "flac"))
        }
        lookup()
        time += 26_624
        lookup()
        assertEquals(1, requests)
        time += 8_376
        lookup()
        assertEquals(2, requests)
    }

    @Test
    fun retryAfterFormats() {
        assertEquals(121_000L, retryDeadline("120", 1000L))
        assertEquals(61_000L, retryDeadline(null, 1000L))
        assertEquals(61_000L, retryDeadline("-2", 1000L))
        assertEquals(120_000L, retryDeadline("Thu, 01 Jan 1970 00:02:00 GMT", 1000L))
    }

    @Test
    fun rateLimitPreservesAuthenticationAndIsProviderScoped() = broker(true) { base, downloads, _ ->
        held("limited")
        held("other")
        val session = ZarzSession("limited@1", base) { "test" }
        val other = ZarzSession("other@1", base) { "test" }
        runBlocking {
            repeat(2) {
                assertIs<ProviderLimited>(runCatching { session.get("/limited") }.exceptionOrNull())
            }
            assertEquals(1, downloads.get())
            assertTrue(session.verified.value)
            assertFalse(session.expired.value)
            other.checkLimit()
        }
    }

    private fun broker(grantsAgain: Boolean, block: (base: String, downloads: AtomicInteger, tickets: MutableList<String>) -> Unit) {
        LosslessStore.read = { store[it] }
        LosslessStore.write = { k, v -> store[k] = v }
        store.clear()
        val downloads = AtomicInteger()
        val tickets = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun reply(ex: com.sun.net.httpserver.HttpExchange, code: Int, body: String) {
            val bytes = body.toByteArray()
            ex.sendResponseHeaders(code, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.createContext("/limited") { ex ->
            downloads.incrementAndGet()
            ex.responseHeaders.add("Retry-After", "120")
            reply(ex, 429, "{}")
        }
        server.createContext("/dl/tid") { ex ->
            tickets += ex.requestHeaders.getFirst("X-Zarz-Ticket").orEmpty()
            if (downloads.incrementAndGet() == 1) reply(ex, 428, """{"code":"VERIFY_REQUIRED","error":"VERIFY_REQUIRED"}""")
            else reply(ex, 200, """{"ok":true}""")
        }
        val refusals = AtomicInteger()
        server.createContext("/dl/stale") { ex ->
            if (refusals.incrementAndGet() <= 2) reply(ex, 401, """{"code":"SESSION_INVALID","error":"SESSION_INVALID"}""")
            else reply(ex, 200, """{"ok":true}""")
        }
        server.createContext("/bootstrap") { ex ->
            reply(
                ex, 200,
                if (grantsAgain) """{"session_id":"s2","session_secret":"k2","expires_at":"2999-01-01T00:00:00Z"}"""
                else """{"challenge_url":"https://example.invalid/challenge"}""",
            )
        }
        server.createContext("/session/refresh") { ex ->
            ex.requestBody.use { it.readBytes() }
            reply(ex, 200, """{"session_secret":"rotated","expires_at":"2999-01-01T00:00:00Z"}""")
        }
        server.createContext("/unavailable/bootstrap") { ex -> reply(ex, 503, "{}") }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}", downloads, tickets)
        } finally {
            server.stop(0)
            LosslessStore.read = { null }
            LosslessStore.write = { _, _ -> }
        }
    }

    @Test
    fun unchangedExpiryIsNotAnExtensionButRotatedCredentialsAreKept() = broker(true) { base, _, _ ->
        held("same")
        val session = ZarzSession("same@1", base) { "test" }
        assertTrue(runBlocking { session.renewNow() } == null)
        assertTrue(session.verified.value)
        assertEquals("unchanged", session.events.value.first().second)
        assertTrue(store["zarz_session_same"].orEmpty().contains("rotated"))
    }

    @Test
    fun extensionUsesServerTime() = broker(true) { base, _, _ ->
        held("extend")
        store["zarz_session_extend"] = store["zarz_session_extend"]!!.replace("2999", "2998")
        val session = ZarzSession("extend@1", base) { "test" }
        val before = session.expiresAtMs.value!!
        assertTrue(runBlocking { session.renewNow() }!! > before)
        assertEquals("renewed", session.events.value.first().second)
    }

    @Test
    fun unavailableBootstrapPreservesRecordAndDoesNotDemandVerification() = broker(true) { base, _, _ ->
        ranOut("offline")
        val before = store["zarz_session_offline"]
        val session = ZarzSession("offline@1", "$base/unavailable") { "test" }
        runBlocking { session.renewOrCheck() }
        assertFalse(session.expired.value)
        assertEquals(before, store["zarz_session_offline"])
        assertEquals("retry", session.events.value.first().second)
        session.base = base
        assertTrue(runBlocking { session.renewNow() } != null)
    }

    @Test
    fun challengeSurvivesRestartUntilUserTurnsOff() = broker(false) { base, _, _ ->
        ranOut("pending")
        val session = ZarzSession("pending@1", base) { "test" }
        runBlocking { session.renewOrCheck() }
        val restored = ZarzSession("pending@1", base) { "test" }
        assertTrue(restored.expired.value)
        restored.forget()
        assertFalse(ZarzSession("pending@1", base) { "test" }.expired.value)
    }

    private fun held(name: String) {
        store["zarz_session_$name"] = """{"install_id":"i","session_id":"s1","session_secret":"k1","expires_at":"2999-01-01T00:00:00Z"}"""
    }

    @Test
    fun regrantedSessionIsKeptAndRetriedWithFreshTicket() = broker(grantsAgain = true) { base, downloads, tickets ->
        held("regrant-yes")
        val session = ZarzSession("regrant-yes@1", base) { "test" }
        var n = 0
        val result = runBlocking { session.post("/dl/tid", buildJsonObject {}) { mapOf("X-Zarz-Ticket" to "t${++n}") } }
        assertEquals("true", result["ok"].toString())
        assertEquals(2, downloads.get())
        assertEquals(listOf("t1", "t2"), tickets)
        assertTrue(session.verified.value)
        assertFalse(session.expired.value)
        assertTrue(store["zarz_session_regrant-yes"]!!.contains("\"s2\""))
    }

    @Test
    fun challengeDropsSession() = broker(grantsAgain = false) { base, downloads, _ ->
        held("regrant-no")
        val session = ZarzSession("regrant-no@1", base) { "test" }
        val refused = runBlocking { runCatching { session.post("/dl/tid", buildJsonObject {}) }.exceptionOrNull() }
        assertIs<VerificationRequired>(refused)
        assertEquals(1, downloads.get())
        assertEquals("verify428", session.reason.value)
        assertEquals("verify428", ZarzSession("regrant-no@1", base) { "test" }.reason.value)
        assertFalse(session.verified.value)
        assertTrue(session.expired.value)
    }

    private fun ranOut(name: String) {
        store["zarz_session_$name"] = """{"install_id":"i","session_id":"s1","session_secret":"k1","expires_at":"2000-01-01T00:00:00Z"}"""
    }

    @Test
    fun sessionPastItsEndIsGrantedAgainBeforeAnyLoss() = broker(grantsAgain = true) { base, _, _ ->
        ranOut("ranout-yes")
        val session = ZarzSession("ranout-yes@1", base) { "test" }
        session.reload()
        assertTrue(session.verified.value, "held until the broker has been asked")
        runBlocking { session.renewOrCheck() }
        assertTrue(session.verified.value)
        assertFalse(session.expired.value)
        assertTrue(store["zarz_session_ranout-yes"]!!.contains("\"s2\""))
    }

    @Test
    fun sessionPastItsEndIsLostWhenTheBrokerWantsItsCaptcha() = broker(grantsAgain = false) { base, _, _ ->
        ranOut("ranout-no")
        val session = ZarzSession("ranout-no@1", base) { "test" }
        val refused = runBlocking { runCatching { session.post("/dl/tid", buildJsonObject {}) }.exceptionOrNull() }
        assertIs<VerificationRequired>(refused)
        assertFalse(session.verified.value)
        assertTrue(session.expired.value)
    }

    @Test
    fun sessionInvalidTwiceIsBootstrappedNotDropped() = broker(grantsAgain = true) { base, _, _ ->
        held("stale")
        val session = ZarzSession("stale@1", base) { "test" }
        val result = runBlocking { session.post("/dl/stale", buildJsonObject {}) }
        assertEquals("true", result["ok"].toString())
        assertTrue(session.verified.value)
        assertFalse(session.expired.value)
    }
}
