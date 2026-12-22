<div align="center">

<img src="logo/logo.svg" width="120" alt="ShadowSleuth Logo" />

# 🕵️ ShadowSleuth — 双影密探

**纯本地离线 Android 重复图片查找器 · Fully Offline Android Duplicate Image Finder**

[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?logo=kotlin)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.02-4285F4?logo=jetpackcompose)](https://developer.android.com/compose)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-26-4CAF50?logo=android)](https://developer.android.com)
[![License](https://img.shields.io/badge/License-MIT-blue)](LICENSE)

[中文](#中文) · [English](#english)

</div>

---

<a name="中文"></a>

## 🇨🇳 中文

**双影密探 (ShadowSleuth)** 是一款纯本地离线的 Android 重复图片查找工具。无需联网、不上传照片,通过**多特征感知指纹(aHash / dHash / dHashV / pHash)**进行内容级匹配,找出手机里的重复和相似图片;也可以**任选一张图片作为样本**,在全库中定位与它相同或相似的照片——**不依赖文件名**,改名、重压缩、加滤镜后依然能找到。

### v2.0.0 重写要点

#### 🔬 搜索质量(v1 的核心问题在 v2 全部修复)

| v1 问题 | v2 方案 |
|:---|:---|
| **漏报**:8×8-bit 分桶只保证汉明距离 ≤7 的对被找到,而阈值是 10 → 距离 8~10 的相似对被静默丢弃 | **16×4-bit LSH 双索引**(dHash + pHash 各一份),召回保证距离 ≤15,全部判定阈值都在保证范围内;单元测试对拍暴力解验证 |
| 单一 dHash,平坦图片(天空/截图/聊天记录)大量误报 | **四特征交叉验证**(aHash + dHash + dHashV + pHash),三档分级:完全重复 / 高度相似 / 相似 |
| 文件名/字节大小独立成组,噪声大 | 文件名与大小**只作辅助标签**,不再参与判定 |
| 「指定图片搜索」默认只按文件名/大小匹配 → **改名后同一张图识别不到** | 单图搜索**内容优先**:样本指纹 + 多特征匹配 + **32×32 像素级复核**(NCC),输出 0-100 相似度分数 |
| 结果无相似度、贪心分组顺序不稳定 | **并查集连通分量聚类**,每组带平均相似度、可释放空间、建议保留标记(分辨率最高者) |
| 哈希缓存重启即失,每次全量重算 | **指纹持久化缓存**(按 id+大小+修改时间增量失效),二次扫描秒级 |
| 不支持镜像/旋转 | 镜像(位运算精确等价)与 90° 旋转(位网格转置)纳入匹配,结果带「镜像/旋转」标签 |

#### 🎨 UI 重设计(Apple HIG → Compose 翻译)

依据 [apple-design-skill](https://github.com/dickwu/apple-design-skill) 的 token 体系:

- **颜色**:iOS 语义色单强调色体系(systemBlue #007AFF/#0A84FF,accentFill/accentText 满足 4.5:1 对比度),label/label2/label3 分层文本,grouped/cell 分层背景,明暗双套
- **字阶**:完整 iOS 字号(largeTitle 34 → caption2 11),17pt 正文,小字避免细字重
- **布局**:大标题随滚动收入导航条;inset grouped 分组列表(半径 10/14/22);44pt 触控目标;发丝分隔线
- **组件**:prominent/tinted/plain 按钮三档、滑动式分段控件、51×31 iOS 开关、grabber 动作面板、居中警示框、胶囊徽章
- **导航**:三标签底部栏(相册/结果/搜索)+ 推入式设置与预览页

#### ↕️ 排序系统

- **组排序**:相似度 / 可释放空间 / 时间 / 图片数量,四种键 × 升降序,持久化偏好
- **筛选**:全部 / 完全重复 / 高度相似 / 相似
- **组内排序**:建议保留者置顶(绿勾标记),其余按相似度降序

#### ⚡ 性能

| 场景 | 表现 |
|:---|:---|
| 首次扫描 20,000 张(解码+四特征) | ~2-5 分钟(视设备,解码是内容哈希的物理下限) |
| 二次扫描(缓存命中,只补算新增照片) | ~1-2 秒 |
| 候选比较 | LSH 索引召回 + dHash 三路门控(1~3 次汉明滤掉 99.99% 无关对)+ 多核并行 |
| 扫描暂停 | 随时可暂停,断点自动保存(每千张落盘),继续扫描不重算已完成部分 |
| 匹配灵敏度 | 宽松 / 均衡 / 严格 三档可调 |

### 🏗️ 架构

```
data/engine/          纯 Kotlin 匹配引擎(JVM 可测)
├─ PerceptualHasher   aHash/dHash/dHashV/pHash + 盒式重采样 + 位变换
├─ LshIndex           16×4-bit 多索引哈希(召回保证 ≤15)
├─ Matcher            分级/评分/变换容忍/像素复核
├─ ClusterBuilder     并查集聚类 + 组指标
└─ Models             Fingerprint/PairMatch/EngineGroup
data/
├─ ImageScanner       MediaStore 查询(含 DATE_MODIFIED)
├─ FingerprintLoader  Android 解码 → 灰度 → 引擎
├─ HashCacheStore     指纹持久化缓存
└─ DuplicateFinder    编排:索引 → 验证 → 聚类
viewmodel/            ScanViewModel(扫描/搜索状态机)
ui/                   Compose 界面(相册/结果/搜索/预览/设置)
```

### 🔒 隐私与数据安全

- **扫描与哈希全程只读**:对相册只调用 `query`(查元数据)和 `openInputStream`(读流解码),没有任何写入路径——日期、EXIF、文件字节**零修改**;应用自身的缓存/偏好全部写在私有目录
- **权限最小化**:启动只申请"读取图片"权限;写权限仅 Android ≤ 9 的删除功能可能用到,按需引导授予
- 零网络权限请求,所有分析在本地完成
- 删除功能默认关闭,需在设置中手动开启,且每次删除都有确认对话框
- Android 10+ 删除走系统 `RecoverableSecurityException` 授权流程

### 📥 安装

从 [Releases](https://github.com/th2006464/ShadowSleuth/releases) 下载最新签名 APK 安装。要求 Android 8.0+(minSdk 26)。

---

<a name="english"></a>

## 🇬🇧 English

**ShadowSleuth** is a fully offline Android duplicate photo finder. It matches photos by **perceptual fingerprints** (aHash / dHash / dHashV / pHash) instead of filenames, so renamed, re-compressed, or filtered copies are still found. Pick any image as a sample to locate it in your library — content first, metadata as hints only.

### v2.0.0 highlights

- **Correct recall**: 16×4-bit multi-index hashing with a provable recall bound (distance ≤ 15), fixing the v1 bucketing bug that silently dropped similar pairs at distance 8–10.
- **Four-feature verification** with three match grades (Exact / Near / Similar) and 0–100 similarity scores; mirror & 90°-rotation tolerant (pHash is mirror-invariant by construction).
- **Pixel-level verification** (32×32 NCC) for single-image search to kill flat-image false positives.
- **Persistent fingerprint cache** keyed by (id, size, dateModified) — rescans finish in ~1s; scans can be paused and resumed from checkpoint without rehashing.
- **Strictly read-only scanning**: the app only queries MediaStore and opens input streams — dates, EXIF and file bytes are never modified.
- **Apple HIG UI** translated to Compose: semantic colors, iOS type scale, large-title navigation, inset grouped lists, segmented controls, iOS switches, action sheets.
- **Sorting**: similarity / reclaimable space / time / group size, ascending & descending, persisted.
- Union-find clustering with keep-recommendation and wasted-space accounting per group.

### Build

```bash
./gradlew assembleDebug     # debug APK
./gradlew testDebugUnitTest # engine unit tests (JVM)
```

Requires JDK 17 and Android SDK 34.

---

## License

MIT
