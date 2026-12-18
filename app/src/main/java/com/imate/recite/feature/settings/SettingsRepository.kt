package com.imate.recite.feature.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.imate.recite.core.domain.Preferences
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.settings by preferencesDataStore("settings")
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settings
    private val key = stringPreferencesKey("preferences")
    val preferences = store.data.map { data -> data[key]?.let { Json.decodeFromString<Preferences>(it) } ?: Preferences() }
    suspend fun save(preferences: Preferences) {
        require(preferences.answerFontScale in 0.8f..1.6f && preferences.budget.isFinite() && preferences.budget > 0 &&
            preferences.priceInput.isFinite() && preferences.priceInput >= 0 && preferences.priceOutput.isFinite() && preferences.priceOutput >= 0)
        require(preferences.model.matches(Regex("[A-Za-z0-9_.-]{1,100}"))) { "模型名称不合法" }
        store.edit { it[key] = Json.encodeToString(Preferences.serializer(), preferences) }
    }
}
