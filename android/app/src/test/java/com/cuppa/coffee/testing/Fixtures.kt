package com.cuppa.coffee.testing

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.RecipeCatalog
import com.cuppa.coffee.core.model.RecipeWire
import kotlinx.serialization.json.Json

/**
 * Test-only access to the shared catalog and fixtures, which reach the unit
 * tests as classpath resources wired by the `copyTestFixtures` Gradle task.
 */
object Fixtures {

    /** Reads a classpath resource by name, e.g. `text("scaling.json")`. */
    fun text(name: String): String =
        requireNotNull(Fixtures::class.java.getResource("/$name")) {
            "$name is missing from the test classpath"
        }.readText()

    /**
     * Lenient JSON for the fixture documents only: they carry `note` and
     * `conventions` keys that no DTO models. Production wire data never uses
     * this instance.
     */
    val FixtureJson: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    val catalog: RecipeCatalog by lazy {
        CuppaJson.decodeFromString(RecipeCatalog.serializer(), text("recipes.json"))
    }

    fun recipe(id: String): RecipeWire =
        requireNotNull(catalog.recipes.firstOrNull { it.id == id }) {
            "no catalog recipe with id $id"
        }
}
