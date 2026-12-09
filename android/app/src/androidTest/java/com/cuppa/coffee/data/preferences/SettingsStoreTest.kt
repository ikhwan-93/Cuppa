package com.cuppa.coffee.data.preferences

import android.content.Context
import com.cuppa.coffee.service.BrewController
import com.cuppa.coffee.service.CueOutput
import com.cuppa.coffee.core.timer.CueKind
import com.cuppa.coffee.core.timer.TimerStatus
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.data.catalog.CatalogRepository
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.io.IOException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.timer.SNAPSHOT_VERSION
import com.cuppa.coffee.core.timer.SessionSnapshot
import com.cuppa.coffee.core.timer.SnapshotState
import com.cuppa.coffee.core.validation.validateCustomRecipe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsStoreTest {

    private lateinit var context: Context
    private lateinit var scope: CoroutineScope
    private lateinit var settingsData: DataStore<Preferences>
    private lateinit var sessionData: DataStore<Preferences>
    private lateinit var settings: SettingsStore
    private lateinit var session: SessionStore

    @get:Rule
    val testName: TestName = TestName()

    /**
     * DataStore refuses two live instances on one file, so each test gets its
     * own file and its own scope, which [close] cancels.
     */
    @Before
    fun open() {
        context = ApplicationProvider.getApplicationContext()
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

        val settingsFile = context.cacheDir.resolve("settings_${testName.methodName}.preferences_pb")
        val sessionFile = context.cacheDir.resolve("session_${testName.methodName}.preferences_pb")
        settingsFile.delete()
        sessionFile.delete()

        settingsData = PreferenceDataStoreFactory.create(scope = scope) { settingsFile }
        sessionData = PreferenceDataStoreFactory.create(scope = scope) { sessionFile }
        settings = SettingsStore(settingsData)
        session = SessionStore(sessionData)
    }

    @After
    fun close() {
        scope.cancel()
    }

    private fun wire(): RecipeWire {
        val element = JsonObject(
            mapOf(
                "id" to JsonPrimitive("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"),
                "title" to JsonPrimitive("Bench"),
                "summary" to JsonPrimitive("A short bench note."),
                "category" to JsonPrimitive("espresso"),
                "temperature" to JsonPrimitive("hot"),
                "doseGrams" to JsonPrimitive(18),
                "method" to JsonObject(
                    mapOf(
                        "yieldGrams" to JsonPrimitive(36),
                        "waterTempCelsius" to JsonPrimitive(93),
                        "shotTargetSeconds" to JsonPrimitive(28),
                    ),
                ),
                "preparation" to JsonArray(listOf(JsonPrimitive("Prepare."))),
                "assembly" to JsonArray(listOf(JsonPrimitive("Serve."))),
                "createdAt" to JsonPrimitive("2026-01-01T00:00:00.000Z"),
                "updatedAt" to JsonPrimitive("2026-02-01T00:00:00.000Z"),
            ),
        )
        val result = validateCustomRecipe(element)
        assertTrue("record must validate, got $result", result is Result.Ok)
        return (result as Result.Ok).value.wire
    }

    private fun snapshot(version: Int = SNAPSHOT_VERSION): SessionSnapshot = SessionSnapshot(
        version = version,
        sessionId = "session-1",
        state = SnapshotState.PAUSED,
        recipe = wire(),
        doseTenths = 180,
        elapsedMsAtSave = 1_000L,
        savedWallEpochMs = 1_772_000_000_000L,
        runningAnchorMonotonicMs = null,
        anchorContext = null,
        lastLogicalCueIndex = 0,
    )

    @Test
    fun theDefaultsAreSoundOnHapticsOnAndNoBackgroundCues() = runBlocking {
        assertEquals(
            Settings(sound = true, haptics = true, backgroundCues = false),
            settings.settings.first(),
        )
    }

    @Test
    fun everySetterRoundTrips() = runBlocking {
        settings.setSound(false)
        settings.setHaptics(false)
        settings.setBackgroundCues(true)

        assertEquals(
            Settings(sound = false, haptics = false, backgroundCues = true),
            settings.settings.first(),
        )
    }

    @Test
    fun aStoredThemeIsIgnoredAndNeverThrows() = runBlocking {
        settingsData.edit {
            it[stringPreferencesKey("theme")] = "light"
            it[booleanPreferencesKey("sound")] = false
            it[booleanPreferencesKey("haptics")] = false
            it[booleanPreferencesKey("background_cues")] = true
        }
        val expected = Settings(sound = false, haptics = false, backgroundCues = true)
        assertEquals(expected, settings.settings.first())

        // An unrecognised token from an older or foreign build is just as inert.
        settingsData.edit { it[stringPreferencesKey("theme")] = "sepia" }
        assertEquals(expected, settings.settings.first())
    }

    @Test
    fun aWrittenSnapshotReadsBackUnchanged() = runBlocking {
        val written = snapshot()
        session.write(written)
        assertEquals(Result.Ok(written), session.read())
    }

    @Test
    fun clearingTheSnapshotReadsBackAsNothing() = runBlocking {
        session.write(snapshot())
        session.clear()
        assertEquals(Result.Ok(null), session.read())
    }

    @Test
    fun aStoredValueThatIsNotASnapshotIsRefused() = runBlocking {
        sessionData.edit { it[stringPreferencesKey("snapshot_json")] = "not json" }

        val result = session.read()
        assertEquals(Result.Fail(listOf(Issue("/snapshot", IssueCode.INVALID_JSON))), result)
    }

    @Test
    fun aSnapshotFromAnotherVersionIsRefused() = runBlocking {
        sessionData.edit {
            it[stringPreferencesKey("snapshot_json")] =
                CuppaJson.encodeToString(SessionSnapshot.serializer(), snapshot(version = SNAPSHOT_VERSION + 1))
        }

        val result = session.read()
        assertEquals(Result.Fail(listOf(Issue("/snapshot", IssueCode.UNSUPPORTED_VERSION))), result)
    }

    private val snapshotKey = stringPreferencesKey("snapshot_json")
    private val controllerScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    @After fun stopControllers() { controllerScope.cancel() }

    @Test fun unavailableReadPreservesBytesForNextLaunch() = runBlocking {
        val saved = snapshot()
        session.write(saved)
        val bytes = sessionData.data.first()[snapshotKey]
        val unavailable = object : DataStore<Preferences> by sessionData {
            override val data = flow<Preferences> { throw IOException("temporarily unavailable") }
        }
        val first = BrewController(context, SessionStore(unavailable), settings, scope = controllerScope)
        withTimeout(5000) { first.state.first { it.message != null } }
        assertEquals(bytes, sessionData.data.first()[snapshotKey])
        val second = BrewController(context, session, settings, scope = controllerScope)
        assertEquals(saved.sessionId, withTimeout(5000) { second.state.first { it.active }.timer.sessionId })
    }

    @Test fun malformedSnapshotIsRemovedBeforeNextLaunch() = runBlocking {
        val other = stringPreferencesKey("unrelated")
        sessionData.edit { it[snapshotKey] = "{"; it[other] = "keep" }
        val first = BrewController(context, session, settings, scope = controllerScope)
        withTimeout(5000) { first.state.first { it.message != null } }
        assertEquals(null, sessionData.data.first()[snapshotKey])
        assertEquals("keep", sessionData.data.first()[other])
        assertEquals(Result.Ok(null), SessionStore(sessionData).read())
    }

    @Test fun invalidRecordAndOutOfRangeDoseAreDiscarded() = runBlocking {
        val valid = snapshot()
        for (bad in listOf(valid.copy(recipe = valid.recipe.copy(title = "")), valid.copy(doseTenths = 99999))) {
            session.write(bad)
            val controller = BrewController(context, session, settings, scope = controllerScope)
            withTimeout(5000) { controller.state.first { it.message != null || it.recipe != null } }
            assertEquals(null, controller.state.value.recipe)
            assertEquals(null, sessionData.data.first()[snapshotKey])
        }
    }

    @Test fun ownershipWriteFailureStillAdvancesToFinish() = runBlocking {
        session.write(snapshot().copy(state = SnapshotState.RUNNING, elapsedMsAtSave = 25000, savedWallEpochMs = System.currentTimeMillis()))
        val unwritable = object : DataStore<Preferences> by sessionData {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = throw IOException("disk full")
        }
        val brew = BrewController(context, SessionStore(unwritable), settings, scope = controllerScope)
        brew.visibility(true)
        withTimeout(5000) { brew.state.first { it.message != null && it.active } }
        withTimeout(6000) { brew.state.first { it.timer.status == TimerStatus.FINISHED } }
        brew.prepare(wire().toDomain(), 180)
        withTimeout(5000) { brew.state.first { it.timer.status == TimerStatus.IDLE && it.recipe != null } }
        Unit
    }

    @Test fun restoredRunningBrewSoundsOnlyAtNextBoundary() = runBlocking {
        val catalog = (CatalogRepository.create(context).catalog() as Result.Ok).value
        val recipe = catalog.recipes.first { (it.method.stages?.size ?: 0) >= 3 }
        val stages = recipe.method.stages!!
        val elapsed = stages[2].atSeconds * 1000L - 3000L
        session.write(snapshot().copy(recipe = recipe, state = SnapshotState.RUNNING, elapsedMsAtSave = elapsed, savedWallEpochMs = System.currentTimeMillis()))
        var prepared = false
        val sounds = java.util.concurrent.CopyOnWriteArrayList<CueKind>()
        val output = object : CueOutput {
            override fun prepare() { prepared = true }
            override fun cancel() {}
            override fun release() { prepared = false }
            override fun play(kind: CueKind, sound: Boolean, haptics: Boolean) { if (prepared && sound) sounds.add(kind) }
        }
        val brew = BrewController(context, session, settings, output, controllerScope)
        brew.visibility(true)
        withTimeout(5000) { brew.state.first { it.timer.stageIndex == 1 } }
        assertTrue(sounds.isEmpty())
        withTimeout(6000) { brew.state.first { it.timer.stageIndex == 2 } }
        kotlinx.coroutines.withContext(Dispatchers.Main) { assertEquals(listOf(CueKind.STAGE), sounds.toList()) }
    }
}
