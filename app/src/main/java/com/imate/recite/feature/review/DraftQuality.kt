package com.imate.recite.feature.review

import com.imate.recite.core.data.local.ParseDraft
import com.imate.recite.feature.importer.NumberedQuestionParser
import kotlinx.serialization.json.Json

object DraftQuality {
    const val LOCAL_STRUCTURED = "LOCAL_STRUCTURED"
    private val incompleteCodes = setOf("NO_ANSWER", "INCOMPLETE_ANSWER", "CROSS_BLOCK_INCOMPLETE", "TRUNCATED_AT_END", "CROSS_CHUNK")
    fun warnings(draft: ParseDraft): List<String> = Json.decodeFromString(draft.warningsJson)
    fun local(draft: ParseDraft): Boolean = LOCAL_STRUCTURED in warnings(draft)
    fun sameQuestion(a: ParseDraft, b: ParseDraft): Boolean {
        val left = DuplicateDetector.exactKey(a.title); val right = DuplicateDetector.exactKey(b.title)
        if (left.isNotBlank() && left == right) return true
        val number = NumberedQuestionParser.number(a.title) ?: return false
        return number == NumberedQuestionParser.number(b.title) && (left.startsWith(right) || right.startsWith(left))
    }
    fun completeness(draft: ParseDraft): Int = when {
        draft.answer.isNullOrBlank() -> 0
        local(draft) -> 3
        warnings(draft).any { it in incompleteCodes } -> 1
        else -> 2
    }
    fun prefer(a: ParseDraft, b: ParseDraft): ParseDraft {
        if (a.edited != b.edited) return if (a.edited) a else b
        val aScore = completeness(a); val bScore = completeness(b)
        if (aScore != bScore) return if (aScore > bScore) a else b
        if (a.answer != null && b.answer != null) {
            if (a.answer != b.answer && a.answer.contains(b.answer)) return a
            if (b.answer != a.answer && b.answer.contains(a.answer)) return b
        }
        return if ((b.confidence ?: 0.0) > (a.confidence ?: 0.0)) b else a
    }
    fun bestFirst(drafts: List<ParseDraft>): List<ParseDraft> = drafts.groupBy {
        DuplicateDetector.exactKey(it.title).takeIf(String::isNotBlank) ?: it.id
    }.values.flatMap { group ->
        val best = group.reduce(::prefer)
        listOf(best) + group.filter { it.id != best.id }
    }
}
