package com.cuppa.coffee

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaffoldTest {

    private fun resource(name: String) = javaClass.getResource(name)

    @Test
    fun catalogAndFixturesAreOnTheTestClasspath() {
        listOf(
            "/recipes.json",
            "/scaling.json",
            "/timer.json",
            "/validation.json",
            "/backup.json",
        ).forEach { name ->
            assertNotNull("$name is missing from the test classpath", resource(name))
        }
    }

    @Test
    fun catalogCarriesASchemaVersion() {
        val text = requireNotNull(resource("/recipes.json")).readText()
        assertTrue("recipes.json has no schemaVersion", text.contains("\"schemaVersion\""))
    }
}
