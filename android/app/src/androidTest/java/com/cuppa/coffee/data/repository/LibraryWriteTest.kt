package com.cuppa.coffee.data.repository

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.backup.LibraryRecord
import com.cuppa.coffee.core.backup.prepareImport
import com.cuppa.coffee.core.model.Backup
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.MAX_CUSTOM_RECIPES
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.validation.validateCustomRecipe
import com.cuppa.coffee.data.room.CuppaDatabase
import com.cuppa.coffee.data.room.CustomRecipeEntity
import com.cuppa.coffee.data.room.FavoriteEntity
import com.cuppa.coffee.data.room.toEntity
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryWriteTest {

    private val curated = listOf("latte", "hoffmann-ultimate-v60")

    private lateinit var database: CuppaDatabase
    private lateinit var repository: RoomLibraryRepository

    @Before
    fun open() {
        database = CuppaDatabase.inMemory(ApplicationProvider.getApplicationContext())
        repository = RoomLibraryRepository(database) { curated }
    }

    /**
     * The composition root must never block on the catalog load to build the
     * repository, so the curated ids are resolved lazily and only by the two
     * paths that actually need them.
     */
    @Test
    fun theCuratedIdProviderIsLazyAndCalledOncePerWrite() = runBlocking {
        var calls = 0
        val counting = RoomLibraryRepository(database) {
            calls += 1
            curated
        }

        assertEquals("constructing must not read the catalog", 0, calls)
        assertTrue("a plain read must succeed", counting.readLibrary() is Result.Ok)
        assertEquals("reading must not read the catalog", 0, calls)

        val result = counting.setFavorite("latte", true, 0)
        assertEquals("the write must resolve the catalog exactly once", 1, calls)
        assertTrue("the favourite must be accepted, was $result", result is Result.Ok)
        assertEquals(1L, (result as Result.Ok).value)
    }

    @After
    fun close() {
        database.close()
    }

    private fun element(id: String, title: String, updatedAt: String): JsonObject =
        JsonObject(
            mapOf(
                "id" to JsonPrimitive(id),
                "title" to JsonPrimitive(title),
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
                "preparation" to kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("Prepare."))),
                "assembly" to kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("Serve."))),
                "createdAt" to JsonPrimitive("2026-01-01T00:00:00.000Z"),
                "updatedAt" to JsonPrimitive(updatedAt),
            ),
        )

    private fun valid(id: String, title: String, updatedAt: String): CustomRecipe {
        val result = validateCustomRecipe(element(id, title, updatedAt))
        assertTrue("record must validate, got $result", result is Result.Ok)
        return (result as Result.Ok).value
    }

    private fun id(index: Int): String =
        "custom-" + index.toString(16).padStart(8, '0') +
            "-0000-4000-8000-" + index.toString(16).padStart(12, '0')

    private fun incoming(recipes: List<CustomRecipe>, favoriteIds: List<String>): Backup = Backup(
        format = "cuppa-backup",
        schemaVersion = 1,
        exportedAt = "2026-03-04T05:06:07.008Z",
        recipes = recipes.map { it.wire },
        favoriteIds = favoriteIds,
    )

    private suspend fun record(): LibraryRecord {
        val snapshot = (repository.readLibrary() as Result.Ok).value
        return LibraryRecord(snapshot.revision, snapshot.recipes, snapshot.favoriteIds)
    }

    private fun stale() = listOf(Issue("/library_meta/revision", IssueCode.STORAGE_FAILED))

    @Test
    fun upsertingANewRecordReturnsTheNextRevisionAndIsReadable() = runBlocking {
        val first = valid(id(1), "One", "2026-02-01T00:00:00.000Z")
        assertEquals(Result.Ok(1L), repository.upsertCustom(first, 0))

        val read = repository.readLibrary()
        assertTrue("expected a readable library, got $read", read is Result.Ok)
        assertEquals(listOf(id(1)), (read as Result.Ok).value.recipes.map { it.wire.id })

        val second = valid(id(1), "One edited", "2026-03-01T00:00:00.000Z")
        assertEquals(Result.Ok(2L), repository.upsertCustom(second, 1))
        assertEquals(listOf("One edited"), database.libraryDao().recipes().map { it.toCustomRecipeTitle() })
    }

    @Test
    fun writingAnIdenticalRecordDoesNotMoveTheRevision() = runBlocking {
        val recipe = valid(id(1), "One", "2026-02-01T00:00:00.000Z")
        assertEquals(Result.Ok(1L), repository.upsertCustom(recipe, 0))
        assertEquals(Result.Ok(1L), repository.upsertCustom(recipe, 1))
        assertEquals(1L, database.libraryDao().revision())
    }

    @Test
    fun aStaleRevisionIsRefusedAndWritesNothing() = runBlocking {
        repository.upsertCustom(valid(id(1), "One", "2026-02-01T00:00:00.000Z"), 0)
        repository.upsertCustom(valid(id(2), "Two", "2026-02-02T00:00:00.000Z"), 1)

        val result = repository.upsertCustom(valid(id(3), "Three", "2026-02-03T00:00:00.000Z"), 0)
        assertEquals(Result.Fail(stale()), result)
        assertEquals(listOf(id(1), id(2)), database.libraryDao().recipes().map { it.id }.sorted())
        assertEquals(2L, database.libraryDao().revision())
    }

    /** Review Focus 3: the preview was computed against a revision another writer has moved past. */
    @Test
    fun applyingAPreviewComputedAgainstAnOlderRevisionIsRefused() = runBlocking {
        repository.upsertCustom(valid(id(1), "One", "2026-02-01T00:00:00.000Z"), 0)
        val preview = (prepareImport(
            record(),
            incoming(listOf(valid(id(2), "Two", "2026-02-02T00:00:00.000Z")), emptyList()),
            curated,
        ) as Result.Ok).value
        assertEquals(1L, preview.merged.revision)

        // Another writer moves the library past revision 1.
        assertEquals(Result.Ok(2L), repository.upsertCustom(valid(id(3), "Three", "2026-02-03T00:00:00.000Z"), 1))

        assertEquals(Result.Fail(stale()), repository.applyImport(preview, 1))
        assertEquals(listOf(id(1), id(3)), database.libraryDao().recipes().map { it.id }.sorted())
        assertEquals(2L, database.libraryDao().revision())
    }

    @Test
    fun deletingARecordRemovesItsRowAndItsFavorite() = runBlocking {
        repository.upsertCustom(valid(id(1), "One", "2026-02-01T00:00:00.000Z"), 0)
        assertEquals(Result.Ok(2L), repository.setFavorite(id(1), true, 1))
        assertEquals(listOf(id(1)), database.libraryDao().favoriteIds())

        assertEquals(Result.Ok(3L), repository.deleteCustom(id(1), 2))
        assertEquals(emptyList<CustomRecipeEntity>(), database.libraryDao().recipes())
        assertEquals(emptyList<String>(), database.libraryDao().favoriteIds())
    }

    @Test
    fun aCuratedFavoriteCanBeAddedRemovedAndRepeatedWithoutMovingTheRevision() = runBlocking {
        assertEquals(Result.Ok(1L), repository.setFavorite("latte", true, 0))
        assertEquals(listOf("latte"), database.libraryDao().favoriteIds())

        assertEquals(Result.Ok(1L), repository.setFavorite("latte", true, 1))
        assertEquals(1L, database.libraryDao().revision())

        assertEquals(Result.Ok(2L), repository.setFavorite("latte", false, 1))
        assertEquals(emptyList<String>(), database.libraryDao().favoriteIds())

        assertEquals(Result.Ok(2L), repository.setFavorite("latte", false, 2))
        assertEquals(2L, database.libraryDao().revision())
    }

    @Test
    fun favoritingAnUnknownIdIsRefused() = runBlocking {
        val result = repository.setFavorite("not-a-recipe", true, 0)
        assertEquals(Result.Fail(listOf(Issue("/favorites/not-a-recipe", IssueCode.INVALID_FIELD))), result)
        assertEquals(emptyList<String>(), database.libraryDao().favoriteIds())
        assertEquals(0L, database.libraryDao().revision())
    }

    @Test
    fun applyingAPreviewThatAddsAMissingRecordWritesIt() = runBlocking {
        val recipe = valid(id(1), "One", "2026-02-01T00:00:00.000Z")
        val preview = (prepareImport(record(), incoming(listOf(recipe), listOf("latte")), curated) as Result.Ok).value
        assertEquals(listOf(id(1)), preview.added.map { it.wire.id })

        assertEquals(Result.Ok(1L), repository.applyImport(preview, 0))
        val read = repository.readLibrary()
        assertTrue("expected a readable library, got $read", read is Result.Ok)
        assertEquals(listOf(id(1)), (read as Result.Ok).value.recipes.map { it.wire.id })
        assertEquals(listOf("latte"), read.value.favoriteIds)
    }

    @Test
    fun applyingAPreviewOverTheRecipeLimitIsRefused() = runBlocking {
        val recipes = (0..MAX_CUSTOM_RECIPES).map { valid(id(it), "T$it", "2026-02-01T00:00:00.000Z") }
        val preview = ImportPreview(
            added = recipes,
            replaced = emptyList(),
            kept = emptyList(),
            favoritesAdded = emptyList(),
            favoritesSkipped = emptyList(),
            merged = LibraryRecord(0, recipes, emptyList()),
        )

        val result = repository.applyImport(preview, 0)
        assertEquals(Result.Fail(listOf(Issue("/recipes", IssueCode.LIMIT_EXCEEDED))), result)
        assertEquals(emptyList<CustomRecipeEntity>(), database.libraryDao().recipes())
        assertEquals(0L, database.libraryDao().revision())
    }

    /** Import atomicity: a favourite that resolves nowhere rolls the whole apply back. */
    @Test
    fun applyingAPreviewWithAnUnresolvableFavoriteWritesNothing() = runBlocking {
        val recipe = valid(id(1), "One", "2026-02-01T00:00:00.000Z")
        val preview = ImportPreview(
            added = listOf(recipe),
            replaced = emptyList(),
            kept = emptyList(),
            favoritesAdded = listOf("ghost"),
            favoritesSkipped = emptyList(),
            merged = LibraryRecord(0, listOf(recipe), listOf("ghost")),
        )

        val result = repository.applyImport(preview, 0)
        assertEquals(Result.Fail(listOf(Issue("/favorites/ghost", IssueCode.INVALID_FIELD))), result)
        assertEquals(emptyList<CustomRecipeEntity>(), database.libraryDao().recipes())
        assertEquals(emptyList<String>(), database.libraryDao().favoriteIds())
        assertEquals(0L, database.libraryDao().revision())
    }

    @Test
    fun writesAreDisabledWhileTheLibraryIsUnreadable() = runBlocking {
        database.libraryDao().upsertRecipes(
            listOf(
                CustomRecipeEntity(
                    id = id(1),
                    createdAt = "2026-01-01T00:00:00.000Z",
                    updatedAt = "2026-02-01T00:00:00.000Z",
                    recipeJson = "{not json",
                ),
            ),
        )

        val result = repository.upsertCustom(valid(id(2), "Two", "2026-02-02T00:00:00.000Z"), 0)
        assertEquals(Result.Fail(listOf(Issue("/recipes/${id(1)}", IssueCode.STORAGE_FAILED))), result)
        assertEquals("the unreadable row must not be deleted", 1, database.libraryDao().recipes().size)
        assertEquals(0L, database.libraryDao().revision())
    }

    @Test
    fun recoveryInvalidatesOlderPreviewsAndDuplicateConfirmations() = runBlocking {
        repository.upsertCustom(valid(id(1), "One", "2026-02-01T00:00:00.000Z"), 0)
        val preview = (prepareImport(record(), incoming(emptyList(), listOf("latte")), curated) as Result.Ok).value
        repository.setFavorite("latte", true, 1)
        val dao = database.libraryDao()
        val corrupt = dao.recipes().single().copy(recipeJson = "not json")
        dao.upsertRecipes(listOf(corrupt))
        assertEquals(Result.Fail(stale()), repository.resetLibrary(1))
        assertEquals(listOf(corrupt), dao.recipes())
        assertEquals(listOf("latte"), dao.favoriteIds())

        assertEquals(Result.Ok(3L), repository.resetLibrary(2))
        assertEquals(emptyList<CustomRecipeEntity>(), database.libraryDao().recipes())
        assertEquals(emptyList<String>(), database.libraryDao().favoriteIds())
        val restored = valid(id(2), "Restored", "2026-02-01T00:00:00.000Z")
        assertEquals(Result.Ok(4L), repository.upsertCustom(restored, 3))
        assertEquals(Result.Fail(stale()), repository.applyImport(preview, preview.merged.revision))
        assertEquals(Result.Fail(stale()), repository.resetLibrary(2))
        assertEquals(LibraryRecord(4, listOf(restored), emptyList()), record())
    }

    @Test
    fun resetRefusesReadableLibraryEvenAtExpectedRevision() = runBlocking {
        repository.setFavorite("latte", true, 0)
        val before = record()
        assertTrue(repository.resetLibrary(before.revision) is Result.Fail)
        assertEquals(before, record())
    }

    private fun CustomRecipeEntity.toCustomRecipeTitle(): String {
        val wire = com.cuppa.coffee.core.model.CuppaJson.decodeFromString(RecipeWire.serializer(), recipeJson)
        return wire.title
    }
}
