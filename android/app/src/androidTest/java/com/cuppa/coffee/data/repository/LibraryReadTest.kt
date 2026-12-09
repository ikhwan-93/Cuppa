package com.cuppa.coffee.data.repository

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.validation.validateCustomRecipe
import com.cuppa.coffee.data.room.CuppaDatabase
import com.cuppa.coffee.data.room.CustomRecipeEntity
import com.cuppa.coffee.data.room.FavoriteEntity
import com.cuppa.coffee.data.room.toEntity
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.room.withTransaction
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryReadTest {

    private lateinit var database: CuppaDatabase
    private lateinit var repository: LibraryRepository

    @Before
    fun open() {
        database = CuppaDatabase.inMemory(ApplicationProvider.getApplicationContext())
        repository = RoomLibraryRepository(database) { listOf("latte", "hoffmann-ultimate-v60") }
    }

    @After
    fun close() {
        database.close()
    }

    private fun customElement(id: String, title: String, updatedAt: String): JsonObject =
        CuppaJson.parseToJsonElement(
            """
            {
              "id": "$id",
              "title": "$title",
              "summary": "A short bench note.",
              "category": "espresso",
              "temperature": "hot",
              "doseGrams": 18,
              "method": { "yieldGrams": 36, "waterTempCelsius": 93, "shotTargetSeconds": 28 },
              "preparation": ["Prepare."],
              "assembly": ["Serve."],
              "createdAt": "2026-01-01T00:00:00.000Z",
              "updatedAt": "$updatedAt"
            }
            """.trimIndent(),
        ) as JsonObject

    private fun valid(id: String, title: String, updatedAt: String): CustomRecipe {
        val result = validateCustomRecipe(customElement(id, title, updatedAt))
        assertTrue("fixture record must validate, got $result", result is Result.Ok)
        return (result as Result.Ok).value
    }

    private fun entityOf(recipe: CustomRecipe): CustomRecipeEntity = recipe.toEntity()

    private fun jsonOf(recipe: CustomRecipe): String =
        CuppaJson.encodeToString(RecipeWire.serializer(), recipe.wire)

    private fun idA() = "custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"
    private fun idB() = "custom-6d2b1f77-8c4a-4b2e-9f3d-1a2b3c4d5e6f"

    @Test
    fun aValidLibraryReadsBackInOrder() = runBlocking {
        val older = valid(idA(), "Older", "2026-02-01T00:00:00.000Z")
        val newer = valid(idB(), "Newer", "2026-03-01T00:00:00.000Z")
        database.libraryDao().upsertRecipes(listOf(entityOf(older), entityOf(newer)))
        database.libraryDao().upsertFavorites(listOf(FavoriteEntity("latte"), FavoriteEntity("hoffmann-ultimate-v60")))

        val result = repository.readLibrary()
        assertTrue("expected a readable library, got $result", result is Result.Ok)
        val snapshot = (result as Result.Ok).value

        assertEquals(0L, snapshot.revision)
        assertEquals(listOf(idB(), idA()), snapshot.recipes.map { it.wire.id })
        assertEquals(listOf("hoffmann-ultimate-v60", "latte"), snapshot.favoriteIds)
        assertEquals(emptyList<String>(), snapshot.unreadableIds)
    }

    @Test
    fun observeLibraryEmitsAndReEmitsAfterAChange() = runBlocking {
        val emissions = mutableListOf<LibrarySnapshot>()
        val job = launch { repository.observeLibrary().collect { emissions.add(it) } }

        // Wait for the emission rather than sleeping a fixed time: this suite
        // shares the device with the UI tests, so a loaded emulator can take
        // longer than a fixed delay and drop a legitimate invalidation.
        suspend fun awaitEmissions(count: Int) {
            withTimeout(10_000) {
                while (emissions.size < count) delay(10)
            }
        }

        awaitEmissions(1)
        database.libraryDao().upsertRecipes(listOf(entityOf(valid(idA(), "One", "2026-02-01T00:00:00.000Z"))))
        awaitEmissions(2)
        database.libraryDao().upsertFavorites(listOf(FavoriteEntity("latte")))
        awaitEmissions(3)
        job.cancel()

        assertEquals(emptyList<String>(), emissions.first().favoriteIds)
        assertEquals(listOf("latte"), emissions.last().favoriteIds)
        assertEquals(listOf(idA()), emissions.last().recipes.map { it.wire.id })
    }

    /** Review Focus 1: the JSON and the columns disagree. */
    @Test
    fun aRowWhoseJsonDisagreesWithItsColumnsIsRefusedAndKept() = runBlocking {
        val good = valid(idA(), "One", "2026-02-01T00:00:00.000Z")
        val lyingJson = jsonOf(good).replace(idA(), idB())
        val row = CustomRecipeEntity(
            id = idA(),
            createdAt = "2026-01-01T00:00:00.000Z",
            updatedAt = "2026-02-01T00:00:00.000Z",
            recipeJson = lyingJson,
        )
        database.libraryDao().upsertRecipes(listOf(row))

        val result = repository.readLibrary()
        assertTrue("expected a refusal, got $result", result is Result.Fail)
        val issues = (result as Result.Fail).issues
        assertEquals(
            listOf(Issue("/recipes/${idA()}", IssueCode.STORAGE_FAILED)),
            issues,
        )

        assertEquals("the row must not be deleted", 1, database.libraryDao().recipes().size)

        val snapshot = withTimeout(5_000) { repository.observeLibrary().first() }
        assertEquals(listOf(idA()), snapshot.unreadableIds)
        assertEquals(emptyList<CustomRecipe>(), snapshot.recipes)
    }

    /** Review Focus 1: the JSON is not JSON at all. */
    @Test
    fun aRowWhoseJsonIsMalformedIsRefusedAndKept() = runBlocking {
        val row = CustomRecipeEntity(
            id = idA(),
            createdAt = "2026-01-01T00:00:00.000Z",
            updatedAt = "2026-02-01T00:00:00.000Z",
            recipeJson = "{not json",
        )
        database.libraryDao().upsertRecipes(listOf(row))

        val result = repository.readLibrary()
        assertTrue("expected a refusal, got $result", result is Result.Fail)
        assertEquals(
            listOf(Issue("/recipes/${idA()}", IssueCode.STORAGE_FAILED)),
            (result as Result.Fail).issues,
        )
        assertEquals("the row must not be deleted", 1, database.libraryDao().recipes().size)
    }

    /** Review Focus 2: rows, favourites and revision must come from one transaction. */
    @Test
    fun everyEmissionCarriesARevisionThatMatchesItsRows() = runBlocking {
        val emissions = mutableListOf<LibrarySnapshot>()
        val job = launch { repository.observeLibrary().collect { emissions.add(it) } }
        delay(400)

        val entity = entityOf(valid(idA(), "One", "2026-02-01T00:00:00.000Z"))
        database.withTransaction {
            database.libraryDao().upsertRecipes(listOf(entity))
            database.libraryDao().setRevision(1)
        }
        delay(600)
        job.cancel()

        assertEquals("expected exactly two emissions, got ${emissions.size}", 2, emissions.size)
        assertEquals(0L, emissions[0].revision)
        assertEquals(emptyList<CustomRecipe>(), emissions[0].recipes)
        assertEquals(1L, emissions[1].revision)
        assertEquals(listOf(idA()), emissions[1].recipes.map { it.wire.id })
    }

    /** Review Focus 5: a favourite naming a bundled record has no row to join to. */
    @Test
    fun aCuratedFavoriteSurvivesWithNoCustomRecipes() = runBlocking {
        database.libraryDao().upsertFavorites(listOf(FavoriteEntity("latte")))

        val result = repository.readLibrary()
        assertTrue("expected a readable library, got $result", result is Result.Ok)
        val snapshot = (result as Result.Ok).value
        assertEquals(emptyList<CustomRecipe>(), snapshot.recipes)
        assertEquals(listOf("latte"), snapshot.favoriteIds)
    }
}
