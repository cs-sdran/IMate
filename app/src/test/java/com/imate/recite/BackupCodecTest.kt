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
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.validate(bytes(dto.copy(formatVersion = 2))) }
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.validate(bytes(dto.copy(counts = Counts(2, 0, 0)))) }
    }
}
