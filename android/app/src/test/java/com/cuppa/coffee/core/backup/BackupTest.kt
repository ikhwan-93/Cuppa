package com.cuppa.coffee.core.backup

import com.cuppa.coffee.core.model.Backup
import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.MAX_CUSTOM_RECIPES
import com.cuppa.coffee.core.model.MAX_FAVORITE_IDS
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.validation.validateCustomRecipe
import com.cuppa.coffee.testing.BackupFixture
import com.cuppa.coffee.testing.Fixtures
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {

    private val fixture: BackupFixture =
        Fixtures.FixtureJson.decodeFromString(BackupFixture.serializer(), Fixtures.text("backup.json"))

    /** Every named fixture record, resolved through our own validator. */
    private val named: Map<String, CustomRecipe> =
        fixture.customRecipes.mapValues { (_, element) -> validated(element) }

    private fun validated(element: JsonElement): CustomRecipe {
        val result = validateCustomRecipe(element)
        assertTrue("fixture record must validate, got $result", result is Result.Ok)
        return (result as Result.Ok).value
    }

    private fun nameOf(recipe: CustomRecipe): String {
        val matches = named.filterValues { it.wire == recipe.wire }.keys
        assertEquals("a merged record must resolve to exactly one fixture name, got $matches", 1, matches.size)
        return matches.first()
    }

    private fun customId(index: Int): String =
        "custom-" + index.toString(16).padStart(8, '0') +
            "-0000-4000-8000-" + index.toString(16).padStart(12, '0')

    private fun customElement(id: String, long: Boolean = false): JsonObject {
        val preparation = if (long) List(12) { JsonPrimitive("p".repeat(280)) } else listOf(JsonPrimitive("Prepare."))
        val assembly = if (long) List(12) { JsonPrimitive("a".repeat(280)) } else listOf(JsonPrimitive("Serve."))
        return JsonObject(
            mapOf(
                "id" to JsonPrimitive(id),
                "title" to JsonPrimitive(if (long) "t".repeat(80) else "Bench test"),
                "summary" to JsonPrimitive(if (long) "s".repeat(180) else "A short bench note."),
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
                "preparation" to JsonArray(preparation),
                "assembly" to JsonArray(assembly),
                "createdAt" to JsonPrimitive("2026-01-02T03:04:05.006Z"),
                "updatedAt" to JsonPrimitive("2026-01-02T03:04:05.006Z"),
            ),
        )
    }

    private fun incoming(recipes: List<CustomRecipe>, favoriteIds: List<String>): Backup = Backup(
        format = "cuppa-backup",
        schemaVersion = 1,
        exportedAt = "2026-03-04T05:06:07.008Z",
        recipes = recipes.map { it.wire },
        favoriteIds = favoriteIds,
    )

    private fun assertPreview(current: LibraryRecord, case: com.cuppa.coffee.testing.MergeCase) {
        assertPreviewResult(
            prepareImport(
                current,
                incoming(case.incoming.recipes.map { named.getValue(it) }, case.incoming.favoriteIds),
                fixture.curatedIds,
            ),
            case,
        )
    }

    private fun assertPreviewResult(result: Result<ImportPreview>, case: com.cuppa.coffee.testing.MergeCase) {
        assertTrue("expected ${case.name} to preview, got $result", result is Result.Ok)
        val preview = (result as Result.Ok).value
        val expect = case.expect

        assertEquals("${case.name}: added", expect.added, preview.added.map { it.wire.id })
        assertEquals("${case.name}: replaced", expect.replaced, preview.replaced.map { it.wire.id })
        assertEquals("${case.name}: kept", expect.kept, preview.kept)
        assertEquals("${case.name}: favoritesAdded", expect.favoritesAdded, preview.favoritesAdded)
        assertEquals("${case.name}: favoritesSkipped", expect.favoritesSkipped, preview.favoritesSkipped)
        assertEquals("${case.name}: mergedRevision", expect.mergedRevision, preview.merged.revision)
        assertEquals("${case.name}: mergedFavoriteIds", expect.mergedFavoriteIds, preview.merged.favoriteIds)
        assertEquals("${case.name}: mergedRecipeNames", expect.mergedRecipeNames, preview.merged.recipes.map { nameOf(it) })
    }

    @Test
    fun theFixtureBoundsMatchOurConstants() {
        assertEquals(MAX_CUSTOM_RECIPES, fixture.bounds.maxCustomRecipes)
        assertEquals(MAX_FAVORITE_IDS, fixture.bounds.maxFavoriteIds)
        assertEquals(MAX_BACKUP_BYTES, fixture.bounds.maxBackupBytes)
    }

    @Test
    fun everyNamedFixtureRecordValidatesAndIsDistinct() {
        assertEquals(8, named.size)
        val wires = named.values.map { it.wire }
        assertEquals("no two names may resolve to the same record", wires.size, wires.toSet().size)
    }

    @Test
    fun everyMergeCaseProducesTheExpectedPreview() {
        assertEquals("fixture case count", 8, fixture.merge.size)
        fixture.merge.forEach { case ->
            val current = LibraryRecord(
                revision = case.current.revision,
                recipes = case.current.recipes.map { named.getValue(it) },
                favoriteIds = case.current.favoriteIds,
            )
            val first = prepareImport(
                current,
                incoming(case.incoming.recipes.map { named.getValue(it) }, case.incoming.favoriteIds),
                fixture.curatedIds,
            )
            assertTrue("expected ${case.name} to preview, got $first", first is Result.Ok)

            // For an `applyTwice` case the fixture's `expect` describes the
            // second preview, so the first is only the input to it.
            if (case.applyTwice) {
                assertPreview((first as Result.Ok).value.merged, case)
            } else {
                assertPreviewResult(first, case)
            }
        }
    }

    @Test
    fun theMergeKeepsALocalRecordWhenTimestampsAreEqualAndReplacesOnlyWhenStrictlyNewer() {
        val equal = fixture.merge.first { it.name == "keeps the local record when timestamps are equal" }
        assertEquals(emptyList<String>(), equal.expect.replaced)
        assertEquals(listOf("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"), equal.expect.kept)

        val newer = fixture.merge.first { it.name == "replaces only for a strictly newer updatedAt" }
        assertEquals(listOf("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"), newer.expect.replaced)
        assertEquals(emptyList<String>(), newer.expect.kept)
    }

    @Test
    fun theMergeNeverRewritesAnIdOrMergesTwoTitles() {
        val case = fixture.merge.first { it.name == "never rewrites ids or merges titles" }
        assertEquals(listOf("aSameTitle", "bSameTitle"), case.expect.mergedRecipeNames)
        val current = LibraryRecord(1, listOf(named.getValue("aSameTitle")), emptyList())
        val result = prepareImport(current, incoming(listOf(named.getValue("bSameTitle")), emptyList()), fixture.curatedIds)
        val preview = (result as Result.Ok).value
        assertEquals(2, preview.merged.recipes.size)
        assertEquals(
            listOf("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192", "custom-6d2b1f77-8c4a-4b2e-9f3d-1a2b3c4d5e6f"),
            preview.merged.recipes.map { it.wire.id },
        )
    }

    @Test
    fun anEmptyLibraryIsRevisionZeroWithNoRecords() {
        assertEquals(LibraryRecord(0, emptyList(), emptyList()), emptyLibrary())
    }

    @Test
    fun everyExportCaseProducesTheExpectedDocument() {
        assertEquals("fixture case count", 4, fixture.export.size)
        fixture.export.forEach { case ->
            val library = LibraryRecord(
                revision = case.library.revision,
                recipes = case.library.recipes.map { named.getValue(it) },
                favoriteIds = case.library.favoriteIds,
            )
            val result = exportBackup(library, fixture.curatedIds, case.exportedAt)
            assertTrue("expected ${case.name} to export, got $result", result is Result.Ok)
            val export = (result as Result.Ok).value

            assertEquals("${case.name}: fileName", case.expect.fileName, export.fileName)
            val decoded = Fixtures.FixtureJson.decodeFromString(Backup.serializer(), export.json)
            assertEquals("${case.name}: recipeIds", case.expect.recipeIds, decoded.recipes.map { it.id })
            assertEquals("${case.name}: favoriteIds", case.expect.favoriteIds, decoded.favoriteIds)
            assertEquals("${case.name}: byteLength", export.json.toByteArray(Charsets.UTF_8).size, export.byteLength)
        }
    }

    @Test
    fun anEmptyLibraryExportsAnExactDocument() {
        val result = exportBackup(emptyLibrary(), fixture.curatedIds, "2026-01-01T00:00:00.000Z")
        assertTrue("expected an empty export, got $result", result is Result.Ok)
        val export = (result as Result.Ok).value
        val expected = """
            {
              "format": "cuppa-backup",
              "schemaVersion": 1,
              "exportedAt": "2026-01-01T00:00:00.000Z",
              "recipes": [],
              "favoriteIds": []
            }
        """.trimIndent() + "\n"
        assertEquals(expected, export.json)
        assertEquals("cuppa-backup-2026-01-01.json", export.fileName)
    }

    @Test
    fun anExportOverTheByteLimitIsRefused() {
        val recipes = (0 until MAX_CUSTOM_RECIPES).map { validated(customElement(customId(it), long = true)) }
        val result = exportBackup(LibraryRecord(1, recipes, emptyList()), fixture.curatedIds, "2026-03-04T05:06:07.008Z")
        assertTrue("expected a refusal, got $result", result is Result.Fail)
        val issues = (result as Result.Fail).issues
        assertEquals(1, issues.size)
        assertEquals("", issues[0].path)
        assertEquals(IssueCode.LIMIT_EXCEEDED, issues[0].code)
    }

    /** Review Focus 5: writing a 501st recipe must fail and change nothing. */
    @Test
    fun aMergeThatWouldExceedTheRecipeLimitIsRefused() {
        val current = LibraryRecord(
            revision = 4,
            recipes = (0 until MAX_CUSTOM_RECIPES).map { validated(customElement(customId(it))) },
            favoriteIds = emptyList(),
        )
        val extra = validated(customElement(customId(MAX_CUSTOM_RECIPES)))
        val result = prepareImport(current, incoming(listOf(extra), emptyList()), fixture.curatedIds)
        assertTrue("expected a refusal, got $result", result is Result.Fail)
        val issues = (result as Result.Fail).issues
        assertEquals(listOf(com.cuppa.coffee.core.model.Issue("/recipes", IssueCode.LIMIT_EXCEEDED)), issues)
    }

    /** Review Focus 5: writing a 1501st favourite must fail and change nothing. */
    @Test
    fun aMergeThatWouldExceedTheFavoriteLimitIsRefused() {
        val curated = (0..MAX_FAVORITE_IDS).map { "fav-$it" }
        assertEquals(MAX_FAVORITE_IDS + 1, curated.size)
        val current = LibraryRecord(1, emptyList(), curated.dropLast(1))
        val result = prepareImport(
            current,
            incoming(emptyList(), listOf(curated.last())),
            curated,
        )
        assertTrue("expected a refusal, got $result", result is Result.Fail)
        val issues = (result as Result.Fail).issues
        assertEquals(listOf(com.cuppa.coffee.core.model.Issue("/favoriteIds", IssueCode.LIMIT_EXCEEDED)), issues)
    }
}
