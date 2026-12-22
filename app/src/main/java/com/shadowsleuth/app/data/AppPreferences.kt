package com.shadowsleuth.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.shadowsleuth.app.data.engine.Matcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "app_preferences")

/** 结果页排序键。 */
enum class GroupSortKey(val label: String) {
    SIMILARITY("相似度"),
    WASTED_SPACE("可释放空间"),
    NEWEST("最新时间"),
    GROUP_SIZE("图片数量");

    companion object {
        fun fromName(name: String?): GroupSortKey =
            entries.firstOrNull { it.name == name } ?: SIMILARITY
    }
}

/**
 * 应用偏好设置（除主题外的其他开关）
 */
class AppPreferences(private val context: Context) {

    companion object {
        private val DELETE_PERMISSION_ENABLED = booleanPreferencesKey("delete_permission_enabled")
        private val SENSITIVITY = intPreferencesKey("match_sensitivity")
        private val MIN_SIZE_KB = intPreferencesKey("min_size_kb")
        private val SORT_KEY = stringPreferencesKey("result_sort_key")
        private val SORT_ASCENDING = booleanPreferencesKey("result_sort_ascending")
    }

    /** 删除权限开关（默认 false，必须用户手动开启） */
    val deletePermissionEnabled: Flow<Boolean> = context.appDataStore.data
        .map { preferences -> preferences[DELETE_PERMISSION_ENABLED] ?: false }

    suspend fun setDeletePermissionEnabled(enabled: Boolean) {
        context.appDataStore.edit { preferences ->
            preferences[DELETE_PERMISSION_ENABLED] = enabled
        }
    }

    /** 匹配灵敏度(0 宽松 / 1 均衡 / 2 严格,默认 1) */
    val sensitivity: Flow<Matcher.Sensitivity> = context.appDataStore.data
        .map { preferences ->
            when (preferences[SENSITIVITY] ?: 1) {
                0 -> Matcher.Sensitivity.LOOSE
                2 -> Matcher.Sensitivity.STRICT
                else -> Matcher.Sensitivity.BALANCED
            }
        }

    suspend fun setSensitivity(value: Matcher.Sensitivity) {
        context.appDataStore.edit { preferences ->
            preferences[SENSITIVITY] = when (value) {
                Matcher.Sensitivity.LOOSE -> 0
                Matcher.Sensitivity.BALANCED -> 1
                Matcher.Sensitivity.STRICT -> 2
            }
        }
    }

    /** 忽略小于该大小(KB)的图片,默认 50 */
    val minSizeKb: Flow<Int> = context.appDataStore.data
        .map { preferences -> preferences[MIN_SIZE_KB] ?: 50 }

    suspend fun setMinSizeKb(kb: Int) {
        context.appDataStore.edit { preferences ->
            preferences[MIN_SIZE_KB] = kb.coerceIn(0, 500)
        }
    }

    /** 结果排序:排序键与方向,默认相似度降序 */
    val sortKey: Flow<GroupSortKey> = context.appDataStore.data
        .map { preferences -> GroupSortKey.fromName(preferences[SORT_KEY]) }

    val sortAscending: Flow<Boolean> = context.appDataStore.data
        .map { preferences -> preferences[SORT_ASCENDING] ?: false }

    suspend fun setSort(key: GroupSortKey, ascending: Boolean) {
        context.appDataStore.edit { preferences ->
            preferences[SORT_KEY] = key.name
            preferences[SORT_ASCENDING] = ascending
        }
    }
}
