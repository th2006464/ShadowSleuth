package com.shadowsleuth.app.data.model

import com.shadowsleuth.app.data.engine.EngineGroup
import com.shadowsleuth.app.data.engine.MatchGrade
import com.shadowsleuth.app.data.engine.MatchTransform

/**
 * 重复组(UI 模型):引擎产出的 [EngineGroup] 与 Android 元数据的合成。
 */
data class DuplicateGroup(
    val id: String,
    val grade: MatchGrade,
    val images: List<GroupImage>,
    val recommendedId: Long,
    /** 删除非推荐成员可释放的字节数 */
    val wastedBytes: Long,
    /** 组内平均相似度(0-100,不含代表) */
    val avgScore: Int,
    val newestDateMs: Long,
    val oldestDateMs: Long
) {
    val size: Int get() = images.size

    val wastedSpaceText: String get() = ImageMetadata.formatBytes(wastedBytes)

    companion object {
        /**
         * 由引擎组和元数据映射构建。
         * @param byId 图片 id → ImageMetadata
         */
        fun fromEngine(engine: EngineGroup, byId: Map<Long, ImageMetadata>): DuplicateGroup? {
            val images = engine.memberIds.mapNotNull { id ->
                val meta = byId[id] ?: return@mapNotNull null
                GroupImage(
                    image = meta,
                    score = engine.memberScores[id] ?: 100,
                    grade = engine.memberGrades[id] ?: MatchGrade.EXACT,
                    transform = engine.memberTransforms[id] ?: MatchTransform.NONE,
                    isRecommended = id == engine.recommendedId
                )
            }
            if (images.size < 2) return null
            return DuplicateGroup(
                id = engine.memberIds.joinToString("-"),
                grade = engine.bestGrade,
                images = images,
                recommendedId = engine.recommendedId,
                wastedBytes = engine.wastedBytes,
                avgScore = engine.avgScore,
                newestDateMs = engine.newestDateMs,
                oldestDateMs = engine.oldestDateMs
            )
        }
    }
}

/** 组内单张图片:附带相对组代表的相似度与标记。 */
data class GroupImage(
    val image: ImageMetadata,
    /** 相对组内最佳匹配的相似度 0-100 */
    val score: Int,
    val grade: MatchGrade,
    val transform: MatchTransform,
    val isRecommended: Boolean
)

/** 单图搜索的一条结果。 */
data class SearchMatch(
    val image: ImageMetadata,
    val grade: MatchGrade,
    val score: Int,
    val transform: MatchTransform,
    val sameSizeBytes: Boolean,
    val sameName: Boolean
)
