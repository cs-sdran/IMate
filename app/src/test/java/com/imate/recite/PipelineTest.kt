package com.imate.recite

import com.imate.recite.feature.importer.*
import com.imate.recite.feature.review.*
import com.imate.recite.core.data.remote.Evidence
import org.junit.Assert.*
import org.junit.Test

class PipelineTest {
    @Test fun chunkCoverageAndSourceVerification() {
        val lines = (1..30).map { SourceLine("D$it", "段 $it", "    $it " + "文本".repeat(70)) }
        val chunks = ChunkPlanner.plan(lines, 1000, 250)
        assertEquals(0, chunks.first().start); assertEquals(lines.size, chunks.last().end)
        chunks.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.start); assertTrue(b.overlapStart <= b.start) }
        assertTrue(chunks.all { it.lines.sumOf { line -> line.clean.length } <= 1250 })
        val source = SourceResolver.resolve(Evidence("D1", "D2", "1 文本"), lines)
        assertTrue(source.verified); assertTrue(source.rawExcerpt.startsWith("    1"))
        assertFalse(SourceResolver.resolve(Evidence("D2", "D1", "文本"), lines).verified)
        assertFalse(SourceResolver.resolve(Evidence("D1", "D2", "伪造"), lines).verified)
    }
    @Test fun normalizationAndCleanPreserveMeaning() {
        assertEquals(1.0, DuplicateDetector.similarity("1. Ｊava 8?", "Java 8"), 0.0)
        assertTrue(DuplicateDetector.similarity("Java 8", "Java 17") < 1.0)
        val line = SourceLine("D1", "段 1", "    int x = 2;")
        assertEquals(line, TextCleaner.clean(Extraction(listOf(line), emptyList())).lines.single())
    }

    @Test fun automaticDeduplicationRequiresExactNormalizedTitle() {
        assertEquals(DuplicateDetector.exactKey("1. Ｊava 8？"), DuplicateDetector.exactKey("Java 8"))
        assertNotEquals(DuplicateDetector.exactKey("Java 8"), DuplicateDetector.exactKey("Java 17"))
        assertNotEquals(DuplicateDetector.exactKey("Redis 过期策略"), DuplicateDetector.exactKey("Redis 淘汰策略"))
        assertTrue(DuplicateDetector.exactKey("1. ?").isBlank())
        assertNotEquals(DuplicateDetector.exactKey("1.2 API 的行为"), DuplicateDetector.exactKey("2 API 的行为"))
        assertEquals(DuplicateDetector.exactKey("1. 1.2 API 的行为"), DuplicateDetector.exactKey("1.2 API 的行为"))
        val a = "Java 17 中 HashMap 如何扩容以及为什么"
        val b = "Java 21 中 HashMap 如何扩容以及为什么"
        assertTrue(DuplicateDetector.similarity(a, b) >= 0.75)
        assertNotEquals(DuplicateDetector.exactKey(a), DuplicateDetector.exactKey(b))
    }
}
