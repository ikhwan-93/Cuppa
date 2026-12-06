package com.cuppa.coffee.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IssuesTest {

    @Test
    fun okCarriesItsValue() {
        val result: Result<Int> = ok(1)
        assertEquals(Result.Ok(1), result)
    }

    @Test
    fun failCarriesExactlyItsIssues() {
        val expected = issue("/a", IssueCode.REQUIRED)
        val result: Result<Int> = fail(listOf(expected))
        assertEquals(Result.Fail(listOf(expected)), result)
    }

    @Test
    fun firstIssueReturnsTheHeadOrNull() {
        val head = issue("/a", IssueCode.REQUIRED)
        assertEquals(head, firstIssue(listOf(head, issue("/b", IssueCode.OUT_OF_RANGE))))
        assertNull(firstIssue(emptyList()))
    }

    @Test
    fun issueCodesMatchTheWebContract() {
        assertEquals(
            listOf(
                "INVALID_JSON",
                "TOO_LARGE",
                "UNSUPPORTED_VERSION",
                "INVALID_FIELD",
                "REQUIRED",
                "OUT_OF_RANGE",
                "DUPLICATE_ID",
                "SCHEDULE_INVALID",
                "LIMIT_EXCEEDED",
                "STORAGE_FAILED",
            ),
            IssueCode.entries.map { it.name },
        )
    }
}
