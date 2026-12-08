package com.cuppa.coffee.data.room

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CuppaDatabaseTest {

    private lateinit var database: CuppaDatabase
    private lateinit var dao: LibraryDao

    @Before
    fun open() {
        database = CuppaDatabase.inMemory(ApplicationProvider.getApplicationContext())
        dao = database.libraryDao()
    }

    @After
    fun close() {
        database.close()
    }

    private fun row(id: String, createdAt: String, updatedAt: String, json: String = "{}") =
        CustomRecipeEntity(id = id, createdAt = createdAt, updatedAt = updatedAt, recipeJson = json)

    @Test
    fun aBlankDatabaseOpensWithRevisionZero() = runBlocking {
        assertEquals(0L, dao.revision())
    }

    @Test
    fun theLibraryMetaSingletonExistsOnCreate() = runBlocking {
        assertEquals(listOf(LibraryMetaEntity(id = 1, revision = 0)), dao.metaRows())
    }

    @Test
    fun customRecipesRoundTripAndComeBackOrdered() = runBlocking {
        val older = row("custom-00000000-0000-4000-8000-000000000001", "2026-01-01T00:00:00.000Z", "2026-02-01T00:00:00.000Z")
        val newer = row("custom-00000000-0000-4000-8000-000000000002", "2026-01-02T00:00:00.000Z", "2026-03-01T00:00:00.000Z")
        val sameStamp = row("custom-00000000-0000-4000-8000-000000000000", "2026-01-03T00:00:00.000Z", "2026-03-01T00:00:00.000Z")
        dao.upsertRecipes(listOf(older, newer, sameStamp))

        val rows = dao.recipes()
        assertEquals(3, rows.size)
        assertEquals(
            listOf(
                "custom-00000000-0000-4000-8000-000000000000",
                "custom-00000000-0000-4000-8000-000000000002",
                "custom-00000000-0000-4000-8000-000000000001",
            ),
            rows.map { it.id },
        )
        assertEquals(older, rows.last())
    }

    @Test
    fun favoritesRoundTripAndReplaceRatherThanDuplicate() = runBlocking {
        dao.upsertFavorites(listOf(FavoriteEntity("latte")))
        dao.upsertFavorites(listOf(FavoriteEntity("latte"), FavoriteEntity("hoffmann-ultimate-v60")))

        assertEquals(listOf("hoffmann-ultimate-v60", "latte"), dao.favoriteIds())
    }

    @Test
    fun theSchemaMatchesDocFour() {
        val db = database.openHelper.readableDatabase

        val tables = mutableListOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            while (cursor.moveToNext()) tables.add(cursor.getString(0))
        }
        assertTrue("expected the three library tables, got $tables", tables.containsAll(listOf("custom_recipes", "favorites", "library_meta")))

        assertEquals(
            listOf("id" to true, "created_at" to true, "updated_at" to true, "recipe_json" to true),
            columnsOf(db, "custom_recipes"),
        )
        assertEquals(listOf("recipe_id" to true), columnsOf(db, "favorites"))
        assertEquals(listOf("id" to true, "revision" to true), columnsOf(db, "library_meta"))

        val indexes = mutableListOf<String>()
        db.query("PRAGMA index_list('custom_recipes')").use { cursor ->
            while (cursor.moveToNext()) indexes.add(cursor.getString(1))
        }
        assertTrue("expected an index on updated_at, got $indexes", indexes.contains("index_custom_recipes_updated_at"))

        var foreignKeys = 0
        db.query("PRAGMA foreign_key_list('favorites')").use { cursor ->
            while (cursor.moveToNext()) foreignKeys += 1
        }
        assertEquals("favorites must have no foreign key", 0, foreignKeys)
    }

    /** Column name to NOT NULL, in table order. */
    private fun columnsOf(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String): List<Pair<String, Boolean>> {
        val columns = mutableListOf<Pair<String, Boolean>>()
        db.query("PRAGMA table_info('$table')").use { cursor ->
            while (cursor.moveToNext()) {
                columns.add(cursor.getString(1) to (cursor.getInt(3) == 1))
            }
        }
        return columns
    }
}
