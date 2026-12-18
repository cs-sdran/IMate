package com.imate.recite.feature.review

import com.imate.recite.core.data.remote.Evidence
import com.imate.recite.core.domain.normalizeName
import com.imate.recite.core.domain.normalizeTitle
import com.imate.recite.feature.importer.SourceLine
import kotlinx.serialization.Serializable

@Serializable data class ResolvedSource(val startAnchor: String, val endAnchor: String, val locator: String,
    val rawExcerpt: String, val verified: Boolean)
@Serializable data class DraftReplacement(val category: String, val title: String, val answer: String?, val confidence: Double?,
    val warningsJson: String, val anchorsJson: String)

object SourceResolver {
    fun resolve(evidence: Evidence, lines: List<SourceLine>): ResolvedSource {
        val start = lines.indexOfFirst { it.anchor == evidence.startAnchor }
        val end = lines.indexOfFirst { it.anchor == evidence.endAnchor }
        if (start < 0 || end < start) return ResolvedSource(evidence.startAnchor, evidence.endAnchor, "位置未核验", evidence.quote, false)
        val selected = lines.subList(start, end + 1)
        val clean = selected.joinToString("\n") { it.clean }
        val excerpt = selected.joinToString("\n") { it.raw }
        val good = evidence.quote.isNotBlank() && clean.replace(Regex("\\s+"), " ").contains(evidence.quote.replace(Regex("\\s+"), " "))
        return ResolvedSource(evidence.startAnchor, evidence.endAnchor, "${selected.first().location} — ${selected.last().location}", excerpt, good)
    }
}

object DuplicateDetector {
    // A decimal version at the start of a question is not a numbered list marker.
    fun exactKey(title: String): String = normalizeName(title)
        .replace(Regex("^\\d+(?:[、)]|\\.(?!\\d))\\s*"), "").trimEnd('?', '？').trimEnd()

    fun similarity(a: String, b: String): Double {
        val left = normalizeTitle(a); val right = normalizeTitle(b)
        if (left == right) return 1.0
        if (left.length < 5 || right.length < 5) return 0.0
        val x = left.windowed(2).toSet(); val y = right.windowed(2).toSet()
        return x.intersect(y).size.toDouble() / x.union(y).size
    }
}
