package com.cuppa.coffee.data.sync

import com.cuppa.coffee.core.backup.LibraryRecord
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.sync.mergeForArrival
import com.cuppa.coffee.core.validation.validateCustomRecipe
import com.cuppa.coffee.data.repository.LibraryRepository
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * Pull, merge, write and push against the account's single library row.
 *
 * The row's `revision` is the guard: a write carries the revision it was built
 * on, the server refuses a stale one, and the cycle is retried once after a
 * fresh pull. A failure never changes the device library — only a successful
 * merge is written, through the revision-checked repository.
 */
class LibrarySync(
    private val transport: HttpTransport,
    private val baseUrl: String,
    private val anonKey: String,
    private val sessions: SessionProvider,
    private val library: LibraryRepository,
    private val curatedIds: suspend () -> List<String>,
    private val state: SyncStateStore,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
) {

    private val auth = SupabaseAuth(transport, baseUrl, anonKey, sleep)

    val configured: Boolean
        get() = baseUrl.isNotBlank() && anonKey.isNotBlank()

    /** Sign-in and app start: pull, merge silently, write locally, then push. */
    suspend fun syncOnArrival(): SyncStatus {
        if (!configured) return SyncStatus.UNAVAILABLE
        val session = sessions.session() ?: return SyncStatus.SIGNED_OUT

        var pulled = when (val first = pull(session)) {
            is Pull.Failed -> return first.status
            is Pull.Ok -> first.remote
        }

        repeat(2) { attempt ->
            val merged = when (val merged = mergeAndWrite(pulled)) {
                null -> return lastStatus
                else -> merged
            }
            when (val pushed = push(session, pulled, merged)) {
                Push.Accepted -> return SyncStatus.SYNCED
                is Push.Stopped -> return pushed.status
                Push.Refused -> if (attempt == 0) {
                    pulled = when (val again = pull(session)) {
                        is Pull.Failed -> return again.status
                        is Pull.Ok -> again.remote
                    }
                }
            }
        }
        return SyncStatus.NOT_ON_ACCOUNT
    }

    /**
     * The hook after a local save, delete or favourite change. It never changes
     * the device library; a refused push is a status the next sync resolves.
     */
    suspend fun pushAfterLocalWrite(): SyncStatus {
        if (!configured) return SyncStatus.UNAVAILABLE
        val session = sessions.session() ?: return SyncStatus.SIGNED_OUT
        val stored = state.read()
        if (!stored.hasAccountCopy) return syncOnArrival()

        val local = when (val read = library.readLibrary()) {
            is Result.Fail -> return SyncStatus.NOT_ON_ACCOUNT
            is Result.Ok -> read.value
        }
        val record = LibraryRecord(local.revision, local.recipes, local.favoriteIds)
        val remote = Remote(
            revision = stored.remoteRevision,
            record = LibraryRecord(stored.remoteRevision, emptyList(), emptyList()),
            hasRow = true,
        )
        return when (val pushed = push(session, remote, record)) {
            Push.Accepted -> SyncStatus.SYNCED
            is Push.Stopped -> pushed.status
            Push.Refused -> SyncStatus.NOT_ON_ACCOUNT
        }
    }

    /** Sign out: drop the device's tokens and leave its recipes alone. */
    suspend fun signOut() {
        val session = sessions.session()
        sessions.clear()
        if (configured && session != null) auth.signOut(session.accessToken)
    }

    /** Set by the last failure so the caller reports the real reason. */
    private var lastStatus: SyncStatus = SyncStatus.OFFLINE

    // ---- device -------------------------------------------------------------

    private suspend fun deviceRecord(): LibraryRecord? =
        when (val read = library.readLibrary()) {
            is Result.Fail -> null
            is Result.Ok -> LibraryRecord(read.value.revision, read.value.recipes, read.value.favoriteIds)
        }

    // ---- pull ---------------------------------------------------------------

    private sealed interface Pull {
        data class Ok(val remote: Remote) : Pull
        data class Failed(val status: SyncStatus) : Pull
    }

    /** The account copy plus the revision a write must be built on. */
    private data class Remote(
        val revision: Long,
        val record: LibraryRecord,
        val hasRow: Boolean,
    )

    private suspend fun pull(session: AccountSession): Pull {
        val reply = when (val outcome = call(session, readRequest(session))) {
            Outcome.Offline -> return Pull.Failed(SyncStatus.OFFLINE)
            Outcome.Unauthorized -> return Pull.Failed(SyncStatus.SIGNED_OUT)
            is Outcome.Reply -> outcome
        }
        if (reply.status !in 200..299) {
            lastStatus = if (reply.status == 401) SyncStatus.SIGNED_OUT else SyncStatus.NOT_ON_ACCOUNT
            return Pull.Failed(lastStatus)
        }

        val rows = runCatching { JSON.parseToJsonElement(reply.body).jsonArray }.getOrNull()
        val row = rows?.firstOrNull() as? JsonObject
            ?: return Pull.Ok(
                Remote(0, LibraryRecord(0, emptyList(), emptyList()), hasRow = false),
            )

        val revision = (row["revision"] as? JsonPrimitive)?.longOrNull
            ?: return Pull.Failed(SyncStatus.NOT_ON_ACCOUNT)
        val stored = row["library"] as? JsonObject
            ?: return Pull.Failed(SyncStatus.NOT_ON_ACCOUNT)

        val wires = stored["recipes"] as? JsonArray
            ?: return Pull.Failed(SyncStatus.NOT_ON_ACCOUNT)
        val recipes = mutableListOf<CustomRecipe>()
        wires.forEach { element ->
            // A record this build cannot validate refuses the pull rather than
            // being dropped, so a newer app's recipe never silently disappears.
            when (val valid = runCatching { validateCustomRecipe(element) }.getOrNull()) {
                is Result.Ok -> recipes.add(valid.value)
                else -> return Pull.Failed(SyncStatus.NOT_ON_ACCOUNT)
            }
        }
        val favorites = (stored["favoriteIds"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content }
            ?: return Pull.Failed(SyncStatus.NOT_ON_ACCOUNT)

        return Pull.Ok(Remote(revision, LibraryRecord(revision, recipes, favorites), hasRow = true))
    }

    private fun readRequest(session: AccountSession) = HttpRequest(
        method = "GET",
        url = "$baseUrl/rest/v1/cuppa_library?select=library,revision",
        headers = headers(session),
    )

    // ---- merge --------------------------------------------------------------

    private suspend fun mergeAndWrite(pulled: Remote): LibraryRecord? {
        val local = deviceRecord() ?: return null
        val stored = state.read()

        val merge = when (
            val plan = mergeForArrival(local, pulled.record, stored.syncedIds, curatedIds())
        ) {
            is Result.Fail -> {
                lastStatus = SyncStatus.NOT_ON_ACCOUNT
                return null
            }

            is Result.Ok -> plan.value
        }

        if (library.applyImport(merge.preview, local.revision) is Result.Fail) {
            lastStatus = SyncStatus.NOT_ON_ACCOUNT
            return null
        }
        return merge.preview.merged
    }

    // ---- push ---------------------------------------------------------------

    private sealed interface Push {
        data object Accepted : Push
        data object Refused : Push
        data class Stopped(val status: SyncStatus) : Push
    }

    private suspend fun push(
        session: AccountSession,
        remote: Remote,
        record: LibraryRecord,
    ): Push {
        val revision = remote.revision + 1
        val request = if (remote.hasRow) {
            HttpRequest(
                method = "PATCH",
                url = "$baseUrl/rest/v1/cuppa_library?revision=eq.${remote.revision}",
                headers = headers(session) + RETURN_REPRESENTATION,
                body = payload(record, revision),
            )
        } else {
            HttpRequest(
                method = "POST",
                url = "$baseUrl/rest/v1/cuppa_library",
                headers = headers(session) + RETURN_REPRESENTATION,
                // The insert names its own owner. The table is meant to fill `user_id`
                // from `auth.uid()`, but a table created without that default refuses the
                // row, and the policy still decides ownership either way.
                body = payload(record, revision, session.userId),
            )
        }

        val reply = when (val outcome = call(session, request)) {
            Outcome.Offline -> return Push.Stopped(SyncStatus.OFFLINE)
            Outcome.Unauthorized -> return Push.Stopped(SyncStatus.SIGNED_OUT)
            is Outcome.Reply -> outcome
        }
        if (reply.status !in 200..299) {
            lastStatus = if (reply.status == 401) SyncStatus.SIGNED_OUT else SyncStatus.NOT_ON_ACCOUNT
            return Push.Stopped(lastStatus)
        }

        // With `return=representation`, an empty array means the revision guard
        // matched no row: the write was refused, not applied.
        val rows = runCatching { JSON.parseToJsonElement(reply.body).jsonArray }.getOrNull()
        if (rows != null && rows.isEmpty()) return Push.Refused

        val returned = rows?.firstOrNull() as? JsonObject
        val accepted = (returned?.get("revision") as? JsonPrimitive)?.longOrNull ?: revision

        state.write(
            SyncState(
                syncedIds = record.recipes.mapTo(HashSet()) { it.wire.id },
                remoteRevision = accepted,
                hasAccountCopy = true,
            ),
        )
        return Push.Accepted
    }

    private fun payload(record: LibraryRecord, revision: Long, userId: String? = null): String {
        val wires = record.recipes.joinToString(",") {
            JSON.encodeToString(RecipeWire.serializer(), it.wire)
        }
        val favorites = record.favoriteIds.joinToString(",") { "\"$it\"" }
        val owner = userId?.takeIf { it.isNotBlank() }
            ?.let { """"user_id":"${it.replace("\\", "\\\\").replace("\"", "\\\"")}",""" }
            .orEmpty()
        return """{$owner"library":{"recipes":[$wires],"favoriteIds":[$favorites]},"revision":$revision}"""
    }

    // ---- auth ---------------------------------------------------------------

    private sealed interface Outcome {
        data class Reply(val status: Int, val body: String) : Outcome
        data object Offline : Outcome
        data object Unauthorized : Outcome
    }

    /** One request; a 401 refreshes the session once, then signs out when refused. */
    private suspend fun call(session: AccountSession, request: HttpRequest): Outcome {
        val first = when (val outcome = transport.call(request)) {
            HttpOutcome.Offline -> return Outcome.Offline
            is HttpOutcome.Reply -> outcome
        }
        if (first.status != 401) return Outcome.Reply(first.status, first.body)

        return when (val refreshed = auth.refresh(session.refreshToken)) {
            HttpOutcome.Offline -> Outcome.Offline
            is AuthOutcome.SignedIn -> {
                sessions.replace(refreshed.session)
                when (
                    val again = transport.call(
                        request.copy(
                            headers = request.headers +
                                ("Authorization" to "Bearer ${refreshed.session.accessToken}"),
                        ),
                    )
                ) {
                    HttpOutcome.Offline -> Outcome.Offline
                    is HttpOutcome.Reply -> Outcome.Reply(again.status, again.body)
                }
            }

            // A rate limit is a wait, not a refusal: keep the session and try again later.
            AuthOutcome.RateLimited -> Outcome.Offline

            else -> {
                sessions.clear()
                Outcome.Unauthorized
            }
        }
    }

    private fun headers(session: AccountSession): Map<String, String> = mapOf(
        "apikey" to anonKey,
        "Authorization" to "Bearer ${session.accessToken}",
        "Accept" to "application/json",
        "Content-Type" to "application/json",
    )

    private companion object {
        val RETURN_REPRESENTATION = mapOf("Prefer" to "return=representation")
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
