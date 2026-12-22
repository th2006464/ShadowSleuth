package com.shadowsleuth.app.data.engine

/**
 * 多索引哈希(Multi-Index Hashing)LSH 桶索引,用于汉明空间的近邻候选检索。
 *
 * v1 的错误在这里修正:旧实现把 64-bit dHash 切成 8 个 8-bit 块,鸽笼原理只保证
 * 汉明距离 ≤ 7 的对必然共享至少一个桶,而判定阈值却设为 10 —— 距离 8~10 且差异
 * 分散在 ≥ 9 个块的相似对会被静默漏掉。这正是"该找到的相似图没找到"的根源之一。
 *
 * 正确做法:把 64 位切成 16 个 4-bit 块。差异 d ≤ 15 的两张图至多"杀死" 15 个块,
 * 必然共享至少一个完全相同的 4-bit 块 —— 覆盖全部判定阈值(最大 15)。
 *
 * 代价:桶粒度变细(每桶平均 n/16 个条目),候选数比 8-bit 块多,
 * 但去重后的汉明距离计算仍是几次 XOR + bitCount,毫秒级。
 */
class LshIndex(private val capacityHint: Int = 1024) {

    companion object {
        /** 64 = 16 块 × 4 位 */
        const val CHUNKS = 16
        const val CHUNK_BITS = 4
        const val BUCKET_VALUES = 1 shl CHUNK_BITS // 16

        /** 该索引保证能召回的最大汉明距离(鸽笼原理:CHUNKS - 1)。 */
        const val GUARANTEED_RECALL_DISTANCE = CHUNKS - 1 // 15
    }

    private val seedCapacity = maxOf(16, capacityHint / (CHUNKS * BUCKET_VALUES))
    private val buckets = Array(CHUNKS) { Array(BUCKET_VALUES) { IntList(seedCapacity) } }
    private var size = 0

    /** 登记一条指纹(以数组下标作为条目标识)。 */
    fun add(index: Int, hash: Long) {
        for (chunk in 0 until CHUNKS) {
            val key = ((hash ushr (chunk * CHUNK_BITS)) and 0xFL).toInt()
            buckets[chunk][key].add(index)
        }
        size++
    }

    fun size(): Int = size

    /**
     * 查询与 hash 汉明距离 ≤ [GUARANTEED_RECALL_DISTANCE] 的所有已登记条目下标。
     * 返回前已去重;包含查询者自身时由调用方过滤(本类不知道"自身"是谁)。
     */
    fun query(hash: Long, out: IntArray): Int {
        require(out.size >= size) { "out buffer must hold all entries" }
        val seen = BooleanArray(size)
        var count = 0
        for (chunk in 0 until CHUNKS) {
            val key = ((hash ushr (chunk * CHUNK_BITS)) and 0xFL).toInt()
            val list = buckets[chunk][key]
            for (i in 0 until list.size) {
                val idx = list.get(i)
                if (!seen[idx]) {
                    seen[idx] = true
                    out[count++] = idx
                }
            }
        }
        return count
    }

    /** 轻量可增长 Int 数组,避免装箱。 */
    private class IntList(initialCapacity: Int) {
        private var data = IntArray(initialCapacity)
        var size: Int = 0
            private set

        fun add(value: Int) {
            if (size == data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = value
        }

        fun get(i: Int): Int = data[i]
    }
}
