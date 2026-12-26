package com.shadowsleuth.app.viewmodel

import android.app.Application
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shadowsleuth.app.data.AppPreferences
import com.shadowsleuth.app.data.DuplicateFinder
import com.shadowsleuth.app.data.GroupSortKey
import com.shadowsleuth.app.data.FingerprintLoader
import com.shadowsleuth.app.data.HashCacheStore
import com.shadowsleuth.app.data.ImageScanner
import com.shadowsleuth.app.data.engine.Fingerprint
import com.shadowsleuth.app.data.engine.Matcher
import com.shadowsleuth.app.data.model.DuplicateGroup
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.data.model.SearchMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 扫描状态。phase: query(读取相册)/ fingerprint(计算指纹)/ match(匹配聚类)
 */
sealed class ScanState {
    data object Idle : ScanState()
    data class Scanning(
        val phase: String,
        val progress: Int,
        val total: Int
    ) : ScanState()

    data class Complete(
        val images: List<ImageMetadata>,
        val groups: List<DuplicateGroup>,
        val cachedHits: Int
    ) : ScanState()

    data class Error(val message: String) : ScanState()
}

/**
 * 搜索状态(单图搜索)。
 */
sealed class SearchState {
    data object Idle : SearchState()
    data class Computing(val progress: Int, val total: Int, val message: String) : SearchState()
    data class Ready(
        val sample: ImageMetadata,
        val matches: List<SearchMatch>
    ) : SearchState()

    data class Error(val message: String) : SearchState()
}

class ScanViewModel(application: Application) : AndroidViewModel(application) {

    private val scanner = ImageScanner(application)
    private val finder = DuplicateFinder()
    private val loader = FingerprintLoader(application)
    private val cacheStore = HashCacheStore(application)
    private val appPreferences = AppPreferences(application)

    // ── 偏好 ────────────────────────────────────────────────────────────────

    val deletePermissionEnabled: StateFlow<Boolean> = appPreferences.deletePermissionEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setDeletePermissionEnabled(enabled: Boolean) {
        viewModelScope.launch { appPreferences.setDeletePermissionEnabled(enabled) }
    }

    val minSizeKb: StateFlow<Int> = appPreferences.minSizeKb
        .stateIn(viewModelScope, SharingStarted.Eagerly, 50)

    fun setMinSizeKb(kb: Int) {
        viewModelScope.launch { appPreferences.setMinSizeKb(kb) }
    }

    val sensitivity: StateFlow<Matcher.Sensitivity> = appPreferences.sensitivity
        .stateIn(viewModelScope, SharingStarted.Eagerly, Matcher.Sensitivity.BALANCED)

    fun setSensitivity(value: Matcher.Sensitivity) {
        viewModelScope.launch { appPreferences.setSensitivity(value) }
    }

    val sortKey: StateFlow<GroupSortKey> = appPreferences.sortKey
        .stateIn(viewModelScope, SharingStarted.Eagerly, GroupSortKey.SIMILARITY)

    val sortAscending: StateFlow<Boolean> = appPreferences.sortAscending
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setSort(key: GroupSortKey, ascending: Boolean) {
        viewModelScope.launch { appPreferences.setSort(key, ascending) }
    }

    // ── 状态 ────────────────────────────────────────────────────────────────

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _searchState = MutableStateFlow<SearchState>(SearchState.Idle)
    val searchState: StateFlow<SearchState> = _searchState.asStateFlow()

    private val _scrollToTopResults = MutableSharedFlow<Unit>()
    val scrollToTopResults: SharedFlow<Unit> = _scrollToTopResults.asSharedFlow()

    private val _pendingDeleteRequest = MutableSharedFlow<IntentSender>()
    val pendingDeleteRequest: SharedFlow<IntentSender> = _pendingDeleteRequest.asSharedFlow()

    private var pendingDeleteImage: ImageMetadata? = null
    private var pendingDeleteCallbacks: DeleteCallbacks? = null

    private data class DeleteCallbacks(
        val onSuccess: () -> Unit,
        val onError: (String) -> Unit
    )

    // ── 库数据与缓存 ────────────────────────────────────────────────────────

    private var libraryImages: List<ImageMetadata> = emptyList()
    private var libraryFingerprints: List<Fingerprint> = emptyList()

    /** 指纹库是否已按当前 libraryImages 构建完成 */
    private var libraryIndexed = false

    /** 指纹持久化缓存:id → 条目(并发安全:IO 线程落盘与主线程清缓存可能交错) */
    private var scanCache: MutableMap<Long, HashCacheStore.CacheEntry> =
        java.util.concurrent.ConcurrentHashMap()

    private val _cacheSize = MutableStateFlow(0)
    val cacheSize: StateFlow<Int> = _cacheSize.asStateFlow()

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    private val _cacheSavedAt = MutableStateFlow(0L)
    val cacheSavedAt: StateFlow<Long> = _cacheSavedAt.asStateFlow()

    private var scanJob: Job? = null
    private var searchJob: Job? = null

    /**
     * 全库按保存时间升序的照片列表,供预览页左右滑动切换(左滑更早、右滑更晚)。
     * 每次进入预览时计算一次(2 万张排序仅数毫秒),不缓存以免与库变更失去同步。
     */
    fun timeSortedLibrary(): List<ImageMetadata> =
        libraryImages.sortedBy { it.savedDateMs }

    /**
     * 按保存时间取 [target] 前后各 [count] 张的邻近照片(含 target 自身,时间升序)。
     * 供九宫格时间上下文浏览;若 target 不在库中(外部样本),按时间位置插入。
     */
    fun timeNeighborsOf(target: ImageMetadata, count: Int = 4): List<ImageMetadata> {
        val sorted = libraryImages.sortedBy { it.savedDateMs }
        if (sorted.isEmpty()) return listOf(target)
        val idx = sorted.indexOfFirst { it.id == target.id }
        if (idx >= 0) {
            val from = (idx - count).coerceAtLeast(0)
            val to = (idx + count + 1).coerceAtMost(sorted.size)
            return sorted.subList(from, to).toList()
        }
        var pos = sorted.indexOfFirst { it.savedDateMs > target.savedDateMs }
        if (pos < 0) pos = sorted.size
        val from = (pos - count).coerceAtLeast(0)
        return buildList {
            addAll(sorted.subList(from, pos))
            add(target)
            addAll(sorted.subList(pos, (pos + count).coerceAtMost(sorted.size)))
        }
    }

    init {
        // 冷启动异步加载缓存,不阻塞 UI
        viewModelScope.launch {
            scanCache = java.util.concurrent.ConcurrentHashMap(cacheStore.load())
            _cacheSize.value = scanCache.size
            _cacheBytes.value = cacheStore.fileSizeBytes()
        }
    }

    /** 清空指纹缓存(内存 + 磁盘)。 */
    fun clearCache() {
        scanCache.clear()
        _cacheSize.value = 0
        _cacheBytes.value = 0L
        _cacheSavedAt.value = 0L
        cacheStore.clearSync()
    }

    fun scrollToTopResults() {
        viewModelScope.launch { _scrollToTopResults.emit(Unit) }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        _scanState.value = ScanState.Idle
    }

    fun cancelSearch() {
        searchJob?.cancel()
        searchJob = null
        if (_searchState.value is SearchState.Computing) {
            _searchState.value = SearchState.Idle
        }
    }

    // ── 全库扫描 ───────────────────────────────────────────────────────────

    fun startScan() {
        if (_scanState.value is ScanState.Scanning) return
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            var validIds: HashSet<Long>? = null
            try {
                _scanState.value = ScanState.Scanning("query", 0, 0)

                val minSize = minSizeKb.value * 1024L
                libraryImages = scanner.scanAllImages(minSizeBytes = minSize) { count ->
                    _scanState.value = ScanState.Scanning("query", count, 0)
                }

                // 查询完成后即确定有效 id 集,供增量落盘修剪失效条目
                validIds = HashSet<Long>(libraryImages.size * 2)
                libraryImages.forEach { validIds.add(it.id) }
                val ids = validIds

                // 指纹阶段:每批算完立即并入内存缓存,每 ~1000 张落盘一次;
                // 中断(暂停)后再扫描会命中缓存,从断点继续,不重算已完成部分
                var sinceLastSave = 0
                val (fingerprints, cacheHits) = loader.computeBatch(
                    images = libraryImages,
                    cache = scanCache,
                    onProgress = { done, total ->
                        _scanState.value = ScanState.Scanning("fingerprint", done, total)
                    },
                    onCheckpoint = { chunk ->
                        chunk.forEach { (img, fp) ->
                            scanCache[img.id] = HashCacheStore.CacheEntry(
                                id = img.id,
                                sizeBytes = img.sizeBytes,
                                dateModifiedSec = img.dateModifiedSec,
                                fingerprint = fp
                            )
                        }
                        _cacheSize.value = scanCache.size
                        sinceLastSave += chunk.size
                        if (sinceLastSave >= 1000) {
                            sinceLastSave = 0
                            cacheStore.save(scanCache, ids)
                            _cacheSavedAt.value = System.currentTimeMillis()
                            _cacheBytes.value = cacheStore.fileSizeBytes()
                        }
                    }
                )

                // 最终落盘(幂等;onCheckpoint 已并入绝大部分条目)
                _cacheSize.value = scanCache.size
                _cacheSavedAt.value = System.currentTimeMillis()
                cacheStore.save(scanCache, ids)
                _cacheBytes.value = cacheStore.fileSizeBytes()

                // 过滤未成功的指纹,保持与元数据一一对应
                val pairs = fingerprints.mapIndexedNotNull { i, fp ->
                    fp?.let { libraryImages[i] to it }
                }
                libraryImages = pairs.map { it.first }
                libraryFingerprints = pairs.map { it.second }
                libraryIndexed = true

                _scanState.value = ScanState.Scanning("match", 0, libraryFingerprints.size)
                val groups = finder.findDuplicateGroups(
                    fingerprints = libraryFingerprints,
                    images = libraryImages,
                    sensitivity = sensitivity.value,
                    onProgress = { checked, total ->
                        _scanState.value = ScanState.Scanning("match", checked, total)
                    }
                )

                _scanState.value = ScanState.Complete(libraryImages, groups, cacheHits)
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 暂停/取消:把已算出的指纹立即持久化,下次扫描断点续算。
                // 协程已取消,落盘必须在 NonCancellable 里完成,否则会被跳过。
                validIds?.let { ids ->
                    kotlinx.coroutines.withContext(
                        kotlinx.coroutines.NonCancellable + Dispatchers.IO
                    ) {
                        runCatching { cacheStore.save(scanCache, ids) }
                    }
                    _cacheSize.value = scanCache.size
                    _cacheSavedAt.value = System.currentTimeMillis()
                    _cacheBytes.value = cacheStore.fileSizeBytes()
                }
                _scanState.value = ScanState.Idle
            } catch (e: Exception) {
                _scanState.value = ScanState.Error(e.message ?: "扫描失败")
            }
        }
    }

    // ── 单图搜索 ───────────────────────────────────────────────────────────

    /**
     * 以内容指纹为核心的单图搜索:
     * 1. 计算样本指纹(不依赖文件名/大小,修复"改名后识别不到");
     * 2. 必要时补算库内缺失指纹(带进度);
     * 3. 多特征匹配 + 像素级复核,输出带分数的排序结果。
     */
    fun searchSample(sample: ImageMetadata) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            try {
                _searchState.value = SearchState.Computing(0, 0, "正在分析样本…")

                // 样本指纹:优先缓存(样本可能就是库内图片)
                val sampleFp: Fingerprint = loader.compute(sample.uri, sample.width, sample.height)
                    ?: run {
                        _searchState.value =
                            SearchState.Error("无法读取该图片,可能格式不受支持")
                        return@launch
                    }

                // 库数据
                if (libraryImages.isEmpty()) {
                    libraryImages = scanner.scanAllImages(
                        minSizeBytes = minSizeKb.value * 1024L
                    )
                }
                if (!libraryIndexed) {
                    val (fingerprints, _) = loader.computeBatch(
                        images = libraryImages,
                        cache = scanCache,
                        onProgress = { done, total ->
                            _searchState.value =
                                SearchState.Computing(done, total, "正在建立指纹库…")
                        }
                    )
                    val validIds = HashSet<Long>(libraryImages.size * 2)
                    libraryImages.forEach { validIds.add(it.id) }
                    fingerprints.forEachIndexed { i, fp ->
                        if (fp != null) {
                            val img = libraryImages[i]
                            scanCache[img.id] = HashCacheStore.CacheEntry(
                                id = img.id,
                                sizeBytes = img.sizeBytes,
                                dateModifiedSec = img.dateModifiedSec,
                                fingerprint = Fingerprint(
                                    imageId = img.id,
                                    aHash = fp.aHash,
                                    dHash = fp.dHash,
                                    dHashV = fp.dHashV,
                                    pHash = fp.pHash
                                )
                            )
                        }
                    }
                    _cacheSize.value = scanCache.size
                    _cacheSavedAt.value = System.currentTimeMillis()
                    cacheStore.save(scanCache, validIds)

                    val pairs = fingerprints.mapIndexedNotNull { i, fp ->
                        fp?.let { libraryImages[i] to it }
                    }
                    libraryImages = pairs.map { it.first }
                    libraryFingerprints = pairs.map { it.second }
                    libraryIndexed = true
                }

                _searchState.value = SearchState.Computing(0, 0, "正在匹配…")
                var matches = finder.findMatchesForSample(
                    sample = sampleFp,
                    sampleImage = sample,
                    fingerprints = libraryFingerprints,
                    images = libraryImages,
                    sensitivity = sensitivity.value
                )

                // 像素级复核:剔除哈希撞车的误报,融合出更可信的分数。
                // 样本 32×32 灰度只解码一次;候选按分数截断,控制解码量。
                val sampleGray = loader.decodeForVerification(
                    sample.uri, sample.width, sample.height
                )
                if (sampleGray != null && matches.isNotEmpty()) {
                    val refined = mutableListOf<SearchMatch>()
                    val toVerify = matches.take(MAX_PIXEL_VERIFY)
                    for ((idx, match) in toVerify.withIndex()) {
                        val gray = loader.decodeForVerification(
                            match.image.uri, match.image.width, match.image.height
                        ) ?: continue
                        val pixelScore = Matcher.pixelSimilarity(sampleGray, gray)
                        Matcher.refineWithPixels(toPairMatch(sampleFp, match), pixelScore)
                            ?.let { refined.add(match.copy(grade = it.grade, score = it.score)) }
                        if (idx % 10 == 0) {
                            _searchState.value =
                                SearchState.Computing(idx + 1, toVerify.size, "正在复核候选…")
                        }
                    }
                    refined.addAll(matches.drop(MAX_PIXEL_VERIFY))
                    matches = refined.sortedWith(
                        compareByDescending<SearchMatch> { it.grade }
                            .thenByDescending { it.score }
                    )
                }

                _searchState.value = SearchState.Ready(sample, matches)
            } catch (e: kotlinx.coroutines.CancellationException) {
                _searchState.value = SearchState.Idle
            } catch (e: Exception) {
                _searchState.value = SearchState.Error(e.message ?: "搜索失败")
            }
        }
    }

    fun clearSearchSample() {
        searchJob?.cancel()
        _searchState.value = SearchState.Idle
    }

    /** 像素复核需要 PairMatch 形态;从 SearchMatch 还原一个最小可用版本。 */
    private fun toPairMatch(sampleFp: Fingerprint, match: SearchMatch): com.shadowsleuth.app.data.engine.PairMatch =
        com.shadowsleuth.app.data.engine.PairMatch(
            aId = sampleFp.imageId,
            bId = match.image.id,
            grade = match.grade,
            score = match.score,
            transform = match.transform,
            sameSizeBytes = match.sameSizeBytes,
            sameName = match.sameName
        )

    // ── 删除 ────────────────────────────────────────────────────────────────

    fun deleteImage(image: ImageMetadata, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            // 二次授权检查：默认禁止删除，必须用户手动开启
            if (!deletePermissionEnabled.value) {
                onError("删除权限未开启。请前往「设置」手动开启删除权限。")
                return@launch
            }
            try {
                val resolver = getApplication<Application>().contentResolver
                val deletedRows = resolver.delete(image.uri, null, null)
                if (deletedRows > 0) {
                    removeImageFromState(image)
                    onSuccess()
                } else {
                    onError("删除失败：系统未删除该图片")
                }
            } catch (e: RecoverableSecurityException) {
                pendingDeleteImage = image
                pendingDeleteCallbacks = DeleteCallbacks(onSuccess, onError)
                _pendingDeleteRequest.emit(e.userAction.actionIntent.intentSender)
            } catch (e: SecurityException) {
                onError("需要存储写入权限才能删除此图片，请检查权限设置")
            } catch (e: Exception) {
                onError(e.message ?: "删除图片失败")
            }
        }
    }

    fun retryPendingDelete() {
        val image = pendingDeleteImage ?: return
        val callbacks = pendingDeleteCallbacks ?: return
        pendingDeleteImage = null
        pendingDeleteCallbacks = null
        deleteImage(image, callbacks.onSuccess, callbacks.onError)
    }

    fun clearPendingDelete() {
        pendingDeleteImage = null
        pendingDeleteCallbacks = null
    }

    private fun removeImageFromState(image: ImageMetadata) {
        libraryImages = libraryImages.filter { it.id != image.id }
        libraryFingerprints = libraryFingerprints.filter { it.imageId != image.id }
        scanCache.remove(image.id)
        _cacheSize.value = scanCache.size

        val currentScan = _scanState.value
        if (currentScan is ScanState.Complete) {
            val newImages = currentScan.images.filter { it.id != image.id }
            val newGroups = currentScan.groups
                .map { group ->
                    group.copy(images = group.images.filter { it.image.id != image.id })
                }
                .filter { it.images.size >= 2 }
                .map { group ->
                    // 若推荐保留的图片被删,重新挑一张分辨率最高的
                    if (group.images.none { it.isRecommended }) {
                        val best = group.images.maxWith(
                            compareBy({ it.image.width.toLong() * it.image.height },
                                { it.image.sizeBytes })
                        )
                        group.copy(
                            recommendedId = best.image.id,
                            images = group.images.map {
                                it.copy(isRecommended = it.image.id == best.image.id)
                            },
                            wastedBytes = group.images.filter { !it.isRecommended && it.image.id != best.image.id }
                                .sumOf { it.image.sizeBytes }
                        )
                    } else {
                        group.copy(
                            wastedBytes = group.images.filter { !it.isRecommended }
                                .sumOf { it.image.sizeBytes }
                        )
                    }
                }
            _scanState.value = ScanState.Complete(newImages, newGroups, currentScan.cachedHits)
        }

        val currentSearch = _searchState.value
        if (currentSearch is SearchState.Ready) {
            val newMatches = currentSearch.matches.filter { it.image.id != image.id }
            _searchState.value = SearchState.Ready(currentSearch.sample, newMatches)
        }
    }

    fun setSearchError(message: String) {
        _searchState.value = SearchState.Error(message)
    }

    fun findImageById(id: Long): ImageMetadata? {
        val searchState = _searchState.value
        if (searchState is SearchState.Ready) {
            if (searchState.sample.id == id) return searchState.sample
            searchState.matches.find { it.image.id == id }?.let { return it.image }
        }
        val scanState = _scanState.value
        if (scanState is ScanState.Complete) {
            scanState.groups.flatMap { it.images }.find { it.image.id == id }
                ?.let { return it.image }
        }
        return libraryImages.find { it.id == id }
    }

    companion object {
        /** 像素复核的候选上限,控制搜索耗时。 */
        const val MAX_PIXEL_VERIFY = 60

        fun getRequiredPermission(): String {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                android.Manifest.permission.READ_MEDIA_IMAGES
            } else {
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            }
        }

        fun getWritePermission(): String {
            return android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        }

        fun needWritePermissionForDelete(): Boolean {
            return Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
        }

        fun hasPermission(context: Context): Boolean {
            return context.checkSelfPermission(getRequiredPermission()) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
        }

        fun hasWritePermission(context: Context): Boolean {
            return context.checkSelfPermission(getWritePermission()) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
        }

        /**
         * 启动时请求的权限:只有读。
         * 扫描/哈希/搜索全程只读;写权限仅 Android ≤ 9 的删除功能需要,
         * 由 deleteImage 的 SecurityException 分支提示用户去系统设置授予,
         * 不在启动时批量请求(最小权限原则)。
         */
        fun getAllRequiredPermissions(): Array<String> {
            return arrayOf(getRequiredPermission())
        }
    }
}
