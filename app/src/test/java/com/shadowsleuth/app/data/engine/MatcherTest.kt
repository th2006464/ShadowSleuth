package com.shadowsleuth.app.data.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * 匹配分级与评分测试。
 */
class MatcherTest {

    private fun fp(id: Long, a: Long, d: Long, dv: Long, p: Long) =
        Fingerprint(id, a, d, dv, p)

    @Test
    fun `identical fingerprints match as EXACT with 100`() {
        val f = fp(1, 0x0F0F0F0F0F0F0F0FL, 0x1234567890ABCDEFL, 0x0F0F0F0F0F0F0F0FL, 0x6A5A5A5A5A5A5A5AL)
        val m = Matcher.evaluate(f, f.copy(imageId = 2), emptyMap(), Matcher.Sensitivity.BALANCED)
        assertNotNull(m)
        assertEquals(MatchGrade.EXACT, m!!.grade)
        assertEquals(100, m.score)
        assertEquals(MatchTransform.NONE, m.transform)
    }

    @Test
    fun `small dHash distance stays EXACT`() {
        val rnd = Random(5)
        val base = fp(1, rnd.nextLong(), rnd.nextLong(), rnd.nextLong(), rnd.nextLong())
        // 只翻 dHash 的 5 位(≤ EXACT_D=6),其余特征不动
        val d2 = setBits(base.dHash, 5, rnd)
        val other = fp(2, base.aHash, d2, base.dHashV, base.pHash)
        val m = Matcher.evaluate(base, other, emptyMap(), Matcher.Sensitivity.BALANCED)
        assertNotNull(m)
        assertEquals(MatchGrade.EXACT, m!!.grade)
        assertTrue(m.score >= 90)
    }

    @Test
    fun `moderate distances degrade grade`() {
        val rnd = Random(6)
        val base = fp(1, rnd.nextLong(), rnd.nextLong(), rnd.nextLong(), rnd.nextLong())
        // 全特征 ~7 位差异:EXACT 够不上(超过 EXACT_D/EXACT_P),NEAR 应命中
        val other = fp(
            2,
            setBits(base.aHash, 7, rnd),
            setBits(base.dHash, 7, rnd),
            base.dHashV,
            setBits(base.pHash, 7, rnd)
        )
        val m = Matcher.evaluate(base, other, emptyMap(), Matcher.Sensitivity.BALANCED)
        assertNotNull("7 位差异应至少 SIMILAR", m)
        assertEquals(MatchGrade.NEAR, m!!.grade)
    }

    @Test
    fun `beyond thresholds returns null`() {
        val rnd = Random(8)
        val base = fp(1, rnd.nextLong(), rnd.nextLong(), rnd.nextLong(), rnd.nextLong())
        val other = fp(
            2,
            setBits(base.aHash, 20, rnd),
            setBits(base.dHash, 20, rnd),
            base.dHashV.inv(),
            setBits(base.pHash, 20, rnd)
        )
        assertNull(Matcher.evaluate(base, other, emptyMap(), Matcher.Sensitivity.BALANCED))
        // 严格档更紧
        val m2 = fp(
            3,
            setBits(base.aHash, 11, rnd),
            setBits(base.dHash, 11, rnd),
            base.dHashV,
            setBits(base.pHash, 11, rnd)
        )
        assertNull(Matcher.evaluate(base, m2, emptyMap(), Matcher.Sensitivity.STRICT))
    }

    @Test
    fun `mirror image matches with MIRROR tag`() {
        val rnd = Random(9)
        val gray = ByteArray(32 * 32) { rnd.nextInt(256).toByte() }
        val mirrored = ByteArray(32 * 32)
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                mirrored[y * 32 + x] = gray[y * 32 + (31 - x)]
            }
        }
        val fa = PerceptualHasher.computeFingerprint(1, gray, 32, 32)
        val fb = PerceptualHasher.computeFingerprint(2, mirrored, 32, 32)
        val m = Matcher.evaluate(fa, fb, emptyMap(), Matcher.Sensitivity.BALANCED)
        assertNotNull("镜像图应能匹配", m)
        assertEquals(MatchTransform.MIRROR, m!!.transform)
    }

    @Test
    fun `pixel similarity separates identical and unrelated`() {
        val rnd = Random(10)
        val g1 = ByteArray(32 * 32) { rnd.nextInt(256).toByte() }
        assertEquals(100, Matcher.pixelSimilarity(g1, g1.copyOf()))

        val g2 = ByteArray(32 * 32) { rnd.nextInt(256).toByte() }
        val score = Matcher.pixelSimilarity(g1, g2)
        assertTrue("无关图应在 50 附近,实际 $score", score in 30..70)

        val inverted = ByteArray(32 * 32) { (255 - (g1[it].toInt() and 0xFF)).toByte() }
        assertTrue(Matcher.pixelSimilarity(g1, inverted) < 15)
    }

    @Test
    fun `refineWithPixels rejects hash collisions and upgrades true dupes`() {
        val base = PairMatch(1, 2, MatchGrade.SIMILAR, 82, MatchTransform.NONE, false, false)

        // 哈希撞车:像素无关 → 剔除
        assertNull(Matcher.refineWithPixels(base, 60))

        // 真重复:像素几乎一致 → 升级 NEAR,分数融合
        val refined = Matcher.refineWithPixels(base, 97)
        assertNotNull(refined)
        assertEquals(MatchGrade.NEAR, refined!!.grade)
        assertTrue(refined.score > 82)

        // 逐像素一致 → EXACT
        val exact = Matcher.refineWithPixels(base.copy(grade = MatchGrade.NEAR), 100)
        assertEquals(MatchGrade.EXACT, exact!!.grade)
    }

    @Test
    fun `score mapping is monotonic`() {
        assertTrue(Matcher.scoreOf(0) > Matcher.scoreOf(5))
        assertTrue(Matcher.scoreOf(5) > Matcher.scoreOf(10))
        assertEquals(100, Matcher.scoreOf(0))
    }

    private fun setBits(base: Long, count: Int, rnd: Random): Long {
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
