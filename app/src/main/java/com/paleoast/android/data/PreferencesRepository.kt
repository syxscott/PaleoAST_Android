package com.paleoast.android.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.paleoast.android.data.phylo.PhyloPicConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 用户偏好持久化 (DataStore Preferences)
 *
 *  - 主题 (system / light / dark)
 *  - 最近项目 (按时间戳严格保序, 最多 5 个)
 */
private val Context.dataStore by preferencesDataStore(name = "paleoast_prefs")

object PreferencesRepository {

    private val KEY_THEME = stringPreferencesKey("theme_mode")
    /** 语言: system / zh / en */
    private val KEY_LANGUAGE = stringPreferencesKey("language")
    /** 最近项目 — JSON 数组, 每项是 RecentProject.toJson() */
    private val KEY_RECENT_PROJECTS = stringPreferencesKey("recent_projects_json")
    /** v1.6.0+ PhyloPic 配置 JSON */
    private val KEY_PHYLOPIC_CONFIG = stringPreferencesKey("phylopic_config_json")
    private val MAX_RECENT = 5

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 主题 (system / light / dark) */
    fun themeFlow(): Flow<String> = appContext.dataStore.data.map { it[KEY_THEME] ?: "system" }

    suspend fun setTheme(mode: String) {
        appContext.dataStore.edit { it[KEY_THEME] = mode }
    }

    /** 语言 (system / zh / en) */
    fun languageFlow(): Flow<String> = appContext.dataStore.data.map { it[KEY_LANGUAGE] ?: "system" }

    suspend fun setLanguage(language: String) {
        appContext.dataStore.edit { it[KEY_LANGUAGE] = language }
    }

    /**
     * 最近项目列表 (按时间戳降序, 最新在前)
     *
     * 存储格式: JSON 数组, 每项是 RecentProject.toJson()
     *  - v0.4.0 用 StringSet + sortedDescending, 实际上按 path 字符串而非时间排序, 多个同目录项目顺序错乱
     *  - v0.5.0 改为完整 JSON 序列化, 按时间戳严格保序
     */
    fun recentProjectsFlow(): Flow<List<RecentProject>> = appContext.dataStore.data.map { prefs ->
        RecentProject.listFromJson(prefs[KEY_RECENT_PROJECTS])
    }

    suspend fun addRecentProject(project: RecentProject) {
        appContext.dataStore.edit { prefs ->
            val current = RecentProject.listFromJson(prefs[KEY_RECENT_PROJECTS])
            // 移除已存在的 (按 uri 去重)
            val withoutDup = current.filter { it.uri != project.uri }
            // 新加的放最前 (timestamp 自动是当前时间)
            val updated = listOf(project) + withoutDup
            // 限最多 MAX_RECENT 项
            val trimmed = updated.take(MAX_RECENT)
            prefs[KEY_RECENT_PROJECTS] = RecentProject.listToJson(trimmed)
        }
    }

    suspend fun clearRecentProjects() {
        appContext.dataStore.edit { it.remove(KEY_RECENT_PROJECTS) }
    }

    // ============ v1.6.0+ PhyloPic 配置 ============

    /** PhyloPic 配置 (JSON 序列化) */
    fun phylopicConfigFlow(): Flow<PhyloPicConfig> = appContext.dataStore.data.map { prefs ->
        PhyloPicConfig.fromJson(prefs[KEY_PHYLOPIC_CONFIG])
    }

    suspend fun setPhylopicConfig(config: PhyloPicConfig) {
        appContext.dataStore.edit { it[KEY_PHYLOPIC_CONFIG] = PhyloPicConfig.toJson(config) }
    }
}
