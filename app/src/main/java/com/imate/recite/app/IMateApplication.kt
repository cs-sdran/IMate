package com.imate.recite.app

import android.app.Application
import androidx.room.Room
import com.imate.recite.core.data.local.AppDatabase
import com.imate.recite.core.data.local.MIGRATION_1_2
import com.imate.recite.core.data.remote.DeepSeekClient
import com.imate.recite.core.data.repository.LibraryRepository
import com.imate.recite.core.data.secrets.KeystoreSecretStore
import com.imate.recite.feature.importer.*
import com.imate.recite.feature.review.ReviewRepository
import com.imate.recite.feature.settings.*
import com.imate.recite.feature.study.StudyRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class IMateApplication : Application() {
    lateinit var container: AppContainer
        private set
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
        container = AppContainer(this)
    }
}

class AppContainer(application: Application) {
    private val database = Room.databaseBuilder(application, AppDatabase::class.java, "imate.db").addMigrations(MIGRATION_1_2).build()
    val library = LibraryRepository(database)
    val study = StudyRepository(database)
    val settings = SettingsRepository(application)
    val secrets = KeystoreSecretStore(application)
    val client = DeepSeekClient(secrets)
    val importer = ImportCoordinator(database, DocumentPipeline(application), client, settings)
    val review = ReviewRepository(database)
    val backups = BackupService(application, database, settings)
}
