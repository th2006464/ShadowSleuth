package com.shadowsleuth.app.data.engine

/**
 * 引擎层模型(纯 Kotlin,无 Android 依赖)。
 * Android 层的 ImageMetadata 在进入引擎前映射为 [EngineImage]。
 */

/** 一张图片的感知指纹:四个互补的 64-bit 特征。 */
data class Fingerprint(
    val imageId: Long,
    val aHash: Long,
    val dHash: Long,
    val dHashV: Long,
    val pHash: Long
)

/** 匹配等级:三级,从强到弱。 */
enum class MatchGrade(val label: String) {
    /** 内容完全一致(可能是同一文件的不同命名/副本/转发) */
    EXACT("完全重复"),

    /** 近似相同:轻微压缩、缩放、色调调整后仍视为同一张 */
    NEAR("高度相似"),

    /** 相似:场景/构图接近,交由用户判断 */
    SIMILAR("相似");
}

/** 触发匹配所需的空间变换(原图与候选之间)。 */
enum class MatchTransform(val label: String) {
    NONE(""),
    MIRROR("镜像"),
    ROTATION("旋转");
}

/** 引擎所需的图片元数据(与 Android Uri 解耦,便于 JVM 测试)。 */
data class EngineImage(
    val id: Long,
    val displayNameLower: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    /** 展示用的照片时间(拍摄时间优先,见 ImageMetadata.bestDateMs)。 */
    val dateMs: Long
)

/** 一对图片的匹配结论。 */
data class PairMatch(
    val aId: Long,
    val bId: Long,
    val grade: MatchGrade,
    /** 0-100 相似度分数(越高越像) */
    val score: Int,
    val transform: MatchTransform,
    val sameSizeBytes: Boolean,
    val sameName: Boolean
)

/** 聚类后的重复组(引擎产出,UI 层补充 Android 元数据)。 */
data class EngineGroup(
    val memberIds: List<Long>,
    /** 建议保留的成员 id(分辨率最高 → 文件更大 → 更早入库) */
    val recommendedId: Long,
    /** 每个成员相对组内最佳匹配的分数,id → score */
    val memberScores: Map<Long, Int>,
    /** 每个成员的匹配等级(相对组代表) */
    val memberGrades: Map<Long, MatchGrade>,
    /** 每个成员相对代表的变换 */
    val memberTransforms: Map<Long, MatchTransform>,
    /** 组内最佳匹配等级 */
    val bestGrade: MatchGrade,
    val avgScore: Int,
    /** 删除非推荐成员可释放的字节数 */
    val wastedBytes: Long,
    val newestDateMs: Long,
    val oldestDateMs: Long
)
