package com.vishruth.linq.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class AppResultTest {

    @Test
    fun appResultOfReturnsSuccess() {
        assertEquals(AppResult.Success(3), appResultOf { 1 + 2 })
    }

    @Test
    fun appResultOfCapturesException() {
        val result = appResultOf<Int> { error("boom") }
        val failure = assertIs<AppResult.Failure>(result)
        assertEquals("boom", failure.error.message)
    }

    @Test
    fun mapTransformsSuccessOnly() {
        assertEquals(AppResult.Success(4), AppResult.Success(2).map { it * 2 })
        val failure: AppResult<Int> = AppResult.Failure(AppError("x"))
        assertNull(failure.map { it * 2 }.getOrNull())
    }
}
