package com.imate.recite.core.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Category ADD COLUMN kind TEXT NOT NULL DEFAULT 'GENERAL_CATEGORY'")
        db.execSQL("DROP INDEX index_Category_normalizedName")
        db.execSQL("CREATE UNIQUE INDEX index_Category_kind_normalizedName ON Category(kind, normalizedName)")
        db.execSQL("ALTER TABLE ImportJob ADD COLUMN importMode TEXT NOT NULL DEFAULT 'GENERAL'")
        db.execSQL("ALTER TABLE ImportJob ADD COLUMN targetBankId TEXT")
        db.execSQL("ALTER TABLE ImportJob ADD COLUMN targetBankNameSnapshot TEXT")
        db.execSQL("ALTER TABLE ImportJob ADD COLUMN parseModel TEXT")
        db.execSQL("ALTER TABLE ImportJob ADD COLUMN categoryCandidatesJson TEXT")
        db.execSQL("""CREATE TABLE ParseDraft_new (
            id TEXT NOT NULL PRIMARY KEY, jobId TEXT NOT NULL, chunkId TEXT, categorySuggestion TEXT,
            title TEXT NOT NULL, answer TEXT, confidence REAL, warningsJson TEXT NOT NULL,
            anchorsJson TEXT NOT NULL, lifecycle TEXT NOT NULL, edited INTEGER NOT NULL, revision INTEGER NOT NULL,
            committedQuestionId TEXT, replacementJson TEXT, duplicateDecisionJson TEXT,
            FOREIGN KEY(jobId) REFERENCES ImportJob(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
        db.execSQL("""INSERT INTO ParseDraft_new (id,jobId,chunkId,categorySuggestion,title,answer,confidence,warningsJson,
            anchorsJson,lifecycle,edited,revision,committedQuestionId,replacementJson,duplicateDecisionJson)
            SELECT id,jobId,chunkId,categorySuggestion,title,answer,confidence,warningsJson,
            anchorsJson,lifecycle,edited,revision,committedQuestionId,replacementJson,duplicateDecisionJson FROM ParseDraft""")
        db.execSQL("DROP TABLE ParseDraft")
        db.execSQL("ALTER TABLE ParseDraft_new RENAME TO ParseDraft")
        db.execSQL("CREATE INDEX index_ParseDraft_jobId_lifecycle ON ParseDraft(jobId,lifecycle)")
        // The StudyRound decoder for v2 interprets legacy categoryId/null as a general scope.
        // Leave the original persisted queue and all progress untouched.
    }
}
