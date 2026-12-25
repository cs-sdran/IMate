package com.imate.recite

import com.imate.recite.core.ui.AnswerBlock
import com.imate.recite.core.ui.answerBlocks
import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerBlocksTest {
    @Test fun keepsCodeIndentationAndSeparatesMarkdownSections() {
        val source = "## 实现\n这是说明。\n\n```kotlin\nfun answer() {\n    println(42)\n}\n```\n\n- 结论"
        assertEquals(listOf(
            AnswerBlock("## 实现"),
            AnswerBlock("这是说明。"),
            AnswerBlock("fun answer() {\n    println(42)\n}", "kotlin"),
            AnswerBlock("- 结论")
        ), answerBlocks(source))
    }

    @Test fun preservesInnerFencesAndAnUnclosedCodeBlock() {
        val source = "~~~~text\n~~~\n    inner\n~~~\n\n    last line"
        assertEquals(listOf(AnswerBlock("~~~\n    inner\n~~~\n\n    last line", "text")), answerBlocks(source))
    }
}
