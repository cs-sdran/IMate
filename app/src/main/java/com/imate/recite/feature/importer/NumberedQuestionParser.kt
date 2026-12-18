package com.imate.recite.feature.importer

data class NumberedQuestion(val number: Int, val title: String, val answer: String, val lines: List<SourceLine>)

/** Local extraction is used only for an unambiguous numbered question list with distinct PDF heading typography. */
object NumberedQuestionParser {
    private val markerPattern = Regex("^\\s*Q\\s*(\\d{1,4})\\s+\\S", RegexOption.IGNORE_CASE)
    private val sectionPattern = Regex("^[一二三四五六七八九十百]+[、.．]\\s*\\S")
    fun number(text: String): Int? = markerPattern.find(text)?.groupValues?.get(1)?.toIntOrNull()

    fun parse(lines: List<SourceLine>): List<NumberedQuestion>? {
        val starts = lines.indices.filter { number(lines[it].clean) != null }
        if (starts.size < 3 || starts.map { number(lines[it].clean) } != (1..starts.size).toList()) return null
        val headingStyle = lines[starts.first()].style ?: return null
        if (starts.any { lines[it].style != headingStyle }) return null
        val groups = starts.mapIndexed { index, start -> lines.subList(start, starts.getOrNull(index + 1) ?: lines.size) }
        val boundaries = groups.map { group -> group.indexOfFirst { it.style != headingStyle } }
        if (boundaries.any { it <= 0 }) return null
        val firstAnswerStyles = groups.zip(boundaries).map { (group, boundary) -> group[boundary].style ?: return null }
        val answerStyle = firstAnswerStyles.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
        if (firstAnswerStyles.any { it != answerStyle } || answerStyle == headingStyle) return null
        if (headingStyle.font == answerStyle.font && headingStyle.size <= answerStyle.size) return null
        return groups.zip(boundaries).mapIndexed { index, (group, boundary) ->
            val heading = group.take(boundary)
            val body = group.drop(boundary).toMutableList()
            // A chapter heading/source-entry label at the tail belongs to the next question section.
            // Require a distinct font size/style before treating such a line as decoration.
            val sectionStart = body.indexOfFirst { line ->
                val style = line.style
                style != null && style.size > headingStyle.size * 1.25f && sectionPattern.containsMatchIn(line.clean.trim())
            }
            if (sectionStart >= 0) {
                val metadata = body.drop(sectionStart)
                if (metadata.drop(1).any { line -> line.style == answerStyle || !line.clean.trim().startsWith("源码入口") }) return null
                repeat(body.size - sectionStart) { body.removeAt(body.lastIndex) }
            }
            if (body.isEmpty() || body.any { it.style == null } || body.first().style != answerStyle) return null
            // Unnumbered lines styled exactly like a question are ambiguous: retain AI review rather than omit one.
            if (body.any { it.style == headingStyle }) return null
            val title = joinHeading(heading)
            val answer = body.joinToString("\n") { it.raw.trimEnd() }
            if (title.isBlank() || answer.isBlank() || title.length > 20_000 || answer.length > 200_000 || (heading + body).sumOf { it.raw.length } > 200_000) return null
            NumberedQuestion(index + 1, title, answer, heading + body)
        }
    }

    private fun joinHeading(lines: List<SourceLine>): String = buildString {
        lines.forEach { line ->
            val next = line.clean.trim()
            if (isNotEmpty() && next.isNotEmpty() && last().isLetterOrDigit() && next.first().isLetterOrDigit() &&
                last().code < 128 && next.first().code < 128) append(' ')
            append(next)
        }
    }
}
