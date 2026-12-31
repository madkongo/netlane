package com.babapps.netlane.core.engine

import com.babapps.netlane.core.dns.DnsCache
import com.babapps.netlane.core.dns.DnsQuestion
import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.store.DebugLog
import com.babapps.netlane.core.upstream.Upstream
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.cancellation.CancellationException

/** What happened to one query: shown in the log and counted for the "apps identified" figure. */
data class QueryEvent(
    val timeMs: Long,
    val uid: Int?,
    val packages: List<String>,
    val name: String,
    val type: Int,
    val profileId: String,
    val latencyMs: Long,
    val rcode: Int,
    val fromCache: Boolean,
    val error: String?,
    /** Set when [profileId] answered because this server (the app's choice) was failing. */
    val backupFor: String? = null,
    /** [error] for the debug log, or why [backupFor] was passed over: never names a server. Not stored. */
    val errorKind: String? = null,
)

class Resolution(val response: ByteArray, val event: QueryEvent)

/** Answers one query: pick the app's server, try its cache, else ask the server; any failure becomes SERVFAIL. */
class DnsEngine(
    private val upstreamFor: (String) -> Upstream?,
    private val cache: DnsCache,
    private val timeoutMs: Long = 4_000,
    private val clock: () -> Long = System::currentTimeMillis,
    private val health: ServerHealth = ServerHealth(clock),
) {
    @Volatile
    var ruleBook: RuleBook = RuleBook.from(AppConfig(), setOf(BuiltInServers.DEFAULT_ID))

    suspend fun resolve(query: ByteArray, uid: Int?, packages: List<String>): Resolution? {
        if (DnsWire.isResponse(query)) return null
        val question = DnsWire.question(query) ?: return null
        val book = ruleBook
        val profileId = book.profileFor(packages)
        val started = clock()
        if (profileId == RuleBook.BLOCKED) {
            val response = DnsWire.errorResponse(query, DnsWire.RCODE_NXDOMAIN)
            val event = QueryEvent(
                timeMs = started, uid = uid, packages = packages, name = question.name, type = question.type,
                profileId = RuleBook.BLOCKED, latencyMs = 0, rcode = DnsWire.RCODE_NXDOMAIN, fromCache = false, error = null,
            )
            return Resolution(response, event)
        }
        val cached = cache.get(profileId, question)
        val outcome = if (cached != null) Outcome(cached, profileId, null) else ask(profileId, book, query, question)
        val answer = outcome.answer
        val response = if (answer == null) DnsWire.servfail(query) else DnsWire.withId(capped(answer, book), DnsWire.id(query))
        val event = QueryEvent(
            timeMs = started, uid = uid, packages = packages, name = question.name, type = question.type,
            profileId = outcome.serverId, latencyMs = clock() - started, rcode = DnsWire.rcode(response),
            fromCache = cached != null, error = outcome.error, errorKind = outcome.errorKind,
            backupFor = profileId.takeIf { it != outcome.serverId },
        )
        return Resolution(response, event)
    }

    private class Outcome(val answer: ByteArray?, val serverId: String, val error: String?, val errorKind: String? = error)

    /**
     * Ask the app's server, or a backup while it is marked down. A quick failure (refused, reset, blocked) is
     * retried once on a backup; a timeout is not, as the app has already waited.
     */
    private suspend fun ask(profileId: String, book: RuleBook, query: ByteArray, question: DnsQuestion): Outcome {
        val primary = profileId.takeIf { upstreamFor(it) != null } ?: book.defaultProfileId
        if (upstreamFor(primary) == null) return Outcome(null, profileId, "no server for $profileId", errorKind = "no such server")
        val backups = book.backupsFor(primary).filter { upstreamFor(it) != null }
        val first = if (health.isDown(primary)) backups.firstOrNull { !health.isDown(it) } ?: primary else primary
        val attempt = tryServer(first, query, question)
        val passedOver = when {
            primary != profileId -> "can't be used"
            first != primary -> "marked down"
            else -> null
        }
        if (attempt.answer != null || attempt.timedOut) return attempt.outcome(cacheKey = profileId, passedOver)
        val second = backups.firstOrNull { it != first && !health.isDown(it) } ?: return attempt.outcome(cacheKey = profileId, passedOver)
        return tryServer(second, query, question).outcome(cacheKey = profileId, attempt.errorKind)
    }

    private inner class Attempt(val serverId: String, val answer: ByteArray?, val error: String?, val timedOut: Boolean, val errorKind: String? = error) {
        /** [passedOver]: what was wrong with the server before this one. */
        fun outcome(cacheKey: String, passedOver: String?): Outcome {
            answer?.let { a -> cache.put(cacheKey, DnsWire.question(a) ?: return@let, a) }
            return Outcome(answer, serverId, error, listOfNotNull(passedOver, errorKind).joinToString(", then ").ifEmpty { null })
        }
    }

    private suspend fun tryServer(id: String, query: ByteArray, question: DnsQuestion): Attempt {
        val upstream = upstreamFor(id) ?: return Attempt(id, null, "no server for $id", timedOut = false, errorKind = "no such server")
        val answer = try {
            withTimeout(timeoutMs) { upstream.exchange(query) }
        } catch (e: TimeoutCancellationException) {
            health.failed(id)
            return Attempt(id, null, "timed out after $timeoutMs ms", timedOut = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            health.failed(id)
            return Attempt(id, null, e.message ?: e.javaClass.simpleName, timedOut = false, errorKind = DebugLog.headline(e))
        }
        if (answer.size < 12 || !DnsWire.isResponse(answer) || DnsWire.question(answer) != question) {
            return Attempt(id, null, "server sent an answer that doesn't match the question", timedOut = false)
        }
        health.succeeded(id)
        return Attempt(id, answer, null, timedOut = false)
    }

    private fun capped(answer: ByteArray, book: RuleBook): ByteArray =
        if (book.capTtl) DnsWire.rewriteTtls(answer) { minOf(it, book.ttlCapSeconds) } ?: answer else answer

    fun clearCache() = cache.clear()
}
