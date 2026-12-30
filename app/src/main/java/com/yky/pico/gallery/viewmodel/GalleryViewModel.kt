package com.yky.pico.gallery.viewmodel

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yky.pico.gallery.export.ExportProgress
import com.yky.pico.gallery.export.ExportedMedia
import com.yky.pico.gallery.export.MediaCompatibilityExporter
import com.yky.pico.gallery.export.ShareMode
import com.yky.pico.gallery.export.VideoExportPreset
import com.yky.pico.gallery.media.GalleryCategory
import com.yky.pico.gallery.media.MediaAccessLevel
import com.yky.pico.gallery.media.MediaFilter
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.MediaRepository
import com.yky.pico.gallery.media.SizeFilter
import com.yky.pico.gallery.media.StoragePermissionManager
import com.yky.pico.gallery.media.TimelineGrouper
import com.yky.pico.gallery.quickshot.CropRegion
import com.yky.pico.gallery.quickshot.QuickShotCoordinator
import com.yky.pico.gallery.quickshot.QuickShotEvent
import com.yky.pico.gallery.quickshot.SpatialWindowController
import com.yky.pico.gallery.window.WindowInstanceArbiter
import com.yky.pico.gallery.window.WindowInstanceArbiter.Role
import com.yky.pico.gallery.share.DynamicShareApp
import com.yky.pico.gallery.share.PinnedChannelId
import com.yky.pico.gallery.share.ResolvedPinnedChannel
import com.yky.pico.gallery.share.ShareChannelCatalog
import com.yky.pico.gallery.share.ShareGuardrail
import com.yky.pico.gallery.share.ShareIntentBuilder
import com.yky.pico.gallery.share.SharePreflightAnalyzer
import com.yky.pico.gallery.transfer.LanQrTransferServer
import com.yky.pico.gallery.transfer.MacClipboardPusher
import com.yky.pico.gallery.transfer.QrCodeGenerator
import com.yky.pico.gallery.transfer.TransferableFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class GallerySideEffect {
    data class LaunchShareIntent(val intent: Intent) : GallerySideEffect()
    data class LaunchDeleteRequest(val pendingIntent: PendingIntent) : GallerySideEffect()
}

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = MediaRepository(appContext)
    private val exporter = MediaCompatibilityExporter(appContext)
    private val quickShot = QuickShotCoordinator.getInstance(appContext)
    private val macPusher: MacClipboardPusher = quickShot.macPusher
    private val qrServer = LanQrTransferServer()

    private val _uiState = MutableStateFlow(
        GalleryUiState(
            accessLevel = StoragePermissionManager.checkAccessLevel(appContext),
            macEndpointUrl = macPusher.getEndpointUrl(),
            localLanIp = LanQrTransferServer.detectLocalLanIp().orEmpty(),
            quickShot = quickShot.statusState.value,
            instantShareState = quickShot.instantShareState.value
        )
    )
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    private val _sideEffects = MutableSharedFlow<GallerySideEffect>(extraBufferCapacity = 8)
    val sideEffects: SharedFlow<GallerySideEffect> = _sideEffects.asSharedFlow()

    private var activeExportJob: Job? = null
    private var mediaObserverJob: Job? = null
    private var bannerClearJob: Job? = null
    private var debounceRefreshJob: Job? = null
    private var capsuleAutoRestoreJob: Job? = null

    internal var capsuleAutoRestoreDelayMs: Long = 250L

    init {
        observeQuickShotCoordinator()
        refreshPermissionsAndMedia()
        startObservingMediaStore()
        quickShot.ensureObservingMediaStore()
    }

    private fun observeQuickShotCoordinator() {
        viewModelScope.launch {
            quickShot.statusState.collect { status ->
                _uiState.update { it.copy(quickShot = status) }
            }
        }
        viewModelScope.launch {
            quickShot.instantShareState.collect { instant ->
                _uiState.update { it.copy(instantShareState = instant) }
                if (instant != null && _uiState.value.pinnedChannels.isEmpty()) {
                    refreshShareTargets(listOf(instant.screenshot))
                }
            }
        }
        viewModelScope.launch {
            quickShot.events.collect { event ->
                when (event) {
                    is QuickShotEvent.ShowBanner -> showBanner(event.message)
                    is QuickShotEvent.MediaLibraryUpdated -> applyLoadedMediaItems(event.items)
                }
            }
        }
    }

    fun onHostResumed(hostContext: Context = appContext) {
        quickShot.refreshEnvironmentStatus()
        val alive = WindowInstanceArbiter.isAlive(appContext, Role.CAPSULE)
        _uiState.update { it.copy(isCapsuleWindowAlive = alive) }

        if (!quickShot.isCapsulePinnedEnabled()) return

        if (SpatialWindowController.isSpatialRuntimeAvailable()) {
            capsuleAutoRestoreJob?.cancel()
            capsuleAutoRestoreJob = viewModelScope.launch {
                if (capsuleAutoRestoreDelayMs > 0L) {
                    delay(capsuleAutoRestoreDelayMs)
                }
                if (!quickShot.isCapsulePinnedEnabled()) return@launch
                val restoredOrOpened = SpatialWindowController.restoreOrOpenPinnedCapsule(hostContext)
                if (restoredOrOpened) {
                    _uiState.update {
                        it.copy(
                            isCapsuleWindowAlive = WindowInstanceArbiter.isAlive(appContext, Role.CAPSULE) || true
                        )
                    }
                }
            }
        } else {
            quickShot.setInWindowCapsuleVisible(true)
        }
    }

    fun refreshPermissionsAndMedia() {
        val level = StoragePermissionManager.checkAccessLevel(appContext)
        _uiState.update {
            it.copy(
                accessLevel = level,
                localLanIp = LanQrTransferServer.detectLocalLanIp().orEmpty()
            )
        }
        if (level != MediaAccessLevel.DENIED) {
            refreshMedia()
        }
    }

    private fun startObservingMediaStore() {
        mediaObserverJob?.cancel()
        mediaObserverJob = viewModelScope.launch {
            repository.observeMediaStoreChanges().collect {
                debounceRefreshJob?.cancel()
                debounceRefreshJob = launch {
                    delay(350L)
                    refreshMedia(silent = true)
                }
            }
        }
    }

    fun refreshMedia(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true) }
            }
            val items = repository.loadAllMedia()
            applyLoadedMediaItems(items)
            quickShot.onMediaItemsLoaded(items)
        }
    }

    private fun applyLoadedMediaItems(items: List<MediaItem>) {
        _uiState.update { current ->
            applyDerivedCollections(
                current.copy(
                    isLoading = false,
                    allItems = items,
                    selectedIds = current.selectedIds.intersect(items.map { it.id }.toSet())
                )
            )
        }
    }

    // region QuickShot Capsule, Dual-Engine & Instant Crop/Share

    fun openOrToggleQuickShotCapsule(context: Context = appContext) {
        val openedSpatialWindow = SpatialWindowController.openQuickShotCapsule(context)
        if (openedSpatialWindow) {
            quickShot.setCapsulePinnedEnabled(true)
            quickShot.setInWindowCapsuleVisible(false)
            _uiState.update {
                it.copy(
                    isCapsuleWindowAlive = true
                )
            }
        } else {
            val nextVisible = !_uiState.value.quickShot.isInWindowCapsuleVisible
            quickShot.setCapsulePinnedEnabled(nextVisible)
            quickShot.setInWindowCapsuleVisible(nextVisible)
        }
    }

    fun closeFallbackCapsule() {
        quickShot.setCapsulePinnedEnabled(false)
        quickShot.setInWindowCapsuleVisible(false)
    }

    fun triggerQuickScreenshotImmediate() {
        quickShot.triggerImmediateShot(fromCapsuleWindow = false)
    }

    fun triggerQuickScreenshotDelayed() {
        quickShot.triggerDelayedShot(delaySeconds = 2, fromCapsuleWindow = false)
    }

    fun toggleAutoPushToMac() {
        quickShot.toggleAutoPushToMac()
    }

    fun updateInstantCropRegion(region: CropRegion) {
        quickShot.updateInstantCropRegion(region)
    }

    fun resetInstantCropRegion() {
        quickShot.resetInstantCropRegion()
    }

    fun dismissInstantShare() {
        qrServer.stop()
        quickShot.dismissInstantShare()
    }

    private suspend fun prepareInstantScreenshotExport(
        instant: com.yky.pico.gallery.quickshot.QuickShotInstantShareState
    ): ExportedMedia {
        val shot = instant.screenshot
        val crop = instant.cropRegion.clamped()
        return if (!crop.isFullFrame()) {
            quickShot.cropper.cropToCacheJpeg(shot, crop)
        } else {
            exporter.prepareForShare(
                items = listOf(shot),
                mode = ShareMode.ORIGINAL,
                videoPreset = VideoExportPreset.WECHAT_25MB,
                onProgress = {}
            ).first()
        }
    }

    fun shareInstantScreenshotToChannel(channelId: PinnedChannelId) {
        val instant = _uiState.value.instantShareState ?: return
        activeExportJob?.cancel()
        activeExportJob = viewModelScope.launch {
            quickShot.updateInstantShareState { it?.copy(isDispatching = true) }
            try {
                val resolved = withContext(Dispatchers.IO) {
                    ShareChannelCatalog.resolvePinnedChannels(appContext.packageManager)
                }
                _uiState.update { it.copy(pinnedChannels = resolved) }
                val target = resolved.firstOrNull { it.spec.id == channelId }
                val installedPkg = target?.installedPackage
                if (installedPkg == null) {
                    val label = target?.spec?.displayName ?: channelId.name
                    showBanner("头显未安装 $label，已为你开启「手机扫码直传」")
                    quickShot.updateInstantShareState { it?.copy(isDispatching = false) }
                    startInstantScreenshotQrTransfer()
                    return@launch
                }

                val exported = prepareInstantScreenshotExport(instant)
                val intent = ShareIntentBuilder.buildDirectShareIntent(
                    context = appContext,
                    uris = listOf(exported.fileProviderUri),
                    mimeTypes = listOf(exported.mimeType),
                    targetPackage = installedPkg,
                    explicitActivityName = null,
                    customAction = target.spec.customAction
                )
                _sideEffects.tryEmit(GallerySideEffect.LaunchShareIntent(intent))
                val cropTag = if (!instant.cropRegion.isFullFrame()) "裁剪图" else "截图"
                showBanner("正在将$cropTag 发送至 ${target.spec.displayName}")
            } catch (_: CancellationException) {
            } catch (t: Throwable) {
                showBanner("快享发送失败：${t.message ?: "请尝试扫码或复制到 Mac"}")
            } finally {
                quickShot.updateInstantShareState { it?.copy(isDispatching = false) }
            }
        }
    }

    fun pushInstantScreenshotToMac() {
        val instant = _uiState.value.instantShareState ?: return
        val endpoint = _uiState.value.macEndpointUrl
        activeExportJob?.cancel()
        activeExportJob = viewModelScope.launch {
            quickShot.updateInstantShareState { it?.copy(isDispatching = true) }
            try {
                val exported = prepareInstantScreenshotExport(instant)
                val file = TransferableFile.fromFile(exported.file, exported.mimeType, exported.displayName)
                val res = macPusher.pushFiles(listOf(file), endpoint)
                if (res.isSuccess) {
                    val tag = if (!instant.cropRegion.isFullFrame()) "裁剪图已复制到 Mac 剪贴板 · 直接 Cmd+V" else "已复制到 Mac 剪贴板 · 直接 Cmd+V"
                    showBanner("✓ $tag")
                    quickShot.dismissInstantShare()
                } else {
                    showBanner(res.message)
                }
            } catch (_: CancellationException) {
            } catch (t: Throwable) {
                showBanner("快传 Mac 失败：${t.message ?: "请检查接收端是否运行"}")
            } finally {
                quickShot.updateInstantShareState { it?.copy(isDispatching = false) }
            }
        }
    }

    fun startInstantScreenshotQrTransfer() {
        val instant = _uiState.value.instantShareState ?: return
        activeExportJob?.cancel()
        activeExportJob = viewModelScope.launch {
            quickShot.updateInstantShareState { it?.copy(isDispatching = true) }
            try {
                val exported = prepareInstantScreenshotExport(instant)
                val transferFile = TransferableFile.fromFile(exported.file, exported.mimeType, exported.displayName)
                val url = withContext(Dispatchers.IO) { qrServer.start(listOf(transferFile)) }
                val qrBmp = withContext(Dispatchers.Default) { QrCodeGenerator.generateBitmap(url, sizePx = 320) }
                quickShot.updateInstantShareState { current ->
                    current?.copy(
                        isDispatching = false,
                        qrSession = QrTransferSessionUi(
                            isActive = true,
                            url = url,
                            qrBitmap = qrBmp,
                            fileCount = 1
                        )
                    )
                }
            } catch (_: CancellationException) {
            } catch (t: Throwable) {
                quickShot.updateInstantShareState { it?.copy(isDispatching = false) }
                showBanner("启动扫码服务失败：${t.message}")
            }
        }
    }

    fun stopInstantScreenshotQrTransfer() {
        qrServer.stop()
        quickShot.updateInstantShareState { it?.copy(qrSession = QrTransferSessionUi()) }
    }

    fun openFullShareSheetFromInstant() {
        val instant = _uiState.value.instantShareState ?: return
        activeExportJob?.cancel()
        activeExportJob = viewModelScope.launch {
            try {
                val targetItem = if (!instant.cropRegion.isFullFrame()) {
                    val exported = quickShot.cropper.cropToCacheJpeg(instant.screenshot, instant.cropRegion)
                    instant.screenshot.copy(
                        contentUri = exported.fileProviderUri,
                        displayName = exported.displayName,
                        mimeType = exported.mimeType,
                        sizeBytes = exported.sizeBytes
                    )
                } else {
                    instant.screenshot
                }
                qrServer.stop()
                quickShot.dismissInstantShare()
                openShareSheet(listOf(targetItem))
            } catch (t: Throwable) {
                showBanner("打开完整分享面板失败：${t.message}")
            }
        }
    }

    // endregion

    fun selectCategory(category: GalleryCategory) {
        _uiState.update { current ->
            applyDerivedCollections(
                current.copy(
                    selectedCategory = category,
                    activePreviewItemId = null
                )
            )
        }
    }

    fun toggleSearchExpanded() {
        _uiState.update { current ->
            val nextExpanded = !current.isSearchExpanded
            val nextFilter = if (!nextExpanded) MediaFilter() else current.filter
            applyDerivedCollections(
                current.copy(
                    isSearchExpanded = nextExpanded,
                    filter = nextFilter
                )
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { current ->
            applyDerivedCollections(current.copy(filter = current.filter.copy(searchQuery = query)))
        }
    }

    fun updateSizeFilter(sizeFilter: SizeFilter) {
        _uiState.update { current ->
            applyDerivedCollections(current.copy(filter = current.filter.copy(sizeFilter = sizeFilter)))
        }
    }

    fun toggleSpatialFilter() {
        _uiState.update { current ->
            applyDerivedCollections(
                current.copy(filter = current.filter.copy(onlySpatial = !current.filter.onlySpatial))
            )
        }
    }

    fun toggleSelectionMode() {
        _uiState.update { current ->
            val next = !current.isSelectionMode
            current.copy(
                isSelectionMode = next,
                selectedIds = if (next) current.selectedIds else emptySet()
            )
        }
    }

    fun exitSelectionMode() {
        _uiState.update { it.copy(isSelectionMode = false, selectedIds = emptySet()) }
    }

    fun toggleItemSelected(itemId: Long) {
        _uiState.update { current ->
            val nextSet = current.selectedIds.toMutableSet()
            if (!nextSet.add(itemId)) nextSet.remove(itemId)
            current.copy(isSelectionMode = true, selectedIds = nextSet)
        }
    }

    fun toggleSectionSelected(sectionIds: List<Long>) {
        _uiState.update { current ->
            val nextSet = current.selectedIds.toMutableSet()
            val allAlreadySelected = sectionIds.all { it in nextSet }
            if (allAlreadySelected) {
                nextSet.removeAll(sectionIds.toSet())
            } else {
                nextSet.addAll(sectionIds)
            }
            current.copy(isSelectionMode = true, selectedIds = nextSet)
        }
    }

    fun openPreview(itemId: Long) {
        _uiState.update {
            it.copy(
                activePreviewItemId = itemId,
                isPreviewDetailsOpen = false
            )
        }
    }

    fun closePreview() {
        _uiState.update {
            it.copy(
                activePreviewItemId = null,
                isPreviewDetailsOpen = false
            )
        }
    }

    fun togglePreviewDetails() {
        _uiState.update { it.copy(isPreviewDetailsOpen = !it.isPreviewDetailsOpen) }
    }

    fun navigatePreview(delta: Int) {
        _uiState.update { current ->
            val list = current.visibleItems
            if (list.isEmpty()) return@update current
            val idx = list.indexOfFirst { it.id == current.activePreviewItemId }
            if (idx < 0) return@update current
            val nextIdx = (idx + delta).coerceIn(0, list.lastIndex)
            current.copy(activePreviewItemId = list[nextIdx].id)
        }
    }

    fun toggleFavoritesFor(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val targetFavorite = !items.all { it.isFavorite }
        viewModelScope.launch {
            repository.toggleFavorites(items, targetFavorite)
            val ids = items.map { it.id }.toSet()
            _uiState.update { current ->
                val updated = current.allItems.map { item ->
                    if (item.id in ids) item.copy(isFavorite = targetFavorite) else item
                }
                applyDerivedCollections(current.copy(allItems = updated))
            }
            showBanner(if (targetFavorite) "已加入收藏 (${items.size} 项)" else "已取消收藏 (${items.size} 项)")
        }
    }

    fun requestDeleteConfirmation(items: List<MediaItem>) {
        if (items.isEmpty()) return
        _uiState.update { it.copy(pendingDeleteItems = items) }
    }

    fun dismissDeleteConfirmation() {
        _uiState.update { it.copy(pendingDeleteItems = emptyList()) }
    }

    fun confirmDeletePendingItems() {
        val toDelete = _uiState.value.pendingDeleteItems
        _uiState.update { it.copy(pendingDeleteItems = emptyList()) }
        if (toDelete.isEmpty()) return

        val pendingIntent = repository.createDeleteRequest(toDelete)
        if (pendingIntent != null) {
            _sideEffects.tryEmit(GallerySideEffect.LaunchDeleteRequest(pendingIntent))
        } else {
            showBanner("系统无法为选定项目创建删除请求，请检查存储权限")
        }
    }

    fun onDeleteCompleted(success: Boolean) {
        if (success) {
            _uiState.update {
                it.copy(
                    isSelectionMode = false,
                    selectedIds = emptySet(),
                    activePreviewItemId = null
                )
            }
            showBanner("已删除所选媒体")
            refreshMedia(silent = true)
        }
    }

    // region Share Cloud Sheet & Omnichannel Share Engine

    fun openShareSheet(items: List<MediaItem>) {
        if (items.isEmpty()) {
            showBanner("请先选择要分享的照片或视频")
            return
        }
        val recommendedMode = if (SharePreflightAnalyzer.shouldRecommendCompatible2D(items)) {
            ShareMode.COMPATIBLE_2D
        } else {
            ShareMode.ORIGINAL
        }

        _uiState.update {
            it.copy(
                isShareSheetOpen = true,
                shareTargetItems = items,
                shareMode = recommendedMode,
                exportProgress = ExportProgress(),
                pendingGuardrail = null,
                qrSession = QrTransferSessionUi()
            )
        }
        qrServer.stop()
        refreshShareTargets(items)
    }

    fun closeShareSheet() {
        activeExportJob?.cancel()
        qrServer.stop()
        _uiState.update {
            it.copy(
                isShareSheetOpen = false,
                exportProgress = ExportProgress(),
                pendingGuardrail = null,
                qrSession = QrTransferSessionUi()
            )
        }
    }

    fun setShareMode(mode: ShareMode) {
        _uiState.update { it.copy(shareMode = mode, pendingGuardrail = null) }
    }

    fun setVideoExportPreset(preset: VideoExportPreset) {
        _uiState.update { it.copy(videoPreset = preset, pendingGuardrail = null) }
    }

    fun cancelActiveExport() {
        activeExportJob?.cancel()
        _uiState.update {
            it.copy(
                exportProgress = ExportProgress(),
                statusBanner = "已取消媒体转换"
            )
        }
    }

    private fun refreshShareTargets(items: List<MediaItem>) {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = appContext.packageManager
            val pinned = ShareChannelCatalog.resolvePinnedChannels(pm)
            val mimeType = ShareIntentBuilder.resolveAggregateMimeType(items.map { it.mimeType })
            val dynamic = ShareChannelCatalog.queryDynamicShareApps(
                packageManager = pm,
                mimeType = mimeType,
                isMultiple = items.size > 1,
                selfPackageName = appContext.packageName
            )
            val localSendInstalled = ShareChannelCatalog.isPackageInstalled(
                pm,
                ShareChannelCatalog.PKG_LOCALSEND
            )
            _uiState.update {
                it.copy(
                    pinnedChannels = pinned,
                    dynamicApps = dynamic,
                    isLocalSendInstalled = localSendInstalled
                )
            }
        }
    }

    fun onPinnedChannelClick(channel: ResolvedPinnedChannel) {
        val state = _uiState.value
        val guardrail = SharePreflightAnalyzer.analyzeForPinnedChannel(
            channel = channel,
            items = state.shareTargetItems,
            mode = state.shareMode,
            videoPreset = state.videoPreset
        )

        if (guardrail != ShareGuardrail.Clear) {
            _uiState.update {
                it.copy(pendingGuardrail = PendingGuardrailPrompt(guardrail, channel))
            }
            return
        }

        val targetPkg = channel.installedPackage ?: return
        executeExportAndDispatch(
            items = state.shareTargetItems,
            mode = state.shareMode,
            videoPreset = state.videoPreset,
            targetPackage = targetPkg,
            explicitActivityName = null,
            customAction = channel.spec.customAction,
            targetLabel = channel.spec.displayName
        )
    }

    fun dismissGuardrail() {
        _uiState.update { it.copy(pendingGuardrail = null) }
    }

    fun resolveWeChatSwitchTo24MbAndSend() {
        val prompt = _uiState.value.pendingGuardrail ?: return
        val channel = prompt.targetChannel ?: return
        val targetPkg = channel.installedPackage ?: return
        _uiState.update {
            it.copy(
                shareMode = ShareMode.COMPATIBLE_2D,
                videoPreset = VideoExportPreset.WECHAT_25MB,
                pendingGuardrail = null
            )
        }
        executeExportAndDispatch(
            items = _uiState.value.shareTargetItems,
            mode = ShareMode.COMPATIBLE_2D,
            videoPreset = VideoExportPreset.WECHAT_25MB,
            targetPackage = targetPkg,
            explicitActivityName = null,
            customAction = channel.spec.customAction,
            targetLabel = channel.spec.displayName
        )
    }

    fun resolveSendSubsetToChannel(maxCount: Int) {
        val prompt = _uiState.value.pendingGuardrail ?: return
        val channel = prompt.targetChannel ?: return
        val targetPkg = channel.installedPackage ?: return
        val subset = _uiState.value.shareTargetItems.take(maxCount)
        _uiState.update { it.copy(pendingGuardrail = null) }
        executeExportAndDispatch(
            items = subset,
            mode = _uiState.value.shareMode,
            videoPreset = _uiState.value.videoPreset,
            targetPackage = targetPkg,
            explicitActivityName = null,
            customAction = channel.spec.customAction,
            targetLabel = channel.spec.displayName
        )
    }

    fun onDynamicAppClick(app: DynamicShareApp) {
        val state = _uiState.value
        executeExportAndDispatch(
            items = state.shareTargetItems,
            mode = state.shareMode,
            videoPreset = state.videoPreset,
            targetPackage = app.packageName,
            explicitActivityName = app.activityName,
            customAction = null,
            targetLabel = app.label
        )
    }

    fun onLocalSendClick() {
        val state = _uiState.value
        if (!state.isLocalSendInstalled) {
            showBanner("头显未安装 LocalSend，已为你推荐「手机扫码直传」或「复制到 Mac 剪贴板」")
            startQrTransfer()
            return
        }
        executeExportAndDispatch(
            items = state.shareTargetItems,
            mode = state.shareMode,
            videoPreset = state.videoPreset,
            targetPackage = ShareChannelCatalog.PKG_LOCALSEND,
            explicitActivityName = null,
            customAction = null,
            targetLabel = "LocalSend"
        )
    }

    fun onSystemChooserClick() {
        val state = _uiState.value
        activeExportJob?.cancel()
        activeExportJob = viewModelScope.launch {
            try {
                val exported = exporter.prepareForShare(
                    items = state.shareTargetItems,
                    mode = state.shareMode,
                    videoPreset = state.videoPreset
                ) { progress ->
                    _uiState.update { it.copy(exportProgress = progress) }
                }
                val intent = ShareIntentBuilder.buildSystemChooserIntent(
                    context = appContext,
                    uris = exported.map { it.fileProviderUri },
                    mimeTypes = exported.map { it.mimeType }
                )
                _sideEffects.tryEmit(GallerySideEffect.LaunchShareIntent(intent))
            } catch (_: CancellationException) {
            } catch (t: Throwable) {
                showBanner("拉起系统分享失败：${t.message ?: "未知错误"}")
            } finally {
                _uiState.update { it.copy(exportProgress = ExportProgress()) }
            }
        }
    }

    private fun executeExportAndDispatch(
        items: List<MediaItem>,
        mode: ShareMode,
        videoPreset: VideoExportPreset,
        targetPackage: String,
        explicitActivityName: String?,
        customAction: String?,
        targetLabel: String
    ) {
        activeExportJob?.cancel()
        activeExportJob = viewModelScope.launch {
            try {
                val exported = exporter.prepareForShare(
                    items = items,
                    mode = mode,
                    videoPreset = videoPreset
                ) { progress ->
                    _uiState.update { it.copy(exportProgress = progress) }
                }
                val intent = ShareIntentBuilder.buildDirectShareIntent(
                    context = appContext,
                    uris = exported.map { it.fileProviderUri },
                    mimeTypes = exported.map { it.mimeType },
                    targetPackage = targetPackage,
                    explicitActivityName = explicitActivityName,
                    customAction = customAction
                )
                _sideEffects.tryEmit(GallerySideEffect.LaunchShareIntent(intent))
                showBanner("正在拉起 $targetLabel 分享 (${exported.size} 项)")
            } catch (_: CancellationException) {
            } catch (t: Throwable) {
                showBanner("分享至 $targetLabel 失败：${t.message ?: "请尝试系统更多分享或扫码直传"}")
            } finally {
                _uiState.update { it.copy(exportProgress = ExportProgress()) }
            }
        }
    }

    fun startQrTransfer() {
        val state = _uiState.value
        val items = state.shareTargetItems
        if (items.isEmpty()) return

        _uiState.update { it.copy(pendingGuardrail = null) }
        activeExportJob?.cancel()
        activeExportJob = viewModelScope.launch {
            try {
                val exported = exporter.prepareForShare(
                    items = items,
                    mode = state.shareMode,
                    videoPreset = state.videoPreset
                ) { progress ->
                    _uiState.update { it.copy(exportProgress = progress) }
                }
                val transferFiles = exported.map {
                    TransferableFile.fromFile(it.file, it.mimeType, it.displayName)
                }
                val url = withContext(Dispatchers.IO) {
                    qrServer.start(transferFiles)
                }
                val qrBmp = withContext(Dispatchers.Default) {
                    QrCodeGenerator.generateBitmap(url, sizePx = 420)
                }
                _uiState.update {
                    it.copy(
                        exportProgress = ExportProgress(),
                        qrSession = QrTransferSessionUi(
                            isActive = true,
                            url = url,
                            qrBitmap = qrBmp,
                            fileCount = transferFiles.size
                        )
                    )
                }
            } catch (_: CancellationException) {
            } catch (t: Throwable) {
                _uiState.update { it.copy(exportProgress = ExportProgress()) }
                showBanner("启动局域网扫码服务失败：${t.message}")
            }
        }
    }

    fun stopQrTransfer() {
        qrServer.stop()
        _uiState.update { it.copy(qrSession = QrTransferSessionUi()) }
    }

    fun pushToMacClipboard(items: List<MediaItem> = _uiState.value.shareTargetItems) {
        if (items.isEmpty()) return
        val state = _uiState.value
        activeExportJob?.cancel()
        activeExportJob = viewModelScope.launch {
            _uiState.update { it.copy(isPushingToMac = true, pendingGuardrail = null) }
            try {
                val exported = exporter.prepareForShare(
                    items = items,
                    mode = state.shareMode,
                    videoPreset = state.videoPreset
                ) { progress ->
                    _uiState.update { it.copy(exportProgress = progress) }
                }
                val files = exported.map {
                    TransferableFile.fromFile(it.file, it.mimeType, it.displayName)
                }
                val result = macPusher.pushFiles(files, state.macEndpointUrl)
                showBanner(result.message)
            } catch (_: CancellationException) {
            } catch (t: Throwable) {
                showBanner("快传 Mac 失败：${t.message ?: "请检查接收端是否运行"}")
            } finally {
                _uiState.update {
                    it.copy(isPushingToMac = false, exportProgress = ExportProgress())
                }
            }
        }
    }

    // endregion

    // region Settings Dialog

    fun openSettingsDialog() {
        quickShot.refreshEnvironmentStatus()
        _uiState.update {
            it.copy(
                isSettingsDialogOpen = true,
                localLanIp = LanQrTransferServer.detectLocalLanIp().orEmpty()
            )
        }
    }

    fun closeSettingsDialog() {
        _uiState.update { it.copy(isSettingsDialogOpen = false) }
    }

    fun updateMacEndpointUrl(url: String) {
        macPusher.setEndpointUrl(url)
        _uiState.update { it.copy(macEndpointUrl = url) }
    }

    fun testMacReceiverHealth() {
        val url = _uiState.value.macEndpointUrl
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingMacHealth = true, macHealthStatus = "正在探测 Mac 接收端...") }
            val result = macPusher.pingHealth(url)
            quickShot.refreshEnvironmentStatus()
            _uiState.update {
                it.copy(
                    isTestingMacHealth = false,
                    macHealthStatus = result.fold(
                        onSuccess = { msg -> "连通成功：$msg" },
                        onFailure = { err -> "未连通：${err.message ?: "请确认已执行 adb reverse 与接收脚本"}" }
                    )
                )
            }
        }
    }

    // endregion

    fun showBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
        bannerClearJob?.cancel()
        bannerClearJob = viewModelScope.launch {
            delay(4200L)
            _uiState.update { if (it.statusBanner == message) it.copy(statusBanner = null) else it }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun applyDerivedCollections(state: GalleryUiState): GalleryUiState {
        val counts = TimelineGrouper.categoryCounts(state.allItems)
        val filtered = TimelineGrouper.filterMedia(state.allItems, state.selectedCategory, state.filter)
        val sections = TimelineGrouper.groupByTimeline(filtered)
        return state.copy(
            categoryCounts = counts,
            visibleItems = filtered,
            timelineSections = sections
        )
    }

    override fun onCleared() {
        super.onCleared()
        activeExportJob?.cancel()
        capsuleAutoRestoreJob?.cancel()
        qrServer.stop()
    }
}
