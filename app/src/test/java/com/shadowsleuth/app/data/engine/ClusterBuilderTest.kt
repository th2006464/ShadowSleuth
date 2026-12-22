package com.shadowsleuth.app.data.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 聚类测试:连通分量、代表选择、组指标。
 */
class ClusterBuilderTest {

    private fun img(id: Long, w: Int, h: Int, size: Long, added: Long) =
        EngineImage(id, "img$id.jpg", size, w, h, added)

    @Test
    fun `chain matches form one connected group`() {
        // A-B、B-C 匹配(A、C 不直接匹配)→ 应聚为一组
        val images = listOf(
            img(1, 1000, 1000, 500, 100),
            img(2, 800, 800, 300, 200),
            img(3, 600, 600, 200, 300),
            img(9, 100, 100, 10, 50) // 孤立图片
        )
        val matches = listOf(
            PairMatch(1, 2, MatchGrade.NEAR, 90, MatchTransform.NONE, false, false),
            PairMatch(2, 3, MatchGrade.SIMILAR, 80, MatchTransform.NONE, false, false)
        )
        val groups = ClusterBuilder.cluster(matches, images)

        assertEquals(1, groups.size)
        val g = groups[0]
        assertEquals(3, g.memberIds.size)
        assertTrue(9L !in g.memberIds)
        // 代表 = 分辨率最高
        assertEquals(1L, g.recommendedId)
        // 可释放 = 其余成员大小之和
        assertEquals(500L, g.wastedBytes)
        // 每个成员的分数来自其组内最佳匹配
        assertEquals(90, g.memberScores[1L])
        assertEquals(90, g.memberScores[2L])
        assertEquals(80, g.memberScores[3L])
    }

    @Test
    fun `isolated matches form separate groups`() {
        val images = listOf(
            img(1, 100, 100, 10, 1),
            img(2, 100, 100, 10, 2),
            img(3, 100, 100, 10, 3),
            img(4, 100, 100, 10, 4)
        )
        val matches = listOf(
            PairMatch(1, 2, MatchGrade.EXACT, 100, MatchTransform.NONE, true, true),
            PairMatch(3, 4, MatchGrade.SIMILAR, 78, MatchTransform.NONE, false, false)
        )
        val groups = ClusterBuilder.cluster(matches, images)
        assertEquals(2, groups.size)
        val grades = groups.map { it.bestGrade }.toSet()
        assertTrue(MatchGrade.EXACT in grades)
        assertTrue(MatchGrade.SIMILAR in grades)
    }

    @Test
    fun `representative prefers resolution then size then older`() {
        // 同分辨率:文件更大的胜出
        val images = listOf(
            img(1, 1000, 1000, 200, 300),
            img(2, 1000, 1000, 500, 100),
            img(3, 999, 999, 900, 50)
        )
        val matches = listOf(
            PairMatch(1, 2, MatchGrade.EXACT, 100, MatchTransform.NONE, false, false),
            PairMatch(2, 3, MatchGrade.NEAR, 90, MatchTransform.NONE, false, false)
        )
        val groups = ClusterBuilder.cluster(matches, images)
        assertEquals(2L, groups[0].recommendedId)
        // 组内排序:代表在前
        assertEquals(2L, groups[0].memberIds.first())
    }

    @Test
    fun `no matches yields empty`() {
        val images = listOf(img(1, 10, 10, 1, 1), img(2, 10, 10, 1, 2))
        val groups = ClusterBuilder.cluster(emptyList(), images)
        assertTrue(groups.isEmpty())
    }

    @Test
    fun `timestamps aggregated`() {
        val images = listOf(
            img(1, 100, 100, 10, 1000),
            img(2, 100, 100, 10, 5000),
            img(3, 100, 100, 10, 3000)
        )
        val matches = listOf(
            PairMatch(1, 2, MatchGrade.EXACT, 100, MatchTransform.NONE, false, false),
            PairMatch(1, 3, MatchGrade.EXACT, 100, MatchTransform.NONE, false, false)
        )
        val g = ClusterBuilder.cluster(matches, images)[0]
        assertEquals(5000L, g.newestDateMs)
        assertEquals(1000L, g.oldestDateMs)
    }
}
