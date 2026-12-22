package com.shadowsleuth.app.data.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * LSH 索引完整性测试:对拍暴力解,验证"距离 ≤ 15 必然召回"。
 * 这是对 v1 漏报 bug(8-bit 块 + 阈值 10)的回归防线。
 */
class LshIndexTest {

    @Test
    fun `guaranteed recall up to distance 15`() {
        val rnd = Random(1234)
        val n = 300
        val hashes = LongArray(n) { rnd.nextLong() }

        val index = LshIndex(n)
        hashes.forEachIndexed { i, h -> index.add(i, h) }

        val buf = IntArray(n)
        // 对每对验证:距离 ≤ 15 时必然互为候选
        for (i in 0 until n) {
            val candidates = index.query(hashes[i], buf)
            val set = HashSet<Int>()
            for (k in 0 until candidates) set.add(buf[k])
            set.remove(i)
            for (j in 0 until n) {
                if (i == j) continue
                val d = PerceptualHasher.hamming(hashes[i], hashes[j])
                if (d <= LshIndex.GUARANTEED_RECALL_DISTANCE) {
                    assertTrue(
                        "距离 $d 的对 ($i,$j) 未被召回",
                        j in set
                    )
                }
            }
        }
    }

    @Test
    fun `planted near duplicates are always recalled`() {
        val rnd = Random(99)
        val n = 200
        val hashes = LongArray(n) { rnd.nextLong() }

        val index = LshIndex(n)
        hashes.forEachIndexed { i, h -> index.add(i, h) }

        val buf = IntArray(n)
        // 构造距离 1..15 的变体,逐一确认能召回原像
        for (i in 0 until n step 5) {
            for (dist in 1..15) {
                val variant = flipBits(hashes[i], dist, rnd)
                assertEquals(dist, PerceptualHasher.hamming(hashes[i], variant))
                val candidates = index.query(variant, buf)
                assertTrue(
                    "距离 $dist 的变体未召回原图 $i",
                    (0 until candidates).any { buf[it] == i }
                )
            }
        }
    }

    @Test
    fun `identical hash distance zero always recalled`() {
        val index = LshIndex(8)
        index.add(0, 0x1234567890ABCDEFL)
        index.add(1, 0x1234567890ABCDEFL)
        val buf = IntArray(2)
        val candidates = index.query(0x1234567890ABCDEFL, buf)
        assertEquals(2, candidates)
    }

    private fun flipBits(base: Long, count: Int, rnd: Random): Long {
        var h = base
        var flipped = 0
        val tried = mutableSetOf<Int>()
        while (flipped < count) {
            val bit = rnd.nextInt(64)
            if (bit in tried) continue
            tried.add(bit)
            val mask = 1L shl bit
            if (h and mask == 0L) {
                h = h or mask
                flipped++
            }
        }
        return h
    }
}
