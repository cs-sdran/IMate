package com.imate.recite.feature.review

import com.imate.recite.core.data.remote.Evidence
import com.imate.recite.core.domain.duplicateTitleKey
import com.imate.recite.feature.importer.SourceLine
import kotlinx.serialization.Serializable
import java.text.Normalizer

@Serializable data class ResolvedSource(val startAnchor: String, val endAnchor: String, val locator: String,
    val rawExcerpt: String, val verified: Boolean)
@Serializable data class DraftReplacement(val category: String?, val title: String, val answer: String?, val confidence: Double?,
    val warningsJson: String, val anchorsJson: String)

object SourceResolver {
    fun resolve(evidence: Evidence, lines: List<SourceLine>): ResolvedSource {
        val start = lines.indexOfFirst { it.anchor == evidence.startAnchor }
        val end = lines.indexOfFirst { it.anchor == evidence.endAnchor }
        if (start < 0 || end < start) return ResolvedSource(evidence.startAnchor, evidence.endAnchor, "位置未核验", evidence.quote, false)
        val selected = lines.subList(start, end + 1)
        val clean = selected.joinToString("\n") { it.clean }
        val excerpt = selected.joinToString("\n") { it.raw }
        fun comparable(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(Regex("[\\s\\p{Z}]+"), "")
        val query = comparable(evidence.quote)
        val good = query.isNotBlank() && comparable(clean).contains(query)
        return ResolvedSource(evidence.startAnchor, evidence.endAnchor, "${selected.first().location} — ${selected.last().location}", excerpt, good)
    }
}

object DuplicateDetector {
    // A decimal version at the start of a question is not a numbered list marker.
    fun exactKey(title: String): String = duplicateTitleKey(title)

    fun similarity(a: String, b: String): Double {
        val left = exactKey(a); val right = exactKey(b)
        if (left == right) return 1.0
        if (left.length < 5 || right.length < 5) return 0.0
        val x = left.windowed(2).toSet(); val y = right.windowed(2).toSet()
        return x.intersect(y).size.toDouble() / x.union(y).size
    }
}
