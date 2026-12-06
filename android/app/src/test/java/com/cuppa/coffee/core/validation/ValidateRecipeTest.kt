package com.cuppa.coffee.core.validation

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.testing.Fixtures
import com.cuppa.coffee.testing.ValidationFixture
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateRecipeTest {

    private val fixture: ValidationFixture =
        Fixtures.FixtureJson.decodeFromString(ValidationFixture.serializer(), Fixtures.text("validation.json"))

    private val customValid: JsonObject = fixture.custom.valid as JsonObject

    private val curatedBase = """
        {
          "id": "test-curated",
          "title": "One",
          "summary": "First.",
          "category": "pour-over",
          "temperature": "hot",
          "doseGrams": 20,
          "method": {
            "brewer": "v60",
            "hotWaterGrams": 300,
            "waterTempCelsius": 94,
            "grind": "medium",
            "durationSeconds": 180,
            "stages": [
              { "atSeconds": 0, "kind": "pour", "label": "Bloom", "instruction": "Pour.", "cumulativeWaterGrams": 150 },
              { "atSeconds": 60, "kind": "pour", "label": "Main", "instruction": "Pour.", "cumulativeWaterGrams": 300 }
            ]
          },
          "preparation": ["Prepare."],
          "assembly": ["Serve."],
          "provenance": {
            "kind": "house",
            "note": "Note.",
            "sources": [{ "title": "T", "publisher": "P", "url": "https://example.com/a" }]
          }
        }
    """.trimIndent()

    private fun curated(mutate: (JsonObject) -> JsonObject = { it }): JsonObject =
        mutate(CuppaJson.parseToJsonElement(curatedBase) as JsonObject)

    private fun JsonObject.set(key: String, value: JsonElement): JsonObject = JsonObject(this + (key to value))

    private fun JsonObject.mutateMethod(mutate: (JsonObject) -> JsonObject): JsonObject =
        set("method", mutate(this["method"] as JsonObject))

    private fun JsonObject.withStages(vararg stages: JsonObject): JsonObject =
        set("stages", JsonArray(stages.toList()))

    private fun stage(atSeconds: Int, kind: String, cumulativeGrams: Double? = null): JsonObject {
        val entries = linkedMapOf<String, JsonElement>(
            "atSeconds" to JsonPrimitive(atSeconds),
            "kind" to JsonPrimitive(kind),
            "label" to JsonPrimitive("Label"),
            "instruction" to JsonPrimitive("Do it."),
        )
        if (cumulativeGrams != null) entries["cumulativeWaterGrams"] = JsonPrimitive(cumulativeGrams)
        return JsonObject(entries)
    }

    private fun customIssues(input: JsonElement): List<Issue> {
        val result = validateCustomRecipe(input)
        assertTrue("expected a failure, got $result", result is Result.Fail)
        return (result as Result.Fail).issues
    }

    private fun curatedIssues(input: JsonElement): List<Issue> {
        val collector = Collector()
        validateCuratedRecipe(input, "", collector)
        return collector.issues
    }

    private fun assertIssue(issues: List<Issue>, path: String, code: IssueCode) {
        assertTrue("expected $code at $path, got $issues", issues.contains(Issue(path, code)))
    }

    @Test
    fun theFixtureCustomRecordValidates() {
        val result = validateCustomRecipe(customValid)
        assertTrue("expected the fixture record to validate, got $result", result is Result.Ok)
        val wire = (result as Result.Ok).value.wire
        assertEquals("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192", wire.id)
        assertEquals("2026-01-02T03:04:05.006Z", wire.createdAt)
        assertEquals("2026-01-02T03:04:05.006Z", wire.updatedAt)
        assertNull(wire.method.stages)
        assertNull(wire.provenance)
    }

    /** The validator's output must satisfy plan A's `toDomain()` precondition. */
    @Test
    fun aValidatedCustomRecordProjectsToTheDomain() {
        val result = validateCustomRecipe(customValid) as Result.Ok
        val domain = result.value.wire.toDomain()
        assertEquals("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192", domain.id)
    }

    @Test
    fun anInvalidCustomIdIsRefused() {
        val issues = customIssues(customValid.set("id", JsonPrimitive(fixture.custom.invalidId)))
        assertIssue(issues, "/id", IssueCode.INVALID_FIELD)
    }

    @Test
    fun anInvalidTimestampIsRefused() {
        val bad = JsonPrimitive(fixture.custom.invalidTimestamp)
        val issues = customIssues(
            customValid.set("createdAt", bad).set("updatedAt", bad),
        )
        assertIssue(issues, "/createdAt", IssueCode.INVALID_FIELD)
        assertIssue(issues, "/updatedAt", IssueCode.INVALID_FIELD)
    }

    @Test
    fun aCuratedRecordMayNotCarryTimestamps() {
        val stamp = JsonPrimitive("2026-01-01T00:00:00.000Z")
        val issues = curatedIssues(curated().set("createdAt", stamp).set("updatedAt", stamp))
        assertIssue(issues, "/createdAt", IssueCode.INVALID_FIELD)
        assertIssue(issues, "/updatedAt", IssueCode.INVALID_FIELD)
    }

    @Test
    fun aCuratedRecordMustCarryProvenance() {
        val without = curated().let { JsonObject(it - "provenance") }
        assertIssue(curatedIssues(without), "/provenance", IssueCode.REQUIRED)
    }

    @Test
    fun theFirstStageMustBeAPour() {
        val issues = curatedIssues(
            curated().mutateMethod { it.withStages(stage(0, "action")) },
        )
        assertIssue(issues, "/method/stages/0", IssueCode.SCHEDULE_INVALID)
    }

    @Test
    fun aStageMayNotStartAtTheDuration() {
        val issues = curatedIssues(
            curated().mutateMethod {
                it.withStages(stage(0, "pour", 150.0), stage(180, "pour", 300.0))
            },
        )
        assertIssue(issues, "/method/stages/1/atSeconds", IssueCode.SCHEDULE_INVALID)
    }

    @Test
    fun stageTimesMustStrictlyIncrease() {
        val issues = curatedIssues(
            curated().mutateMethod {
                it.withStages(stage(0, "pour", 150.0), stage(0, "pour", 300.0))
            },
        )
        assertIssue(issues, "/method/stages/1/atSeconds", IssueCode.SCHEDULE_INVALID)
    }

    @Test
    fun pourTargetsMustStrictlyIncrease() {
        val issues = curatedIssues(
            curated().mutateMethod {
                it.withStages(stage(0, "pour", 150.0), stage(60, "pour", 150.0))
            },
        )
        assertIssue(issues, "/method/stages/1/cumulativeWaterGrams", IssueCode.SCHEDULE_INVALID)
    }

    @Test
    fun aPourMayNotExceedTheHotWater() {
        val issues = curatedIssues(
            curated().mutateMethod {
                it.withStages(stage(0, "pour", 150.0), stage(60, "pour", 350.0))
            },
        )
        assertIssue(issues, "/method/stages/1/cumulativeWaterGrams", IssueCode.OUT_OF_RANGE)
    }

    @Test
    fun anEspressoMethodMayNotCarryStages() {
        val issues = curatedIssues(
            customValid.set("id", JsonPrimitive("test-curated")).mutateMethod {
                it.set("stages", JsonArray(listOf(stage(0, "pour", 10.0))))
            },
        )
        assertIssue(issues, "/method/stages", IssueCode.INVALID_FIELD)
    }

    @Test
    fun aHotPourOverMayNotCarryIce() {
        val issues = curatedIssues(curated().mutateMethod { it.set("iceGrams", JsonPrimitive(50)) })
        assertIssue(issues, "/method/iceGrams", IssueCode.INVALID_FIELD)
    }

    @Test
    fun anIcedPourOverMustCarryIce() {
        val issues = curatedIssues(curated().set("temperature", JsonPrimitive("iced")))
        assertIssue(issues, "/method/iceGrams", IssueCode.REQUIRED)
    }

    @Test
    fun milkTemperatureWithoutMilkIsRefused() {
        val issues = customIssues(customValid.mutateMethod { it.set("milkTempCelsius", JsonPrimitive(60)) })
        assertIssue(issues, "/method/milkTempCelsius", IssueCode.INVALID_FIELD)
    }

    @Test
    fun tonicOnAHotDrinkIsRefused() {
        val issues = customIssues(customValid.mutateMethod { it.set("tonicMl", JsonPrimitive(120)) })
        assertIssue(issues, "/method/tonicMl", IssueCode.INVALID_FIELD)
    }

    @Test
    fun anIcedEspressoMustCarryIce() {
        val issues = customIssues(customValid.set("temperature", JsonPrimitive("iced")))
        assertIssue(issues, "/method/iceGrams", IssueCode.REQUIRED)
    }

    @Test
    fun aNonHttpsSourceIsRefused() {
        val issues = curatedIssues(
            curated().set(
                "provenance",
                CuppaJson.parseToJsonElement(
                    """{"kind":"house","note":"Note.","sources":[{"title":"T","publisher":"P","url":"http://example.com/a"}]}""",
                ),
            ),
        )
        assertIssue(issues, "/provenance/sources/0/url", IssueCode.INVALID_FIELD)
    }

    @Test
    fun moreThanSixSourcesIsRefused() {
        val sources = (1..7).joinToString(",") {
            """{"title":"T$it","publisher":"P","url":"https://example.com/$it"}"""
        }
        val issues = curatedIssues(
            curated().set(
                "provenance",
                CuppaJson.parseToJsonElement("""{"kind":"house","note":"Note.","sources":[$sources]}"""),
            ),
        )
        assertIssue(issues, "/provenance/sources", IssueCode.OUT_OF_RANGE)
    }

    @Test
    fun aQuantityWithTwoDecimalsIsRefused() {
        val issues = customIssues(customValid.set("doseGrams", JsonPrimitive(18.25)))
        assertIssue(issues, "/doseGrams", IssueCode.INVALID_FIELD)
    }

    @Test
    fun aDoseOutsideTheCategoryBoundsIsRefused() {
        assertIssue(
            customIssues(customValid.set("doseGrams", JsonPrimitive(31))),
            "/doseGrams",
            IssueCode.OUT_OF_RANGE,
        )
        assertIssue(
            customIssues(customValid.set("doseGrams", JsonPrimitive(4))),
            "/doseGrams",
            IssueCode.OUT_OF_RANGE,
        )
        assertIssue(
            curatedIssues(curated().set("doseGrams", JsonPrimitive(120))),
            "/doseGrams",
            IssueCode.OUT_OF_RANGE,
        )
    }

    @Test
    fun aTitleOverEightyCodePointsIsRefusedAndEightyEmojiIsAccepted() {
        assertIssue(
            customIssues(customValid.set("title", JsonPrimitive("a".repeat(81)))),
            "/title",
            IssueCode.OUT_OF_RANGE,
        )

        val emojiTitle = JsonPrimitive("\uD83D\uDE00".repeat(80))
        val result = validateCustomRecipe(customValid.set("title", emojiTitle))
        assertTrue("80 emoji must fit an 80-code-point limit, got $result", result is Result.Ok)
    }

    @Test
    fun preparationMustHoldBetweenOneAndTwelveItems() {
        assertIssue(
            customIssues(customValid.set("preparation", JsonArray(List(13) { JsonPrimitive("Step $it") }))),
            "/preparation",
            IssueCode.OUT_OF_RANGE,
        )
        assertIssue(
            customIssues(customValid.set("preparation", JsonArray(emptyList()))),
            "/preparation",
            IssueCode.OUT_OF_RANGE,
        )
    }
}
