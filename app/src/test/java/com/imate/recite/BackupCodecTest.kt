package com.imate.recite

import com.imate.recite.core.domain.*
import com.imate.recite.feature.settings.*
import org.junit.Assert.*
import org.junit.Test

class BackupCodecTest {
    @Test fun roundTripAndRejectInvalid() {
        val dto = BackupDto(BackupCodec.FORMAT, 1, "2026-12-18T00:00:00Z", Counts(1, 0, 0), listOf(BackupCategory(OTHER_ID,"其他",0)), emptyList(), emptyList(), DisplayPreferences(ThemeMode.SYSTEM,1f,StudyMode.RANDOM))
        fun bytes(data: BackupDto) = BackupCodec.json.encodeToString(BackupDto.serializer(), data).toByteArray()
        assertEquals(dto, BackupCodec.validate(bytes(dto)))
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.validate(bytes(dto.copy(formatVersion = 3))) }
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.validate(bytes(dto.copy(counts = Counts(2, 0, 0)))) }
    }

    @Test fun v1WithoutKindAndV2SameNameAcrossTypes() {
        val preferences = DisplayPreferences(ThemeMode.SYSTEM, 1f, StudyMode.ORDERED)
        val legacy = """{"format":"android-recite-backup","formatVersion":1,"exportedAt":"2026-12-18T00:00:00Z","counts":{"categories":1,"questions":0,"sources":0},"categories":[{"id":"$OTHER_ID","name":"其他","sortOrder":0}],"questions":[],"sources":[],"preferences":{"theme":"SYSTEM","answerFontScale":1.0,"studyMode":"ORDERED"}}"""
        assertEquals(BankKind.GENERAL_CATEGORY, BackupCodec.validate(legacy.toByteArray()).categories.single().kind)
        val general = BackupCategory(newId(), "Redis", 1)
        val project = BackupCategory(newId(), "Redis", 1, BankKind.PROJECT)
        val question = BackupQuestion(newId(), project.id, "Redis?", "答案", QuestionStatus.MASTERED, true, false, 1, 1, 1, 2, 2)
        val dto = BackupDto(BackupCodec.FORMAT, 2, "2026-12-18T00:00:00Z", Counts(3, 1, 0), listOf(BackupCategory(OTHER_ID, "其他", 0), general, project), listOf(question), emptyList(), preferences)
        fun bytes(value: BackupDto) = BackupCodec.json.encodeToString(BackupDto.serializer(), value).toByteArray()
        assertEquals(dto, BackupCodec.validate(bytes(dto)))
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.validate(bytes(dto.copy(categories = dto.categories.map { it.copy(kind = BankKind.GENERAL_CATEGORY) }))) }
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.validate(legacy.replace("\"formatVersion\":1", "\"formatVersion\":2").toByteArray()) }
    }
}
