package com.shadowsleuth.app.data.engine

/**
 * 感知哈希核心(纯 Kotlin,无 Android 依赖,可在 JVM 单元测试中直接验证)。
 *
 * 每张图片从一份灰度图(ByteArray,0-255,行优先)计算出四个互补特征:
 * - aHash  8×8   平均哈希:整体亮度结构,对压缩/缩放最稳,区分度最低
 * - dHash  9×8   水平差分哈希:横向梯度结构
 * - dHashV 8×9   垂直差分哈希:纵向梯度结构,兼作 90° 旋转匹配的信号
 * - pHash  32×32 DCT 频域哈希:对色调/压缩/轻微裁剪最鲁棒
 *
 * 多特征交叉验证替代单一 dHash,显著降低平坦图片(天空、截图、聊天记录)的误报。
 *
 * 位序约定:bit 63(MSB)= (row 0, col 0),按行优先 MSB-first 排列。
 * 该约定使镜像/旋转变换可以用纯位运算表达。
 */
object PerceptualHasher {

    /** 计算完整指纹。gray 尺寸必须 ≥ width * height。 */
    fun computeFingerprint(imageId: Long, gray: ByteArray, width: Int, height: Int): Fingerprint {
        require(width > 0 && height > 0) { "illegal size ${width}x$height" }
        require(gray.size >= width * height) { "gray buffer too small" }
        val a = averageHash(resampleBox(gray, width, height, 8, 8))
        val d = differenceHashH(resampleBox(gray, width, height, 9, 8))
        val dv = differenceHashV(resampleBox(gray, width, height, 8, 9))
        val p = dctHash(resampleBox(gray, width, height, 32, 32))
        return Fingerprint(imageId, a, d, dv, p)
    }

    // ── 重采样 ────────────────────────────────────────────────────────────────

    /**
     * 盒式滤波重采样(区域平均)。
     * 相比双线性插值,降采样到 8×8 这类极小尺寸时抗混叠更好,
     * 且纯 Kotlin 实现保证跨设备位运算结果一致(缓存可比对)。
     */
    fun resampleBox(src: ByteArray, srcW: Int, srcH: Int, dstW: Int, dstH: Int): ByteArray {
        if (srcW == dstW && srcH == dstH) return src.copyOf()
        val dst = ByteArray(dstW * dstH)
        for (y in 0 until dstH) {
            val sy0 = floorDiv(y.toLong() * srcH, dstH.toLong()).toInt()
            val sy1 = ceilDiv((y + 1).toLong() * srcH, dstH.toLong()).toInt()
                .coerceAtLeast(sy0 + 1).coerceAtMost(srcH)
            for (x in 0 until dstW) {
                val sx0 = floorDiv(x.toLong() * srcW, dstW.toLong()).toInt()
                val sx1 = ceilDiv((x + 1).toLong() * srcW, dstW.toLong()).toInt()
                    .coerceAtLeast(sx0 + 1).coerceAtMost(srcW)
                var sum = 0L
                var n = 0L
                var rowOff = sy0 * srcW
                for (sy in sy0 until sy1) {
                    for (sx in sx0 until sx1) {
                        sum += (src[rowOff + sx].toInt() and 0xFF)
                        n++
                    }
                    rowOff += srcW
                }
                dst[y * dstW + x] = (sum / n).toInt().coerceIn(0, 255).toByte()
            }
        }
        return dst
    }

    private fun floorDiv(a: Long, b: Long): Long = java.lang.Math.floorDiv(a, b)
    private fun ceilDiv(a: Long, b: Long): Long = java.lang.Math.floorDiv(a + b - 1, b)

    // ── 各特征哈希 ────────────────────────────────────────────────────────────

    /** aHash:8×8 灰度,大于均值的位为 1。 */
    fun averageHash(gray8x8: ByteArray): Long {
        require(gray8x8.size == 64) { "averageHash needs 8x8=64 samples" }
        var sum = 0L
        for (v in gray8x8) sum += v.toInt() and 0xFF
        val mean = sum / 64
        var hash = 0L
        for (i in 0 until 64) {
            hash = hash shl 1
            if ((gray8x8[i].toInt() and 0xFF) > mean) hash = hash or 1L
        }
        return hash
    }

    /** dHash:9×8,每行右像素 > 左像素。 */
    fun differenceHashH(gray9x8: ByteArray): Long {
        require(gray9x8.size == 72) { "differenceHashH needs 9x8=72 samples" }
        var hash = 0L
        for (row in 0 until 8) {
            val off = row * 9
            for (col in 0 until 8) {
                hash = hash shl 1
                val left = gray9x8[off + col].toInt() and 0xFF
                val right = gray9x8[off + col + 1].toInt() and 0xFF
                if (right > left) hash = hash or 1L
            }
        }
        return hash
    }

    /** dHashV:8×9,每列下像素 > 上像素。 */
    fun differenceHashV(gray8x9: ByteArray): Long {
        require(gray8x9.size == 72) { "differenceHashV needs 8x9=72 samples" }
        var hash = 0L
        for (row in 0 until 8) {
            val off = row * 8
            val offBelow = (row + 1) * 8
            for (col in 0 until 8) {
                hash = hash shl 1
                val up = gray8x9[off + col].toInt() and 0xFF
                val down = gray8x9[offBelow + col].toInt() and 0xFF
                if (down > up) hash = hash or 1L
            }
        }
        return hash
    }

    /**
     * pHash:32×32 DCT-II,取左上 8×8 低频系数,中位数阈值。
     *
     * 变换前先做水平折叠 E(x) = (g(x) + g(N-1-x)) / 2,使 pHash 对水平镜像
     * 逐位不变(浮点加法交换律保证 bit-exact)。代价是丢弃左右不对称信息,
     * 而镜像对本就应视为同内容 —— 判定语义正确。奇次列系数由此恒为 0,
     * 实际参与比较的是偶次列低频结构。
     */
    fun dctHash(gray32x32: ByteArray): Long {
        require(gray32x32.size == 1024) { "dctHash needs 32x32=1024 samples" }
        val n = 32
        val cos = DCT_COS_TABLE

        // 水平折叠(镜像不变化)
        val folded = FloatArray(n * n)
        for (y in 0 until n) {
            val off = y * n
            for (x in 0 until n) {
                folded[off + x] =
                    ((gray32x32[off + x].toInt() and 0xFF) +
                        (gray32x32[off + n - 1 - x].toInt() and 0xFF)) / 2f
            }
        }

        // 行变换:tmp[v][x] = Σ_u src[v][u]·cos(u,x)
        val tmp = Array(n) { FloatArray(n) }
        val srcRow = FloatArray(n)
        for (v in 0 until n) {
            val rowOff = v * n
            for (x in 0 until n) {
                var acc = 0f
                for (u in 0 until n) {
                    acc += folded[rowOff + u] * cos[u * n + x]
                }
                srcRow[x] = acc
            }
            tmp[v] = srcRow.copyOf()
        }
        // 列变换:out[y][u]
        val coeffs = FloatArray(64)
        for (u in 0 until 8) {
            for (v in 0 until 8) {
                var acc = 0f
                for (y in 0 until n) {
                    acc += tmp[y][u] * cos[v * n + y]
                }
                coeffs[v * 8 + u] = acc
            }
        }
        val sorted = coeffs.copyOf().also { it.sort() }
        val median = sorted[32]
        var hash = 0L
        for (i in 0 until 64) {
            hash = hash shl 1
            if (coeffs[i] > median) hash = hash or 1L
        }
        return hash
    }

    /** 32 点 DCT-II 余弦表:cos[Π·(2x+1)·u / (2N)],u 为频率、x 为采样下标。 */
    private val DCT_COS_TABLE: FloatArray by lazy {
        val n = 32
        val table = FloatArray(n * n)
        for (u in 0 until n) {
            for (x in 0 until n) {
                table[u * n + x] =
                    Math.cos(Math.PI * (2.0 * x + 1.0) * u / (2.0 * n)).toFloat()
            }
        }
        table
    }

    // ── 变换等价哈希 ──────────────────────────────────────────────────────────

    /**
     * 水平镜像后的 dHash:镜像同时反转梯度符号与行内列序,
     * 即"每行 8 bit 反序,再整体取反"。
     * hamming(dHash(img), mirrorDHash(mirror(img))) == 0。
     */
    fun mirrorDHash(h: Long): Long = mirrorAHash(h).inv()

    /**
     * 水平镜像后的 dHashV:垂直梯度的幅值不变,但列序随镜像反转,
     * 即"每行 8 bit 反序"(与 aHash 同一变换)。
     */
    fun mirrorDHashV(h: Long): Long = mirrorAHash(h)

    /**
     * 水平镜像后的 aHash:每行 8 个 bit 反序(位序约定 MSB=(row0,col0))。
     */
    fun mirrorAHash(h: Long): Long {
        var r = 0L
        for (row in 0 until 8) {
            val rowBits = ((h ushr ((7 - row) * 8)) and 0xFFL).toInt()
            var reversed = 0
            for (b in 0 until 8) {
                reversed = (reversed shl 1) or ((rowBits shr b) and 1)
            }
            r = (r shl 8) or reversed.toLong()
        }
        return r
    }

    /**
     * 垂直镜像后的 aHash:上下行互换,即 8 个字节分组反序。
     */
    fun flipVerticalAHash(h: Long): Long {
        var r = 0L
        for (row in 7 downTo 0) {
            r = (r shl 8) or ((h ushr ((7 - row) * 8)) and 0xFFL)
        }
        return r
    }

    /**
     * 8×8 位网格转置:out(r,c) = in(c,r)。
     *
     * 用于 90° 旋转匹配:若 B 是 A 的转置(旋转 90°),
     * 则 dHash(B) 的 (r,c) 位 = dHashV(A) 的 (c,r) 位,
     * 即 dHash(B) == transposeBits8x8(dHashV(A))(顺/逆时针只差一次按位取反)。
     */
    fun transposeBits8x8(h: Long): Long {
        var out = 0L
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val bit = (h ushr (63 - (r * 8 + c))) and 1L
                out = out or (bit shl (63 - (c * 8 + r)))
            }
        }
        return out
    }

    // ── 距离 ──────────────────────────────────────────────────────────────────

    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
}
