package com.shadowsleuth.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 应用内更新检查:查询 GitHub 最新 Release。
 * 仅在用户主动点击"检查更新"时联网;其余时间应用保持完全离线。
 */
object UpdateChecker {

    private const val LATEST_API =
        "https://api.github.com/repos/th2006464/ShadowSleuth/releases/latest"

    data class ReleaseInfo(
        val tagName: String,      // 如 "v2.5.0"
        val name: String,         // Release 标题
        val notes: String,        // 更新说明(正文)
        val apkUrl: String,       // APK 下载直链
        val apkBytes: Long        // APK 大小(字节)
    )

    /** 拉取最新 Release;网络失败或无 APK 资产时返回 null。 */
    suspend fun fetchLatest(): ReleaseInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(LATEST_API).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            try {
                if (conn.responseCode != 200) return@runCatching null
                parse(conn.inputStream.bufferedReader().use { it.readText() })
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun parse(body: String): ReleaseInfo? {
        val root = JSONObject(body)
        val assets = root.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                return ReleaseInfo(
                    tagName = root.optString("tagName", ""),
                    name = root.optString("name", ""),
                    notes = root.optString("body", ""),
                    apkUrl = asset.optString("browser_download_url"),
                    apkBytes = asset.optLong("size", 0L)
                )
            }
        }
        return null
    }

    /** 语义化版本比较:远端 tag(v2.5.0)是否比本地 current(2.4.0)新。 */
    fun isNewer(current: String, tag: String): Boolean {
        val a = current.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        val b = tag.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrNull(i) ?: 0
            val y = b.getOrNull(i) ?: 0
            if (x != y) return y > x
        }
        return false
    }
}
