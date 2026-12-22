package com.shadowsleuth.app.data

import android.content.Context
import com.shadowsleuth.app.data.engine.Fingerprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 指纹持久化缓存。
 *
 * v1 的 dHash 缓存只存在内存里,每次冷启动都要重新解码全部图片;
 * 这里把指纹按行落盘(纯文本,无第三方依赖),二次扫描只做 MediaStore 查询 +
 * 缓存比对,15000 张图从"数十秒解码"降到"约一秒"。
 *
 * 行格式(空格分隔,Long 的带符号十进制):
 * `id sizeBytes dateModifiedSec aHash dHash dHashV pHash`
 *
 * 失效规则:id + sizeBytes + dateModifiedSec 三元组任一变化即视为指纹过期。
 * 图片被编辑/替换后 MediaStore 的 DATE_MODIFIED 会更新,自动触发重算。
 */
class HashCacheStore(context: Context) {

    private val file: File = File(context.filesDir, "fingerprint_cache.txt")

    data class CacheEntry(
        val id: Long,
        val sizeBytes: Long,
        val dateModifiedSec: Long,
        val fingerprint: Fingerprint
    )

    /** 异步加载缓存;文件缺失或行损坏时跳过该行。 */
    suspend fun load(): Map<Long, CacheEntry> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyMap()
        val map = HashMap<Long, CacheEntry>(1024)
        try {
            file.forEachLine { line ->
                val parts = line.trim().split(' ')
                if (parts.size != 7) return@forEachLine
                val vals = LongArray(7)
                for (i in 0 until 7) {
                    vals[i] = parts[i].toLongOrNull() ?: return@forEachLine
                }
                map[vals[0]] = CacheEntry(
                    id = vals[0],
                    sizeBytes = vals[1],
                    dateModifiedSec = vals[2],
                    fingerprint = Fingerprint(
                        imageId = vals[0],
                        aHash = vals[3],
                        dHash = vals[4],
                        dHashV = vals[5],
                        pHash = vals[6]
                    )
                )
            }
        } catch (_: Exception) {
            // 读取中断则放弃已有部分,下次重建
            return@withContext emptyMap<Long, CacheEntry>().also { }
        }
        map
    }

    /**
     * 原子写入(临时文件 + rename),并按有效 id 集合修剪过期条目。
     */
    suspend fun save(entries: Map<Long, CacheEntry>, validIds: Set<Long>? = null) =
        withContext(Dispatchers.IO) {
            try {
                val filtered = if (validIds != null) {
                    entries.filterKeys { it in validIds }
                } else {
                    entries
                }
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.bufferedWriter().use { writer ->
                    filtered.values.forEach { e ->
                        val f = e.fingerprint
                        writer.write(
                            "${e.id} ${e.sizeBytes} ${e.dateModifiedSec} " +
                                "${f.aHash} ${f.dHash} ${f.dHashV} ${f.pHash}\n"
                        )
                    }
                }
                if (!tmp.renameTo(file)) {
                    file.delete()
                    tmp.renameTo(file)
                }
            } catch (_: Exception) {
                // 写失败不致命,内存缓存仍可用
            }
        }

    fun clearSync() {
        file.delete()
    }

    /** 缓存文件当前占用磁盘的字节数(文件不存在时为 0)。 */
    fun fileSizeBytes(): Long = if (file.exists()) file.length() else 0L
}
