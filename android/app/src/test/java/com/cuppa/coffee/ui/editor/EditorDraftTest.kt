package com.cuppa.coffee.ui.editor

import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.testing.Fixtures
import org.junit.Assert.*
import org.junit.Test

class EditorDraftTest {
    private val id = "custom-12345678-1234-4123-8123-123456789abc"
    private val stamp = "2026-01-01T00:00:00.000Z"

    @Test fun emptyDraftRetainsFieldPaths() {
        val result = EditorDraft().validate(id, stamp, stamp) as Result.Fail
        assertTrue(result.issues.any { it.path == "/doseGrams" })
        assertTrue(result.issues.any { it.path == "/title" })
    }

    @Test fun stageTimeRequiresWholeSecondsOrClockTime() {
        assertEquals(65, parseTime("1:05"))
        assertNull(parseTime("1:60"))
        assertNull(parseTime("1e2"))
    }

    @Test fun everyCatalogMethodRoundTripsAsIndependentCustomCopy() {
        Fixtures.catalog.recipes.forEach { source ->
            val result = EditorDraft.from(source).validate(id, stamp, stamp)
            assertEquals(source.copy(id = id, provenance = null, createdAt = stamp, updatedAt = stamp),
                (result as Result.Ok).value.wire)
        }
    }

    @Test fun editTimeAdvancesEvenAfterClockRollback() {
        assertEquals("2026-01-01T00:00:00.001Z", editTimestamp(0, stamp))
    }
}
