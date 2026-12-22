package com.shadowsleuth.app.data.engine

/**
 * 重复组聚类:并查集连通分量 + 组指标计算。
 *
 * 相比 v1 的"以第一个未认领图片为核心贪心聚合",连通分量:
 * - 不依赖遍历顺序,结果稳定可复现;
 * - 不会因为传递链断裂把同一簇图片拆成多个组;
 * - 每个成员的分数取其组内最佳匹配,而非与任意代表的距离。
 */
object ClusterBuilder {

    /**
     * @param matches 已通过 [Matcher.evaluate] 的匹配对
     * @param images  全部参与聚类的图片元数据(id → image)
     */
    fun cluster(matches: List<PairMatch>, images: List<EngineImage>): List<EngineGroup> {
        if (matches.isEmpty()) return emptyList()
        val indexById = HashMap<Long, Int>(images.size * 2)
        images.forEachIndexed { i, img -> indexById[img.id] = i }

        val uf = IntUnionFind(images.size)

        // 组内最佳配对:memberId → (对端组内可达的最优 PairMatch 视角)
        // 为计算每成员分数,保留每个节点参与过的最优 match
        val bestScoreByNode = HashMap<Long, Int>()
        val bestMatchByNode = HashMap<Long, PairMatch>()

        for (m in matches) {
            val ia = indexById[m.aId]
            val ib = indexById[m.bId]
            if (ia == null || ib == null) continue
            uf.union(ia, ib)
            for (node in longArrayOf(m.aId, m.bId)) {
                val cur = bestMatchByNode[node]
                if (cur == null || m.score > cur.score ||
                    (m.score == cur.score && m.grade > cur.grade)
                ) {
                    bestMatchByNode[node] = m
                    bestScoreByNode[node] = m.score
                }
            }
        }

        // 连通分量分组
        val membersByRoot = HashMap<Int, MutableList<Long>>()
        images.forEachIndexed { i, img ->
            val root = uf.find(i)
            membersByRoot.getOrPut(root) { mutableListOf() }.add(img.id)
        }

        val imageById = images.associateBy { it.id }
        val groups = mutableListOf<EngineGroup>()
        for ((_, memberIds) in membersByRoot) {
            if (memberIds.size < 2) continue

            val memberImages = memberIds.mapNotNull { imageById[it] }
            if (memberImages.size < 2) continue

            // 建议保留:分辨率最高 → 文件更大 → 更早入库(原片)
            val recommended = memberImages.maxWith(
                compareBy<EngineImage> { it.width.toLong() * it.height }
                    .thenBy { it.sizeBytes }
                    .thenBy { -it.dateAddedMs }
            )

            // 成员排序:代表在前,其余按分数降序 → 质量降序
            val ordered = memberImages.sortedWith(
                compareByDescending<EngineImage> { it.id == recommended.id }
                    .thenByDescending { bestScoreByNode[it.id] ?: 0 }
                    .thenByDescending { it.width.toLong() * it.height }
            )

            val scores = ordered.associate { it.id to (bestScoreByNode[it.id] ?: 100) }
            val grades = ordered.associate { img ->
                val m = bestMatchByNode[img.id]
                img.id to (m?.grade ?: MatchGrade.EXACT)
            }
            val transforms = ordered.associate { img ->
                val m = bestMatchByNode[img.id]
                img.id to (m?.transform ?: MatchTransform.NONE)
            }

            val bestGrade = ordered.maxOf { grades.getValue(it.id) }
            val avgScore = ordered.drop(1).map { scores.getValue(it.id) }.average()
                .let { if (it.isNaN()) 100 else it.toInt() }
            val wasted = ordered.filter { it.id != recommended.id }.sumOf { it.sizeBytes }
            val newest = ordered.maxOf { it.dateAddedMs }
            val oldest = ordered.minOf { it.dateAddedMs }

            groups.add(
                EngineGroup(
                    memberIds = ordered.map { it.id },
                    recommendedId = recommended.id,
                    memberScores = scores,
                    memberGrades = grades,
                    memberTransforms = transforms,
                    bestGrade = bestGrade,
                    avgScore = avgScore,
                    wastedBytes = wasted,
                    newestDateMs = newest,
                    oldestDateMs = oldest
                )
            )
        }

        return groups
    }

    /** 路径压缩 + 按秩合并的并查集。 */
    private class IntUnionFind(n: Int) {
        private val parent = IntArray(n) { it }
        private val rank = IntArray(n)

        fun find(x: Int): Int {
            var root = x
            while (parent[root] != root) root = parent[root]
            var cur = x
            while (parent[cur] != root) {
                val next = parent[cur]
                parent[cur] = root
                cur = next
            }
            return root
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra == rb) return
            if (rank[ra] < rank[rb]) {
                parent[ra] = rb
            } else if (rank[ra] > rank[rb]) {
                parent[rb] = ra
            } else {
                parent[rb] = ra
                rank[ra]++
            }
        }
    }
}
