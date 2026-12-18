package com.imate.recite.core.domain

import kotlinx.serialization.Serializable
import java.text.Normalizer
import java.security.MessageDigest
import java.util.UUID

const val OTHER_ID = "00000000-0000-4000-8000-000000000001"
fun newId(): String = UUID.randomUUID().toString()
fun now(): Long = System.currentTimeMillis()
fun normalizeName(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
    .trim().replace(Regex("\\s+"), " ").lowercase(java.util.Locale.ROOT)
fun normalizeTitle(value: String): String = normalizeName(value)
    .replace(Regex("^\\d+[.、)]\\s*"), "").trimEnd('?', '？')
fun sha256(value: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(value)
    .joinToString("") { "%02x".format(it) }
fun titleHash(value: String): String = sha256(normalizeTitle(value).toByteArray())

@Serializable enum class QuestionStatus { NOT_STARTED, LEARNING, MASTERED }
@Serializable enum class StudyMode { RANDOM, ORDERED }
@Serializable enum class RoundState { ACTIVE, COMPLETED, EMPTY }
@Serializable enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable data class Preferences(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val answerFontScale: Float = 1f,
    val studyMode: StudyMode = StudyMode.RANDOM,
    val model: String = "deepseek-flash",
    val budget: Double = 1.0,
    val priceInput: Double = 0.3,
    val priceOutput: Double = 1.2
)

@Serializable data class UndoRecord(val questionId: String, val masteredAt: Long)
@Serializable data class StudyRound(
    val id: String = newId(),
    val categoryId: String? = null,
    val mode: StudyMode,
    val originalIds: List<String>,
    val activeIds: List<String> = originalIds,
    val cursor: Int = 0,
    val visitedIds: Set<String> = emptySet(),
    val masteredIds: Set<String> = emptySet(),
    val undo: UndoRecord? = null,
    val state: RoundState = if (originalIds.isEmpty()) RoundState.EMPTY else RoundState.ACTIVE
) {
    val currentId: String? get() = if (state == RoundState.ACTIVE) activeIds.getOrNull(cursor) else null
}

sealed interface StudyAction {
    data class Next(val currentId: String) : StudyAction
    data class Previous(val currentId: String) : StudyAction
    data class Master(val currentId: String, val time: Long) : StudyAction
    data class Undo(val questionId: String, val time: Long) : StudyAction
}
