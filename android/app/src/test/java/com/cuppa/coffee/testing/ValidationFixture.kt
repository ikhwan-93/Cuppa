package com.cuppa.coffee.testing

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Test-only shapes for `shared/fixtures/validation.json`. The vectors carry
 * `note` and `conventions` keys no DTO models, so they are decoded with
 * [Fixtures.FixtureJson].
 */
@Serializable
data class ValidationVector(
    val name: String,
    val input: JsonElement,
    val code: String,
    val path: String,
)

@Serializable
data class CustomVectors(
    val valid: JsonElement,
    val invalidId: String,
    val invalidTimestamp: String,
)

@Serializable
data class ValidationFixture(
    val expectCatalogEntries: Int,
    val releaseEntryRange: List<Int>,
    val invalid: List<ValidationVector>,
    val custom: CustomVectors,
)
