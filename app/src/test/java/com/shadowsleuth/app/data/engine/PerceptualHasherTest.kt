package com.shadowsleuth.app.data.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * 感知哈希核心测试:哈希语义、镜像/旋转变换等价性。
 */
class PerceptualHasherTest {

    // ── 基础哈希语义 ─────────────────────────────────────────────────────────

    @Test
    fun `flat image yields zero hashes`() {
        val gray = ByteArray(32 * 32) { 128.toByte() }
        val fp = PerceptualHasher.computeFingerprint(1, gray, 32, 32)
        assertEquals(0L, fp.aHash)   // 无像素严格大于均值
        assertEquals(0L, fp.dHash)   // 无水平梯度
        assertEquals(0L, fp.dHashV)  // 无垂直梯度
    }

    @Test
    fun `horizontal ramp sets all dHash bits`() {
        // 每行从暗到亮的斜坡:右 > 左 恒成立 → dHash 全 1
        val gray = ByteArray(16 * 16) { i -> ((i % 16) * 15).toByte() }
        val fp = PerceptualHasher.computeFingerprint(1, gray, 16, 16)
        assertEquals(-1L, fp.dHash) // 0xFFFF...
    }

    @Test
    fun `vertical ramp sets all dHashV bits`() {
        val gray = ByteArray(16 * 16) { i -> ((i / 16) * 15).toByte() }
        val fp = PerceptualHasher.computeFingerprint(1, gray, 16, 16)
        assertEquals(-1L, fp.dHashV)
        // 垂直斜坡上每行内无水平梯度 → dHash 全 0
        assertEquals(0L, fp.dHash)
    }

    @Test
    fun `aHash reacts to global brightness split`() {
        // 左半黑右半白的 8×8:均值 127,右半大于均值 → 高 32 位一半为 1
        val gray = ByteArray(8 * 8) { i -> if (i % 8 >= 4) 255.toByte() else 0.toByte() }
        val hash = PerceptualHasher.averageHash(gray)
        assertEquals(
            "每行后 4 位为 1",
            0x0F0F0F0F0F0F0F0FL,
            hash
        )
    }

    // ── 变换等价性 ───────────────────────────────────────────────────────────

    @Test
    fun `mirror transform is bit exact`() {
        val rnd = Random(42)
        val w = 40
        val h = 32
        val gray = ByteArray(w * h) { rnd.nextInt(256).toByte() }

        val fpA = PerceptualHasher.computeFingerprint(1, gray, w, h)

        // 水平镜像
        val mirrored = ByteArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                mirrored[y * w + x] = gray[y * w + (w - 1 - x)]
            }
        }
        val fpM = PerceptualHasher.computeFingerprint(2, mirrored, w, h)

        assertEquals(0, PerceptualHasher.hamming(fpA.dHash, PerceptualHasher.mirrorDHash(fpM.dHash)))
        assertEquals(0, PerceptualHasher.hamming(fpA.aHash, PerceptualHasher.mirrorAHash(fpM.aHash)))
        // dHashV 列序随镜像反转
        assertEquals(0, PerceptualHasher.hamming(fpA.dHashV, PerceptualHasher.mirrorDHashV(fpM.dHashV)))
        // pHash 构造时已水平折叠 → 镜像下逐位不变
        assertEquals(0L, fpA.pHash xor fpM.pHash)
    }

    @Test
    fun `rotation transpose equivalence holds`() {
        val rnd = Random(7)
        val n = 32
        val gray = ByteArray(n * n) { rnd.nextInt(256).toByte() }
        val fpA = PerceptualHasher.computeFingerprint(1, gray, n, n)

        // 转置(B[r][c] = A[c][r]),即旋转 90° 的核心
        val transposed = ByteArray(n * n)
        for (r in 0 until n) {
            for (c in 0 until n) {
                transposed[r * n + c] = gray[c * n + r]
            }
        }
        val fpT = PerceptualHasher.computeFingerprint(2, transposed, n, n)

        val expected = PerceptualHasher.transposeBits8x8(fpA.dHashV)
        val d1 = PerceptualHasher.hamming(fpT.dHash, expected)
        val d2 = PerceptualHasher.hamming(fpT.dHash, expected.inv())
        assertTrue("转置图的 dHash 应等于 ±转置 dHashV,实际 d1=$d1 d2=$d2", d1 == 0 || d2 == 0)
    }

    // ── 重采样 ───────────────────────────────────────────────────────────────

    @Test
    fun `resample keeps mean brightness`() {
        val rnd = Random(3)
        val w = 64
        val h = 48
        val gray = ByteArray(w * h) { rnd.nextInt(256).toByte() }
        val out = PerceptualHasher.resampleBox(gray, w, h, 8, 8)
        assertEquals(64, out.size)
        val meanIn = gray.map { it.toInt() and 0xFF }.average()
        val meanOut = out.map { it.toInt() and 0xFF }.average()
        assertTrue("均值应接近", kotlin.math.abs(meanIn - meanOut) < 8.0)
    }

    @Test
    fun `resample hash stability across scales`() {
        // 同一图在两个分辨率下的指纹应接近(哈希的意义所在)
        val rnd = Random(11)
        val w = 96
        val h = 96
        val gray = ByteArray(w * h) { rnd.nextInt(256).toByte() }
        val fp1 = PerceptualHasher.computeFingerprint(1, gray, w, h)
        // 2× 上采样(像素复制)后指纹应一致或极接近
        val up = ByteArray(w * 2 * h * 2)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val v = gray[y * w + x]
                up[(y * 2) * w * 2 + x * 2] = v
                up[(y * 2) * w * 2 + x * 2 + 1] = v
                up[(y * 2 + 1) * w * 2 + x * 2] = v
                up[(y * 2 + 1) * w * 2 + x * 2 + 1] = v
            }
        }
        val fp2 = PerceptualHasher.computeFingerprint(2, up, w * 2, h * 2)
        // 整数盒式采样在非整除分箱下允许 ≤2 bit 量化翻转
        assertTrue("aHash 应稳定", PerceptualHasher.hamming(fp1.aHash, fp2.aHash) <= 2)
        assertTrue("dHash 应稳定", PerceptualHasher.hamming(fp1.dHash, fp2.dHash) <= 2)
        assertTrue("dHashV 应稳定", PerceptualHasher.hamming(fp1.dHashV, fp2.dHashV) <= 2)
    }

    // ── DCT pHash 冒烟 ───────────────────────────────────────────────────────

    @Test
    fun `dct hash differs for different structures`() {
        val leftBright = ByteArray(32 * 32) { i -> if (i % 32 < 16) 240.toByte() else 10.toByte() }
        val topBright = ByteArray(32 * 32) { i -> if (i / 32 < 16) 240.toByte() else 10.toByte() }
        val h1 = PerceptualHasher.dctHash(leftBright)
        val h2 = PerceptualHasher.dctHash(topBright)
        // 两个正交方向的低频结构应产生不同的 pHash
        assertTrue(PerceptualHasher.hamming(h1, h2) > 4)
    }
}
