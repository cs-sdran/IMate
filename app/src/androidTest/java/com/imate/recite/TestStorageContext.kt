package com.imate.recite

import android.content.Context
import android.content.ContextWrapper
import java.io.Closeable
import java.io.File
import java.nio.file.Files

internal class TestStorageContext(base: Context) : ContextWrapper(base), Closeable {
    private val root = Files.createTempDirectory(base.cacheDir.toPath(), "imate-test-").toFile()
    private val files = File(root, "files").apply { mkdirs() }
    private val cache = File(root, "cache").apply { mkdirs() }

    override fun getFilesDir(): File = files

    override fun getCacheDir(): File = cache

    override fun close() {
        root.deleteRecursively()
    }
}
