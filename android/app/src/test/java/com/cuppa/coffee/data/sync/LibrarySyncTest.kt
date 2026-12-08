package com.cuppa.coffee.data.sync

import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.RecipeWire
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pull, merge, write and push, plus the one re-pull retry after a stale write.
 * Every request is scripted, so the tests pin the wire shape and the outcome.
 */
class LibrarySyncTest {

    private val url = "https://example.supabase.co"
    private val key = "test-anon-key"

    private fun recipe(id: String, updatedAt: String, title: String = id): CustomRecipe = CustomRecipe(
        RecipeWire(
            id = id,
            title = title,
            summary = "A short note.",
            category = com.cuppa.coffee.core.model.Category.ESPRESSO,
            temperature = com.cuppa.coffee.core.model.Temperature.HOT,
            doseGrams = 18.0,
            method = com.cuppa.coffee.core.model.MethodWire(
                waterTempCelsius = 93,
                yieldGrams = 36.0,
                shotTargetSeconds = 28,
            ),
            preparation = listOf("Prepare."),
            assembly = listOf("Serve."),
            createdAt = "2026-01-01T00:00:00.000Z",
            updatedAt = updatedAt,
        ),
    )

    private fun id(n: Int): String = "custom-" + n.toString(16).padStart(8, '0') +
        "-0000-4000-8000-" + n.toString(16).padStart(12, '0')

    private fun rowBody(recipes: List<CustomRecipe>, favorites: List<String>, revision: Long): String {
        val wires = recipes.joinToString(",") { wireJson(it) }
        val favs = favorites.joinToString(",") { "\"$it\"" }
        return """[{"library":{"recipes":[$wires],"favoriteIds":[$favs]},"revision":$revision}]"""
    }

    private fun wireJson(recipe: CustomRecipe): String {
        val w = recipe.wire
        return """{"id":"${w.id}","title":"${w.title}","summary":"${w.summary}","category":"espresso",""" +
            """"temperature":"hot","doseGrams":18,"method":{"waterTempCelsius":93,"yieldGrams":36,""" +
            """"shotTargetSeconds":28},"preparation":["Prepare."],"assembly":["Serve."],""" +
            """"createdAt":"${w.createdAt}","updatedAt":"${w.updatedAt}"}"""
    }

    private data class Harness(
        val sync: LibrarySync,
        val transport: FakeTransport,
        val repository: FakeLibrary,
        val sessions: FakeSessions,
        val store: FakeSyncState,
    )

    private fun harness(
        transport: FakeTransport = FakeTransport(),
        repository: FakeLibrary = FakeLibrary(),
        store: FakeSyncState = FakeSyncState(),
        session: AccountSession? = AccountSession("user-1", "brew@example.com", "access", "refresh", 0),
    ): Harness {
        val sessions = FakeSessions(session)
        val sync = LibrarySync(
            transport = transport,
            baseUrl = url,
            anonKey = key,
            sessions = sessions,
            library = repository,
            curatedIds = { CURATED },
            state = store,
            sleep = { },
        )
        return Harness(sync, transport, repository, sessions, store)
    }

    @Test
    fun aFirstSyncOnANewAccountPostsTheDeviceCopy() = runBlocking {
        val mine = recipe(id(2), "2026-02-01T00:00:00.000Z")
        val transport = FakeTransport()
            .reply(200, "[]")
            .reply(201, rowBody(listOf(mine), emptyList(), 1))
        val h = harness(transport, FakeLibrary(records = mutableListOf(mine)))

        assertEquals(SyncStatus.SYNCED, h.sync.syncOnArrival())
        assertEquals(listOf(id(2)), h.repository.recipes.map { it.wire.id })
        assertEquals(2, h.transport.requests.size)
        assertEquals("GET", h.transport.requests[0].method)
        assertTrue(h.transport.requests[0].url.startsWith("$url/rest/v1/cuppa_library?select=library,revision"))
        assertEquals("POST", h.transport.requests[1].method)
        assertEquals("Bearer access", h.transport.requests[1].headers["Authorization"])
        assertEquals(key, h.transport.requests[1].headers["apikey"])
        assertTrue(h.transport.requests[1].body!!.contains("\"revision\":1"))
        assertTrue(h.store.synced.contains(id(2)))
    }

    @Test
    fun anAccountCopyIsMergedIntoTheDeviceAndPushedBack() = runBlocking {
        val remoteRecipe = recipe(id(1), "2026-03-01T00:00:00.000Z")
        val mine = recipe(id(2), "2026-02-01T00:00:00.000Z")
        val transport = FakeTransport()
            .reply(200, rowBody(listOf(remoteRecipe), emptyList(), 1))
            .reply(200, rowBody(listOf(remoteRecipe, mine), emptyList(), 2))
        val h = harness(transport, FakeLibrary(records = mutableListOf(mine)))

        assertEquals(SyncStatus.SYNCED, h.sync.syncOnArrival())
        assertEquals(listOf(id(1), id(2)), h.repository.recipes.map { it.wire.id }.sorted())
        assertEquals("PATCH", h.transport.requests[1].method)
        assertTrue(h.transport.requests[1].url.endsWith("revision=eq.1"))
        assertTrue(h.transport.requests[1].body!!.contains("\"revision\":2"))
        assertEquals(2L, h.store.remoteRevision)
    }

    @Test
    fun aStaleWriteRepullsOnceMergesAndRetries() = runBlocking {
        val theirs = recipe(id(4), "2026-04-01T00:00:00.000Z", title = "Account")
        val mine = recipe(id(4), "2026-05-01T00:00:00.000Z", title = "Device")
        val transport = FakeTransport()
            .reply(200, rowBody(listOf(theirs), emptyList(), 1))
            .reply(200, "[]") // the first write lost the race
            .reply(200, rowBody(listOf(theirs), emptyList(), 2))
            .reply(200, rowBody(listOf(mine), emptyList(), 3))
        val h = harness(transport, FakeLibrary(records = mutableListOf(mine)))

        assertEquals(SyncStatus.SYNCED, h.sync.syncOnArrival())
        assertEquals(4, h.transport.requests.size)
        assertEquals("Device", h.repository.recipes.single().wire.title)
        assertTrue(h.transport.requests[3].body!!.contains("\"revision\":3"))
    }

    @Test
    fun aWriteThatIsStillStaleAfterOneRetryLeavesTheLocalCopyAndReportsIt() = runBlocking {
        val mine = recipe(id(5), "2026-05-01T00:00:00.000Z")
        val transport = FakeTransport()
            .reply(200, rowBody(emptyList(), emptyList(), 1))
            .reply(200, "[]")
            .reply(200, rowBody(emptyList(), emptyList(), 2))
            .reply(200, "[]")
        val h = harness(transport, FakeLibrary(records = mutableListOf(mine)))

        assertEquals(SyncStatus.NOT_ON_ACCOUNT, h.sync.syncOnArrival())
        assertEquals(mine, h.repository.recipes.single())
        assertEquals(4, h.transport.requests.size)
    }

    @Test
    fun anOfflinePullLeavesTheDeviceLibraryUntouched() = runBlocking {
        val mine = recipe(id(6), "2026-05-01T00:00:00.000Z")
        val transport = FakeTransport().fail()
        val h = harness(transport, FakeLibrary(records = mutableListOf(mine)))

        assertEquals(SyncStatus.OFFLINE, h.sync.syncOnArrival())
        assertEquals(listOf(mine), h.repository.recipes)
        assertEquals(1, h.transport.requests.size)
    }

    @Test
    fun anExpiredSessionIsRefreshedOnceAndTheSyncContinues() = runBlocking {
        val transport = FakeTransport()
            .reply(401, """{"message":"JWT expired"}""")
            .reply(
                200,
                """{"access_token":"fresh","refresh_token":"refresh-2","expires_in":3600,""" +
                    """"user":{"id":"user-1","email":"brew@example.com"}}""",
            )
            .reply(200, "[]")
            .reply(201, rowBody(emptyList(), emptyList(), 1))
        val h = harness(
            transport,
            session = AccountSession("user-1", "brew@example.com", "stale", "refresh", 0),
        )

        assertEquals(SyncStatus.SYNCED, h.sync.syncOnArrival())
        assertEquals("Bearer fresh", h.transport.requests[2].headers["Authorization"])
        assertEquals("fresh", h.sessions.current?.accessToken)
    }

    @Test
    fun aRefreshThatIsAlsoRefusedSignsTheDeviceOut() = runBlocking {
        val transport = FakeTransport()
            .reply(401, """{"message":"JWT expired"}""")
            .reply(400, """{"error_code":"refresh_token_not_found"}""")
        val h = harness(
            transport,
            session = AccountSession("user-1", "brew@example.com", "stale", "refresh", 0),
        )

        assertEquals(SyncStatus.SIGNED_OUT, h.sync.syncOnArrival())
        assertNull(h.sessions.current)
    }

    @Test
    fun aRateLimitedRefreshKeepsTheSessionAndLeavesTheLibraryAlone() = runBlocking {
        val mine = recipe(id(10), "2026-05-01T00:00:00.000Z")
        val transport = FakeTransport()
            .reply(401, """{"message":"JWT expired"}""")
            .reply(
                429,
                """{"code":429,"error_code":"over_request_rate_limit","msg":"Too many requests"}""",
            )
        val h = harness(
            transport,
            FakeLibrary(records = mutableListOf(mine)),
            session = AccountSession("user-1", "brew@example.com", "stale", "refresh", 0),
        )

        assertEquals(SyncStatus.OFFLINE, h.sync.syncOnArrival())
        assertEquals("a wait is not a refusal, so the session must survive", "stale", h.sessions.current?.accessToken)
        assertEquals(listOf(mine), h.repository.recipes)
    }

    @Test
    fun theInsertNamesItsOwnerSoAMissingServerDefaultCannotRefuseIt() = runBlocking {
        val mine = recipe(id(11), "2026-02-01T00:00:00.000Z")
        val transport = FakeTransport()
            .reply(200, "[]")
            .reply(201, rowBody(listOf(mine), emptyList(), 1))
        val h = harness(
            transport,
            FakeLibrary(records = mutableListOf(mine)),
            session = AccountSession("user-9", "brew@example.com", "access", "refresh", 0),
        )

        assertEquals(SyncStatus.SYNCED, h.sync.syncOnArrival())
        val insert = h.transport.requests[1]
        assertEquals("POST", insert.method)
        assertTrue("the insert must carry the session's own id", insert.body!!.contains("\"user_id\":\"user-9\""))
    }

    @Test
    fun aSignedOutDeviceNeverCallsTheNetwork() = runBlocking {
        val h = harness(session = null)
        assertEquals(SyncStatus.SIGNED_OUT, h.sync.syncOnArrival())
        assertTrue(h.transport.requests.isEmpty())
    }

    @Test
    fun theLastSyncedIdsAreRememberedSoAnAccountDeletionIsHonoured() = runBlocking {
        val seen = recipe(id(7), "2026-02-01T00:00:00.000Z")
        val transport = FakeTransport()
            .reply(200, rowBody(emptyList(), emptyList(), 2))
            .reply(200, rowBody(emptyList(), emptyList(), 3))
        val store = FakeSyncState(synced = setOf(seen.wire.id))
        val h = harness(transport, FakeLibrary(records = mutableListOf(seen)), store)

        assertEquals(SyncStatus.SYNCED, h.sync.syncOnArrival())
        assertTrue("the account deleted it, so the device must too", h.repository.recipes.isEmpty())
        assertEquals(emptySet<String>(), h.store.synced)
    }

    @Test
    fun aPushAfterALocalWriteSendsTheWholeLibraryOnce() = runBlocking {
        val mine = recipe(id(8), "2026-02-01T00:00:00.000Z")
        val transport = FakeTransport().reply(200, rowBody(listOf(mine), emptyList(), 6))
        val store = FakeSyncState(remoteRevision = 5, hasAccountCopy = true)
        val h = harness(transport, FakeLibrary(records = mutableListOf(mine)), store)

        assertEquals(SyncStatus.SYNCED, h.sync.pushAfterLocalWrite())
        assertEquals(1, h.transport.requests.size)
        assertEquals("PATCH", h.transport.requests[0].method)
        assertEquals(6L, h.store.remoteRevision)
    }

    @Test
    fun aPushThatFailsOfflineNeverTouchesTheLocalCopy() = runBlocking {
        val mine = recipe(id(9), "2026-02-01T00:00:00.000Z")
        val transport = FakeTransport().fail()
        val h = harness(
            transport,
            FakeLibrary(records = mutableListOf(mine)),
            FakeSyncState(hasAccountCopy = true),
        )

        assertEquals(SyncStatus.OFFLINE, h.sync.pushAfterLocalWrite())
        assertEquals(listOf(mine), h.repository.recipes)
    }

    @Test
    fun anUnconfiguredBuildReportsUnavailableWithoutARequest() = runBlocking {
        val transport = FakeTransport()
        val sync = LibrarySync(
            transport, "", "", FakeSessions(null), FakeLibrary(), { CURATED }, FakeSyncState(), { },
        )
        assertEquals(SyncStatus.UNAVAILABLE, sync.syncOnArrival())
        assertTrue(transport.requests.isEmpty())
    }

    private companion object {
        val CURATED = listOf("hoffmann-ultimate-v60")
    }
}

/** The repository contract over a list, so the sync tests never touch Room. */
class FakeLibrary(records: MutableList<CustomRecipe> = mutableListOf()) :
    com.cuppa.coffee.data.repository.LibraryRepository {

    var records: MutableList<CustomRecipe> = records
    val recipes: List<CustomRecipe> get() = records
    var favorites: MutableList<String> = mutableListOf()
    private var revision = 0L
    private val flow = MutableStateFlow(0)

    private fun snapshot() = com.cuppa.coffee.data.repository.LibrarySnapshot(
        revision, records.toList(), favorites.toList(), emptyList(),
    )

    override fun observeLibrary(): Flow<com.cuppa.coffee.data.repository.LibrarySnapshot> =
        flow.map { snapshot() }

    override suspend fun readLibrary() = com.cuppa.coffee.core.model.ok(snapshot())

    override suspend fun upsertCustom(recipe: CustomRecipe, expectedRevision: Long) =
        com.cuppa.coffee.core.model.ok(++revision)

    override suspend fun deleteCustom(id: String, expectedRevision: Long) =
        com.cuppa.coffee.core.model.ok(++revision)

    override suspend fun setFavorite(id: String, favorite: Boolean, expectedRevision: Long) =
        com.cuppa.coffee.core.model.ok(++revision)

    override suspend fun applyImport(
        preview: com.cuppa.coffee.core.backup.ImportPreview,
        expectedRevision: Long,
    ): com.cuppa.coffee.core.model.Result<Long> {
        records = preview.merged.recipes.toMutableList()
        favorites = preview.merged.favoriteIds.toMutableList()
        revision += 1
        flow.value = revision.toInt()
        return com.cuppa.coffee.core.model.ok(revision)
    }

    override suspend fun resetLibrary(expectedRevision: Long) =
        com.cuppa.coffee.core.model.ok(++revision)
}

class FakeSessions(var current: AccountSession?) : SessionProvider {
    override suspend fun session(): AccountSession? = current

    override suspend fun replace(session: AccountSession) {
        current = session
    }

    override suspend fun clear() {
        current = null
    }
}

class FakeSyncState(
    var synced: Set<String> = emptySet(),
    var remoteRevision: Long = 0,
    var hasAccountCopy: Boolean = false,
) : SyncStateStore {

    override suspend fun read(): SyncState = SyncState(synced, remoteRevision, hasAccountCopy)

    override suspend fun write(state: SyncState) {
        synced = state.syncedIds
        remoteRevision = state.remoteRevision
        hasAccountCopy = state.hasAccountCopy
    }
}
