package com.movn.mcode.feature.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1SearchLogicTest {
    @Test
    fun emptyQueryMatchesAndTokensAreCaseInsensitive() {
        assertTrue(v1SearchMatches("任意内容", "  "))
        assertTrue(v1SearchMatches("深色模式 Theme", "theme 深色"))
        assertTrue(v1SearchMatches("Excel 表格预览", "EXCEL 预览"))
        assertFalse(v1SearchMatches("深色模式 Theme", "语言"))
    }
}
