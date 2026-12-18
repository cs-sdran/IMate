package com.imate.recite

import com.imate.recite.core.data.local.ParseDraft
import com.imate.recite.core.data.remote.Evidence
import com.imate.recite.core.domain.duplicateTitleKey
import com.imate.recite.feature.importer.*
import com.imate.recite.feature.review.DraftQuality
import com.imate.recite.feature.review.SourceResolver
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class NumberedQuestionParserTest {
    private val heading = TextStyle("Test-Bold", 11f)
    private val body = TextStyle("Test-Regular", 10f)
    private val section = TextStyle("Test-Bold", 21f)
    private fun line(page: Int, n: Int, text: String, style: TextStyle) = SourceLine("P$page-S$n", "第 $page 页 · 第 $n 行", text, style = style)

    @Test fun structuredQuestionsKeepWrappedTitlesAnswersAndRemoveDecoration() {
        val lines = listOf(
            line(1,1,"Q001 第一道问",heading), line(1,2,"题？",heading), line(1,3,"第一题完整答案。",body),
            line(1,4,"二、主题",section), line(1,5,"源码入口 示例",TextStyle("Test-Regular",8f)),
            line(2,1,"Q002 第二题？",heading), line(2,2,"    int count = 1;",body),
            line(2,3,"    count++;",TextStyle("Consolas",9f)), line(2,4,"Q003 第三题？",heading), line(2,5,"第三题答案。",body))
        val questions = requireNotNull(NumberedQuestionParser.parse(lines))
        assertEquals(3, questions.size)
        assertEquals("Q001 第一道问题？", questions[0].title)
        assertEquals("第一题完整答案。", questions[0].answer)
        assertTrue(questions[1].answer.contains("    count++;"))
        assertNull(NumberedQuestionParser.parse(lines.filterNot { it.clean.startsWith("Q002") }))
        assertNull(NumberedQuestionParser.parse(lines.map { it.copy(style = null) }))
    }

    @Test fun repeatedFooterWithPageNumbersAndChineseWrapsDoNotBecomeWarnings() {
        val lines = (1..3).flatMap { p -> listOf(line(p,1,"重复页眉",body), line(p,2,"Q00$p 示例？",heading), line(p,3,"回答$p",body), line(p,4,"参考答案 · 第 $p 页",TextStyle("Test-Regular",8f))) }
        val cleaned = TextCleaner.clean(Extraction(lines, emptyList())).lines
        assertEquals(6, cleaned.size)
        assertEquals(3, NumberedQuestionParser.parse(cleaned)!!.size)
        val wrapped = listOf(line(1,1,"原文跨行截",body), line(1,2,"断后依然完整",body))
        assertTrue(SourceResolver.resolve(Evidence("P1-S1","P1-S2","原文跨行截断后依然完整"),wrapped).verified)
    }

    @Test fun numberedChunkBoundariesAndCompleteDraftWins() {
        val lines = (1..9).flatMap { n -> listOf(line(n,1,"Q%03d 问题".format(n),heading), line(n,2,"原文".repeat(70),body)) }
        val plans = ChunkPlanner.plan(lines, limit=350, overlap=50)
        assertTrue(plans.all { NumberedQuestionParser.number(it.lines.first().clean) != null })
        assertEquals(lines, plans.flatMap { it.lines })
        fun draft(id: String, answer: String?, warnings: String, confidence: Double) = ParseDraft(id=id, jobId="test", chunkId="chunk", categorySuggestion=null,
            title="Q011 问题？", answer=answer, confidence=confidence, warningsJson=warnings, anchorsJson="[]")
        val missing = draft("missing",null,"[\"NO_ANSWER\",\"CROSS_CHUNK\"]",0.98)
        val cutoff = draft("partial","答案开头","[\"INCOMPLETE_ANSWER\",\"CROSS_CHUNK\"]",0.98)
        val complete = draft("complete","答案开头和完整内容","[]",0.9)
        assertEquals(complete, DraftQuality.prefer(cutoff, complete))
        assertEquals(complete, DraftQuality.bestFirst(listOf(missing,cutoff,complete)).first())
        assertEquals(duplicateTitleKey("Q011 问题？"), duplicateTitleKey("Q098 问题"))
        assertEquals(duplicateTitleKey("Q011 问题？"), duplicateTitleKey("问题"))
    }

    @Test fun suppliedPdfLocalRegressionWhenAvailable() {
        val path = System.getenv("IMATE_QA_TEST_LINES")
        assumeTrue("Optional real-PDF test input is not configured", !path.isNullOrBlank())
        val lines = Json.decodeFromString<List<SourceLine>>(File(requireNotNull(path)).readText())
        val clean = TextCleaner.clean(Extraction(lines, emptyList())).lines
        val questions = requireNotNull(NumberedQuestionParser.parse(clean))
        val expected = System.getenv("IMATE_QA_EXPECTED_COUNT")?.toIntOrNull() ?: 140
        assertEquals((1..expected).toList(),questions.map { it.number })
        assertTrue(questions.all { it.answer.isNotBlank() })
        assertEquals(expected,questions.map { duplicateTitleKey(it.title) }.toSet().size)
        assertTrue(questions.all { q -> q.lines.first().anchor.startsWith("P") && q.lines.last().anchor.startsWith("P") })
        assertTrue(questions.all { q -> !q.answer.contains("项目题 · 基础题 · 场景题") })
        assertTrue(questions.filter { it.number in setOf(11,23,37,50,62,75,88,102,114) }.all { it.answer.length > 30 })
    }
}
