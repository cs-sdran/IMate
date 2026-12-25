package com.imate.recite

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.imate.recite.core.data.local.*
import com.imate.recite.core.data.remote.DeepSeekClient
import com.imate.recite.core.data.repository.LibraryRepository
import com.imate.recite.core.data.secrets.SecretStore
import com.imate.recite.core.domain.*
import com.imate.recite.feature.importer.DocumentPipeline
import com.imate.recite.feature.importer.ImportCoordinator
import com.imate.recite.feature.review.DraftQuality
import com.imate.recite.feature.review.ReviewRepository
import com.imate.recite.feature.review.ResolvedSource
import com.imate.recite.feature.settings.SettingsRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StructuredPdfImportTest {
    @Test fun reprocessesExistingJobLocallyAndRetainsHumanEdits() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = TestStorageContext(instrumentation.targetContext)
        PDFBoxResourceLoader.init(instrumentation.targetContext)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val pipeline = DocumentPipeline(context)
        val file = File(pipeline.directory, "fixture-${newId()}.pdf")
        try {
            PDDocument().use { doc ->
                val page = PDPage(); doc.addPage(page)
                PDPageContentStream(doc, page).use { stream ->
                    for (n in 1..3) {
                        val y = 730f - n * 100
                        stream.beginText(); stream.setFont(PDType1Font.HELVETICA_BOLD, 12f)
                        stream.newLineAtOffset(50f, y); stream.showText("Q00$n Interview question $n?"); stream.endText()
                        stream.beginText(); stream.setFont(PDType1Font.HELVETICA, 10f)
                        stream.newLineAtOffset(50f, y - 18); stream.showText("This is the complete answer for question $n."); stream.endText()
                    }
                }
                doc.save(file)
            }
            val library = LibraryRepository(db); library.initialize()
            val project = library.saveProject("Structured test")
            val source = DocumentSource(originalName="fixture.pdf", fileHash=sha256(file.readBytes()), mimeType="application/pdf", byteSize=file.length(), privateFilePath=file.name)
            val job = ImportJob(documentId=source.id, state="REVIEW", importMode=ImportMode.PROJECT.name, targetBankId=project)
            val imports = db.imports(); imports.insertDocument(source); imports.insertJob(job)
            val oldChunk = ImportChunk(jobId=job.id, ordinal=0, primaryStart=0, primaryEnd=1, overlapStart=0, textRef="old-fixture", state="SUCCESS")
            imports.insertChunk(oldChunk)
            fun draft(title: String, answer: String?, edited: Boolean = false) = ParseDraft(jobId=job.id, chunkId=oldChunk.id,
                categorySuggestion=null,title=title,answer=answer,confidence=0.5,warningsJson="[\"CROSS_CHUNK\"]",anchorsJson="[]",edited=edited)
            val first = draft("Q001 Interview question 1?", "Truncated")
            val duplicate = draft("Q001 Interview question 1?", null)
            val edited = draft("Rephrased by human", "Human revision", true).copy(anchorsJson = Json.encodeToString(ListSerializer(ResolvedSource.serializer()),
                listOf(ResolvedSource("P1-S3", "P1-S4", "Page 1", "Q002 Interview question 2?", true))))
            listOf(first, duplicate, edited).forEach { imports.insertDraft(it) }
            val secrets = object : SecretStore {
                override fun save(key: String) = Unit
                override fun clear() = Unit
                override fun configured() = false
                override fun get(): String? = error("Local repair must not access the API key")
            }
            val importer = ImportCoordinator(db,pipeline,DeepSeekClient(secrets),SettingsRepository(instrumentation.targetContext))
            assertEquals(3, importer.repairLocal(job.id))
            val saved = imports.drafts(job.id)
            val active = saved.filter { it.lifecycle == "ACTIVE" }
            assertEquals(3, active.size)
            assertEquals(2, active.count(DraftQuality::local))
            assertEquals("Human revision", active.first { it.id == edited.id }.answer)
            assertNotNull(active.first { it.id == edited.id }.replacementJson)
            assertEquals("SUPERSEDED", imports.draft(first.id)!!.lifecycle)
            assertEquals("SUPERSEDED", imports.draft(duplicate.id)!!.lifecycle)
            assertTrue(imports.usage(job.id).isEmpty())
            val review = ReviewRepository(db)
            val summary = review.confirm(job.id, imports.job(job.id)!!.reviewRevision, emptyMap(), true)
            assertEquals(3, summary.added)
            assertEquals(3, db.library().questions(BankKind.PROJECT.name, project).size)
        } finally { context.close(); db.close() }
    }
}
