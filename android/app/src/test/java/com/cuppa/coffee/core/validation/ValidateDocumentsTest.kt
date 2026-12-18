package com.cuppa.coffee.core.validation

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.testing.BackupFixture
import com.cuppa.coffee.testing.Fixtures
import com.cuppa.coffee.testing.ValidationFixture
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateDocumentsTest {

    private val validation: ValidationFixture =
        Fixtures.FixtureJson.decodeFromString(ValidationFixture.serializer(), Fixtures.text("validation.json"))

    private val backup: BackupFixture =
        Fixtures.FixtureJson.decodeFromString(BackupFixture.serializer(), Fixtures.text("backup.json"))

    private val catalogElement: JsonObject =
        CuppaJson.parseToJsonElement(Fixtures.text("recipes.json")) as JsonObject

    private val firstRecipe: JsonObject = (catalogElement["recipes"] as JsonArray)[0] as JsonObject

    private fun code(name: String): IssueCode = IssueCode.valueOf(name.uppercase())

    private fun issuesOf(result: Result<*>): List<Issue> {
        assertTrue("expected a failure, got $result", result is Result.Fail)
        return (result as Result.Fail).issues
    }

    private fun assertIssue(issues: List<Issue>, path: String, issueCode: IssueCode) {
        assertTrue("expected $issueCode at $path, got $issues", issues.contains(Issue(path, issueCode)))
    }

    private fun catalogOf(count: Int): JsonObject {
        val recipes = (0 until count).map { index ->
            JsonObject(firstRecipe + ("id" to JsonPrimitive("seed-$index")))
        }
        return JsonObject(
            mapOf(
                "schemaVersion" to JsonPrimitive(1),
                "recipes" to JsonArray(recipes),
            ),
        )
    }

    private fun backupOf(
        recipes: JsonElement = JsonArray(emptyList()),
        favoriteIds: List<String> = emptyList(),
    ): JsonObject = JsonObject(
        mapOf(
            "format" to JsonPrimitive("cuppa-backup"),
            "schemaVersion" to JsonPrimitive(1),
            "exportedAt" to JsonPrimitive("2026-03-04T05:06:07.008Z"),
            "recipes" to recipes,
            "favoriteIds" to JsonArray(favoriteIds.map { JsonPrimitive(it) }),
        ),
    )

    private fun customId(index: Int): String =
        "custom-" + index.toString(16).padStart(8, '0') +
            "-0000-4000-8000-" + index.toString(16).padStart(12, '0')

    private fun customRecipes(count: Int): JsonArray {
        val base = backup.customRecipes.getValue("aLocal") as JsonObject
        return JsonArray(
            (0 until count).map { index ->
                JsonObject(base + ("id" to JsonPrimitive(customId(index))))
            },
        )
    }

    // ---- catalog ----------------------------------------------------------

    @Test
    fun everyInvalidCatalogVectorIsRefusedWithItsCodeAndPath() {
        assertEquals("fixture vector count", 15, validation.invalid.size)
        validation.invalid.forEach { vector ->
            val issues = issuesOf(validateCatalog(vector.input))
            assertIssue(issues, vector.path, code(vector.code))
        }
    }

    @Test
    fun theBundledCatalogValidates() {
        val result = validateCatalog(catalogElement)
        assertTrue("expected the catalog to validate, got $result", result is Result.Ok)
        val catalog = (result as Result.Ok).value
        assertEquals(1, catalog.schemaVersion)
        assertEquals(validation.expectCatalogEntries, catalog.recipes.size)
    }

    @Test
    fun theBundledCatalogValidatesUnderReleaseOptions() {
        assertEquals(listOf(16, 24), validation.releaseEntryRange)
        val result = validateCatalog(catalogElement, CatalogOptions(release = true))
        assertTrue("expected the catalog to validate, got $result", result is Result.Ok)
    }

    @Test
    fun theReleaseRangeIsEnforcedAtBothEnds() {
        assertIssue(issuesOf(validateCatalog(catalogOf(15), CatalogOptions(release = true))), "/recipes", IssueCode.LIMIT_EXCEEDED)
        assertIssue(issuesOf(validateCatalog(catalogOf(25), CatalogOptions(release = true))), "/recipes", IssueCode.LIMIT_EXCEEDED)
        assertTrue(validateCatalog(catalogOf(16), CatalogOptions(release = true)) is Result.Ok)
        assertTrue(validateCatalog(catalogOf(24), CatalogOptions(release = true)) is Result.Ok)
    }

    @Test
    fun flavourFieldsDecodeOnEspressoAndAreRefusedOnPourOver() {
        val result = validateCatalog(catalogElement)
        assertTrue("expected the catalog to validate, got $result", result is Result.Ok)
        val recipes = (result as Result.Ok).value.recipes
        val mocha = recipes.single { it.id == "mocha" }.method
        assertEquals(5.0, mocha.cocoaGrams)
        assertEquals(8.0, mocha.sugarGrams)
        assertEquals(null, mocha.syrupMl)
        val macchiato = recipes.single { it.id == "iced-caramel-macchiato" }.method
        assertEquals(10.0, macchiato.syrupMl)
        assertEquals(10.0, macchiato.caramelMl)

        // A flavour field on a pour-over is an unknown key there and must be refused, not dropped.
        val tampered = catalogWithRecipes(catalogRecipes().map { patchMethod(it, "hoffmann-ultimate-v60", "cocoaGrams" to JsonPrimitive(5.0)) })
        assertIssue(issuesOf(validateCatalog(tampered)), "/recipes/0/method/cocoaGrams", IssueCode.INVALID_FIELD)

        // Out of range on espresso. `checkQuantity` reports a value outside its
        // bounds as OUT_OF_RANGE, matching the web validator and the other
        // quantity fields; only a non-number or a finer quantum is INVALID_FIELD.
        val latteIndex = catalogRecipes().indexOfFirst { it.jsonObject.getValue("id").jsonPrimitive.content == "latte" }
        val overRange = catalogWithRecipes(catalogRecipes().map { patchMethod(it, "latte", "syrupMl" to JsonPrimitive(601.0)) })
        assertIssue(issuesOf(validateCatalog(overRange)), "/recipes/$latteIndex/method/syrupMl", IssueCode.OUT_OF_RANGE)
    }

    private fun catalogRecipes(): List<JsonElement> = catalogElement.jsonObject.getValue("recipes").jsonArray

    private fun catalogWithRecipes(recipes: List<JsonElement>): JsonObject =
        JsonObject(mapOf("schemaVersion" to JsonPrimitive(1), "recipes" to JsonArray(recipes)))

    private fun patchMethod(element: JsonElement, id: String, extra: Pair<String, JsonPrimitive>): JsonElement {
        val recipe = element.jsonObject
        if (recipe.getValue("id").jsonPrimitive.content != id) return element
        return JsonObject(recipe + ("method" to JsonObject(recipe.getValue("method").jsonObject + extra)))
    }

    @Test
    fun aCatalogOverTheEntryLimitIsRefused() {
        assertIssue(issuesOf(validateCatalog(catalogOf(1001))), "/recipes", IssueCode.LIMIT_EXCEEDED)
    }

    @Test
    fun aDuplicateCatalogIdIsRefused() {
        val duplicated = JsonObject(
            mapOf(
                "schemaVersion" to JsonPrimitive(1),
                "recipes" to JsonArray(listOf(firstRecipe, firstRecipe)),
            ),
        )
        assertIssue(issuesOf(validateCatalog(duplicated)), "/recipes/1/id", IssueCode.DUPLICATE_ID)
    }

    @Test
    fun anUnsupportedOrAbsentSchemaVersionIsRefused() {
        assertIssue(
            issuesOf(validateCatalog(JsonObject(catalogElement + ("schemaVersion" to JsonPrimitive(2))))),
            "/schemaVersion",
            IssueCode.UNSUPPORTED_VERSION,
        )
        assertIssue(
            issuesOf(validateCatalog(JsonObject(catalogElement - "schemaVersion"))),
            "/schemaVersion",
            IssueCode.REQUIRED,
        )
    }

    // ---- backup -----------------------------------------------------------

    @Test
    fun everyValidBackupVectorValidates() {
        assertEquals("fixture vector count", 3, backup.valid.size)
        backup.valid.forEach { vector ->
            val result = validateBackup(vector.input)
            assertTrue("expected ${vector.name} to validate, got $result", result is Result.Ok)
        }
    }

    @Test
    fun everyInvalidBackupVectorIsRefusedWithItsCodeAndPath() {
        // The plan text says 11; `shared/fixtures/backup.json` carries 12.
        assertEquals("fixture vector count", 12, backup.invalid.size)
        backup.invalid.forEach { vector ->
            val issues = issuesOf(validateBackup(vector.input))
            assertIssue(issues, vector.path, code(vector.code))
        }
    }

    @Test
    fun aBackupOverTheFavoriteLimitIsRefused() {
        val favorites = (0..1500).map { "fav-$it" }
        assertEquals(1501, favorites.size)
        assertIssue(issuesOf(validateBackup(backupOf(favoriteIds = favorites))), "/favoriteIds", IssueCode.LIMIT_EXCEEDED)
    }

    @Test
    fun aBackupOverTheRecipeLimitIsRefused() {
        assertIssue(issuesOf(validateBackup(backupOf(recipes = customRecipes(501)))), "/recipes", IssueCode.LIMIT_EXCEEDED)
    }

    // ---- import framing ---------------------------------------------------

    @Test
    fun importBytesAreFramedBeforeValidation() {
        val empty = backup.valid.first().input.toString().toByteArray(Charsets.UTF_8)
        assertTrue(validateBackup(backup.valid.first().input) is Result.Ok)

        val result = parseImportBytes(empty)
        assertTrue("expected an empty backup to import, got $result", result is Result.Ok)

        val tooLarge = issuesOf(parseImportBytes(ByteArray(2 * 1024 * 1024 + 1)))
        assertEquals(1, tooLarge.size)
        assertIssue(tooLarge, "", IssueCode.TOO_LARGE)

        val notJson = issuesOf(parseImportBytes("not json".toByteArray(Charsets.UTF_8)))
        assertEquals(1, notJson.size)
        assertIssue(notJson, "", IssueCode.INVALID_JSON)
    }

    // ---- catalog seed -----------------------------------------------------

    @Test
    fun theCatalogSeedValidatesAndProjectsToTheDomain() {
        val result = validateCatalogSeed(Fixtures.text("recipes.json"))
        assertTrue("expected the seed to validate, got $result", result is Result.Ok)
        val catalog = (result as Result.Ok).value
        assertEquals(validation.expectCatalogEntries, catalog.recipes.size)
        catalog.recipes.forEach { wire ->
            val domain = wire.toDomain()
            assertEquals(wire.id, domain.id)
        }
    }

    @Test
    fun aSeedWithAnUnknownRootKeyIsRefused() {
        val text = JsonObject(catalogElement + ("extra" to JsonPrimitive(true))).toString()
        assertIssue(issuesOf(validateCatalogSeed(text)), "/extra", IssueCode.INVALID_FIELD)
    }
}
