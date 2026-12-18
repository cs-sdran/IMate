package com.imate.recite.feature.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.imate.recite.core.data.local.DocumentSource
import com.imate.recite.core.domain.*
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import org.xmlpull.v1.XmlPullParser
import java.io.*
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

private const val MAX_BYTES = 50L * 1024 * 1024
private const val MAX_CHARS = 2_000_000
@Serializable data class SourceLine(val anchor: String, val location: String, val raw: String, val clean: String = raw)
data class Extraction(val lines: List<SourceLine>, val diagnostics: List<String>)
data class ChunkPlan(val start: Int, val end: Int, val overlapStart: Int, val lines: List<SourceLine>)

class DocumentPipeline(private val context: Context) {
    val directory = File(context.filesDir, "documents").apply { mkdirs() }
    suspend fun stage(uri: Uri): DocumentSource {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "文档"
        val id = newId()
        val file = File(directory, id)
        var total = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            resolver.openInputStream(uri)?.use { input -> file.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_BYTES) { "文件超过 50 MB，请拆分" }
                    digest.update(buffer, 0, n); output.write(buffer, 0, n)
                }
            } } ?: error("无法读取所选文档")
            val signature = file.inputStream().use { input ->
                val buffer = ByteArray(8)
                var count = 0
                while (count < buffer.size) {
                    val n = input.read(buffer, count, buffer.size - count)
                    if (n < 0) break
                    count += n
                }
                buffer.copyOf(count)
            }
            val mime = when {
                signature.size >= 5 && String(signature, 0, 5, Charsets.US_ASCII) == "%PDF-" -> "application/pdf"
                signature.size >= 4 && signature[0] == 0x50.toByte() && signature[1] == 0x4b.toByte() -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                else -> error("仅支持文本 PDF 和 DOCX，老 .doc 请转换格式")
            }
            return DocumentSource(id, name, digest.digest().joinToString("") { "%02x".format(it) }, mime, total, file.name)
        } catch (e: Throwable) { file.delete(); throw e }
    }

    suspend fun extract(source: DocumentSource): Extraction {
        val file = File(directory, requireNotNull(source.privateFilePath))
        require(file.isFile && file.length() == source.byteSize) { "暂存文件已丢失或损坏，请重新选择" }
        return if (source.mimeType == "application/pdf") pdf(file) else docx(file)
    }

    private suspend fun pdf(file: File): Extraction {
        val lines = mutableListOf<SourceLine>()
        val diagnostics = mutableListOf<String>()
        var chars = 0
        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            require(!doc.isEncrypted) { "加密 PDF 请解密后导入" }
            require(doc.numberOfPages <= 500) { "PDF 超过 500 页，请拆分" }
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (page in 1..doc.numberOfPages) {
                coroutineContext.ensureActive()
                stripper.startPage = page; stripper.endPage = page
                val text = stripper.getText(doc)
                chars += text.length
                require(chars <= MAX_CHARS) { "文本超过 200 万字符，请拆分" }
                if (text.count { it.isLetterOrDigit() } < 5 || text.count { it == '\uFFFD' } > text.length / 10) {
                    diagnostics += "第 $page 页疑似扫描、空白或编码异常"
                }
                text.lineSequence().filter { it.isNotBlank() }.forEachIndexed { i, line ->
                    lines += SourceLine("P$page-S${i + 1}", "第 $page 页 · 第 ${i + 1} 行", line)
                }
            }
        }
        require(lines.isNotEmpty()) { "未提取到文本，扫描 PDF 请先转换为可复制文本" }
        return Extraction(lines, diagnostics)
    }

    private suspend fun docx(file: File): Extraction {
        var entries = 0
        var expanded = 0L
        var xml: ByteArray? = null
        ZipInputStream(file.inputStream().buffered()).use { zip ->
            while (true) {
                coroutineContext.ensureActive()
                val entry = zip.nextEntry ?: break
                require(++entries <= 5000) { "DOCX 压缩包条目超限" }
                val output = if (entry.name == "word/document.xml") ByteArrayOutputStream() else null
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val n = zip.read(buffer)
                    if (n < 0) break
                    expanded += n
                    require(expanded <= 100L * 1024 * 1024) { "DOCX 解压体积超限" }
                    if (output != null) {
                        require(output.size() + n <= 16 * 1024 * 1024) { "DOCX 正文 XML 过大" }
                        output.write(buffer, 0, n)
                    }
                }
                if (output != null) { require(xml == null) { "DOCX 正文重复" }; xml = output.toByteArray() }
                zip.closeEntry()
            }
        }
        val bytes = requireNotNull(xml) { "文档缺少 word/document.xml" }
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            setInput(ByteArrayInputStream(bytes), null)
        }
        val lines = mutableListOf<SourceLine>()
        var paragraph = StringBuilder()
        var tableRow: MutableList<String>? = null
        var cell = mutableListOf<String>()
        var chars = 0
        var inText = false
        fun append(text: String) {
            if (text.isBlank()) return
            chars += text.length
            require(chars <= MAX_CHARS) { "文本超过 200 万字符，请拆分" }
            val id = lines.size + 1
            lines += SourceLine("D$id", "第 $id 段/表格行", text)
        }
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            coroutineContext.ensureActive()
            require(event != XmlPullParser.DOCDECL) { "DOCX 不允许 DOCTYPE" }
            if (event == XmlPullParser.START_TAG) when (parser.name) {
                "tr" -> tableRow = mutableListOf()
                "tc" -> cell = mutableListOf()
                "p" -> paragraph = StringBuilder()
                "t" -> inText = true
                "tab" -> paragraph.append('\t')
                "br", "cr" -> paragraph.append('\n')
            } else if (event == XmlPullParser.TEXT && inText) paragraph.append(parser.text)
            else if (event == XmlPullParser.END_TAG) when (parser.name) {
                "t" -> inText = false
                "p" -> if (tableRow != null) cell.add(paragraph.toString()) else append(paragraph.toString())
                "tc" -> tableRow?.add(cell.joinToString("\n"))
                "tr" -> { append(tableRow.orEmpty().joinToString(" | ")); tableRow = null }
            }
            event = parser.nextToken()
            if (event == XmlPullParser.ENTITY_REF && parser.text != null && inText) paragraph.append(parser.text)
        }
        require(lines.isNotEmpty()) { "DOCX 正文没有可提取文本" }
        return Extraction(lines, emptyList())
    }
}

object TextCleaner {
    // Remove only repeated outer page lines and standalone page numbers at page edges.
    fun clean(extraction: Extraction): Extraction {
        val pages = extraction.lines.filter { it.anchor.startsWith("P") }.groupBy { it.anchor.substringBefore('-') }
        val edgeAnchors = pages.values.flatMap { it.take(1) + it.takeLast(1) }
        val repeated = edgeAnchors.groupingBy { it.raw.trim() }.eachCount().filterValues { it >= 3 }.keys
        val remove = edgeAnchors.filter { it.raw.trim() in repeated || it.raw.trim().matches(Regex("(?:第\\s*)?\\d+\\s*(?:页)?")) }.map { it.anchor }.toSet()
        val cleaned = extraction.lines.filterNot { it.anchor in remove }
        return extraction.copy(lines = cleaned, diagnostics = extraction.diagnostics + "清理 ${remove.size} 个重复页边/页码行")
    }
}

object ChunkPlanner {
    fun plan(lines: List<SourceLine>, limit: Int = 3000, overlap: Int = 350): List<ChunkPlan> {
        require(limit >= 2 && limit > overlap && overlap >= 0)
        val pieces = lines.flatMap { line ->
            if (line.clean.length <= limit) listOf(line) else buildList {
                var start = 0
                var index = 1
                while (start < line.clean.length) {
                    var end = (start + limit).coerceAtMost(line.clean.length)
                    if (end < line.clean.length && Character.isHighSurrogate(line.clean[end - 1])) end--
                    val text = line.clean.substring(start, end)
                    add(line.copy(anchor = "${line.anchor}-${index++}", raw = text, clean = text))
                    start = end
                }
            }
        }
        val plans = mutableListOf<ChunkPlan>()
        var start = 0
        while (start < pieces.size) {
            var end = start
            var size = 0
            while (end < pieces.size && (end == start || size + pieces[end].clean.length <= limit)) {
                size += pieces[end].clean.length; end++
            }
            var previous = start
            var retained = 0
            while (previous > 0 && retained + pieces[previous - 1].clean.length <= overlap) {
                previous--; retained += pieces[previous].clean.length
            }
            plans += ChunkPlan(start, end, previous, pieces.subList(previous, end).toList())
            start = end
        }
        return plans
    }
}
