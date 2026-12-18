package com.imate.recite.core.data.local

import androidx.room.*
import com.imate.recite.core.domain.*
import kotlinx.serialization.Serializable

@Entity(indices = [Index(value = ["kind", "normalizedName"], unique = true)])
data class Category(@PrimaryKey val id: String = newId(), val name: String,
    val normalizedName: String = normalizeName(name), val sortOrder: Int = 0,
    val createdAt: Long = now(), val updatedAt: Long = createdAt,
    @ColumnInfo(defaultValue = "'GENERAL_CATEGORY'") val kind: String = BankKind.GENERAL_CATEGORY.name)

@Entity(foreignKeys = [ForeignKey(entity = Category::class, parentColumns = ["id"], childColumns = ["categoryId"])],
    indices = [Index(value = ["categoryId", "status"]), Index("status"), Index("normalizedTitleHash"), Index("updatedAt")])
data class Question(@PrimaryKey val id: String = newId(), val categoryId: String,
    val title: String, val answer: String? = null, val status: String = QuestionStatus.NOT_STARTED.name,
    val isFavorite: Boolean = false, val isFuzzy: Boolean = false,
    val normalizedTitleHash: String = titleHash(title), val createdAt: Long = now(), val updatedAt: Long = createdAt,
    val firstSeenAt: Long? = null, val masteredAt: Long? = null, val lastSeenAt: Long? = null)

@Entity(indices = [Index("fileHash")])
data class DocumentSource(@PrimaryKey val id: String = newId(), val originalName: String,
    val fileHash: String, val mimeType: String, val byteSize: Long, val privateFilePath: String?,
    val createdAt: Long = now(), val removedAt: Long? = null)

@Entity(foreignKeys = [
    ForeignKey(entity = Question::class, parentColumns = ["id"], childColumns = ["questionId"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = DocumentSource::class, parentColumns = ["id"], childColumns = ["documentId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("questionId"), Index("documentId")])
data class QuestionSource(@PrimaryKey val id: String = newId(), val questionId: String, val documentId: String?,
    val sourceNameSnapshot: String, val sourceHash: String, val locator: String, val rawExcerpt: String,
    val anchorVerified: Boolean, val createdAt: Long = now())

@Entity
data class StudySession(@PrimaryKey val singleton: Int = 1, val stateJson: String)

@Entity(foreignKeys = [ForeignKey(entity = DocumentSource::class, parentColumns = ["id"], childColumns = ["documentId"])],
    indices = [Index(value = ["documentId", "state"])])
data class ImportJob(@PrimaryKey val id: String = newId(), val documentId: String, val configFingerprint: String = "",
    val state: String = "STAGED", val totalChunks: Int = 0, val error: String? = null, val diagnostics: String = "",
    val reviewRevision: Long = 0, val createdAt: Long = now(), val updatedAt: Long = createdAt, val committedAt: Long? = null,
    @ColumnInfo(defaultValue = "'GENERAL'") val importMode: String = ImportMode.GENERAL.name,
    val targetBankId: String? = null, val targetBankNameSnapshot: String? = null,
    val parseModel: String? = null, val categoryCandidatesJson: String? = null)

@Entity(foreignKeys = [ForeignKey(entity = ImportJob::class, parentColumns = ["id"], childColumns = ["jobId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["jobId", "ordinal"], unique = true), Index(value = ["jobId", "state"]), Index("cacheKey")])
data class ImportChunk(@PrimaryKey val id: String = newId(), val jobId: String, val ordinal: Int,
    val primaryStart: Int, val primaryEnd: Int, val overlapStart: Int, val textRef: String,
    val cacheKey: String = "", val state: String = "PENDING", val attemptCount: Int = 0,
    val resultJson: String? = null, val lastError: String? = null)

@Entity
data class ParseCache(@PrimaryKey val cacheKey: String, val resultJson: String,
    val schemaVersion: Int = 1, val createdAt: Long = now())

@Entity(foreignKeys = [ForeignKey(entity = ImportJob::class, parentColumns = ["id"], childColumns = ["jobId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["jobId", "lifecycle"])])
data class ParseDraft(@PrimaryKey val id: String = newId(), val jobId: String, val chunkId: String?,
    val categorySuggestion: String?, val title: String, val answer: String?, val confidence: Double?,
    val warningsJson: String, val anchorsJson: String, val lifecycle: String = "ACTIVE", val edited: Boolean = false,
    val revision: Long = 0, val committedQuestionId: String? = null, val replacementJson: String? = null,
    val duplicateDecisionJson: String? = null)

@Entity(indices = [Index("jobId")])
data class ApiUsage(@PrimaryKey val id: String = newId(), val jobId: String?, val chunkId: String?,
    val model: String, val outcome: String = "PENDING", val inputTokens: Long? = null,
    val outputTokens: Long? = null, val estimatedCost: Double, val priceVersion: String,
    val createdAt: Long = now())

data class CategoryStats(val id: String, val name: String, val sortOrder: Int, val total: Int,
    val notStarted: Int, val learning: Int, val mastered: Int)
