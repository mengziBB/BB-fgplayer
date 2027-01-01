package com.bbfg.player.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [2027-01-01 优化 15] MpvCommandParser 单元测试（JVM 无 libbbfg_core.so 时覆盖 Kotlin 回退路径，
 * 与 rust-core/src/mpv_cmd.rs 的测试用例保持对拍语义）。
 */
class MpvCommandParserTest {
    @Test
    fun splitsBasicAndWhitespace() {
        assertEquals(
            listOf("loadfile", "a.mp4", "replace"),
            MpvCommandParser.parse("loadfile  a.mp4   replace"),
        )
        assertEquals(emptyList<String>(), MpvCommandParser.parse("   "))
        assertEquals(emptyList<String>(), MpvCommandParser.parse(""))
    }

    @Test
    fun quotesAndEscapesMatchRustSemantics() {
        assertEquals(
            listOf("set", "my title", "value"),
            MpvCommandParser.parse("set \"my title\" value"),
        )
        assertEquals(
            listOf("set", "single quoted", "x"),
            MpvCommandParser.parse("set 'single quoted' x"),
        )
        assertEquals(listOf("a b", "c"), MpvCommandParser.parse("a\\ b c"))
        val escapedInput = "\"a\\\"b\" \"c\\\\d\" \"e\\\$f\" \"g\\`h\""
        assertEquals(
            listOf("a\"b", "c\\d", "e\$f", "g`h"),
            MpvCommandParser.parse(escapedInput),
        )
        assertEquals(listOf("a\\nb"), MpvCommandParser.parse("\"a\\nb\""))
        assertEquals(listOf("unterminated"), MpvCommandParser.parse("\"unterminated"))
        assertEquals(listOf("unterminated"), MpvCommandParser.parse("'unterminated"))
    }

    @Test
    fun emptyQuotedTokensAndUnicode() {
        assertEquals(listOf(""), MpvCommandParser.parse("\"\""))
        assertEquals(listOf(""), MpvCommandParser.parse("''"))
        assertEquals(listOf("a", "", "b"), MpvCommandParser.parse("a \"\" b"))
        assertEquals(
            listOf("set", "标题", "中文", "测试.mp4"),
            MpvCommandParser.parse("set 标题 中文 测试.mp4"),
        )
        assertEquals(listOf("路径 / 电影"), MpvCommandParser.parse("\"路径 / 电影\" "))
        assertEquals(listOf("trailing\\"), MpvCommandParser.parse("trailing\\"))
    }
}
