package com.yky.pico.gallery.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pico.spatial.ui.design.Text
import com.yky.pico.gallery.media.MediaAccessLevel
import com.yky.pico.gallery.media.StoragePermissionManager
import com.yky.pico.gallery.ui.screens.DeleteConfirmDialog
import com.yky.pico.gallery.ui.screens.GalleryMainScreen
import com.yky.pico.gallery.ui.screens.MediaPreviewScreen
import com.yky.pico.gallery.ui.screens.QuickShotCapsulePanel
import com.yky.pico.gallery.ui.screens.QuickShotInstantShareSheet
import com.yky.pico.gallery.ui.screens.ShareCloudSheet
import com.yky.pico.gallery.ui.screens.TransferSettingsDialog
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTheme
import com.yky.pico.gallery.ui.theme.LocalSpatialHoverEnabled
import com.yky.pico.gallery.ui.theme.picoDisableHover
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.viewmodel.GallerySideEffect
import com.yky.pico.gallery.viewmodel.GalleryViewModel

@Composable
fun GalleryAppRoot(
    modifier: Modifier = Modifier,
    viewModel: GalleryViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionsAndMedia()
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDeleteCompleted(result.resultCode == Activity.RESULT_OK)
    }

    DisposableEffect(lifecycleOwner, viewModel, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onHostResumed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (state.accessLevel == MediaAccessLevel.DENIED) {
            permissionLauncher.launch(StoragePermissionManager.requiredPermissions())
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.sideEffects.collect { effect ->
            when (effect) {
                is GallerySideEffect.LaunchShareIntent -> {
                    try {
                        context.startActivity(effect.intent)
                    } catch (_: ActivityNotFoundException) {
                        viewModel.showBanner("目标应用暂不支持直接接收该格式，建议改用「系统更多分享」或「手机扫码直传」")
                    } catch (t: Throwable) {
                        viewModel.showBanner("分享拉起异常：${t.message ?: "请重试"}")
                    }
                }

                is GallerySideEffect.LaunchDeleteRequest -> {
                    try {
                        deleteLauncher.launch(
                            IntentSenderRequest.Builder(effect.pendingIntent.intentSender).build()
                        )
                    } catch (t: Throwable) {
                        viewModel.showBanner("删除授权弹窗异常：${t.message}")
                    }
                }
            }
        }
    }

    val galleryGridState = rememberLazyGridState()
    val hasActiveOverlay = state.isShareSheetOpen ||
        state.instantShareState != null ||
        state.pendingDeleteItems.isNotEmpty()

    CloudCrystalTheme {
        Box(modifier = modifier.fillMaxSize()) {
            val previewItem = state.activePreviewItem
            when {
                // Dedicated full-window Settings view: unmounts underlying photo grid completely
                // so photos and foreground controls can never Z-fight or flicker on PICO OS 6.4.0.
                state.isSettingsDialogOpen -> {
                    TransferSettingsDialog(
                        macEndpointUrl = state.macEndpointUrl,
                        macHealthStatus = state.macHealthStatus,
                        isTestingHealth = state.isTestingMacHealth,
                        localLanIp = state.localLanIp,
                        videoPreset = state.videoPreset,
                        quickShot = state.quickShot,
                        onEndpointChange = viewModel::updateMacEndpointUrl,
                        onTestHealth = viewModel::testMacReceiverHealth,
                        onSelectVideoPreset = viewModel::setVideoExportPreset,
                        onToggleAutoPushMac = viewModel::toggleAutoPushToMac,
                        onRefreshMedia = { viewModel.refreshMedia(silent = false) },
                        onClose = viewModel::closeSettingsDialog
                    )
                }

                previewItem != null -> {
                    CompositionLocalProvider(LocalSpatialHoverEnabled provides !hasActiveOverlay) {
                        Box(modifier = Modifier.fillMaxSize().picoDisableHover(hasActiveOverlay)) {
                            MediaPreviewScreen(
                                item = previewItem,
                                currentIndex = state.activePreviewIndex,
                                totalCount = state.visibleItems.size,
                                isDetailsOpen = state.isPreviewDetailsOpen,
                                onBack = viewModel::closePreview,
                                onPrevious = { viewModel.navigatePreview(-1) },
                                onNext = { viewModel.navigatePreview(1) },
                                onShare = { viewModel.openShareSheet(listOf(previewItem)) },
                                onPushToMac = { viewModel.pushToMacClipboard(listOf(previewItem)) },
                                onToggleFavorite = { viewModel.toggleFavoritesFor(listOf(previewItem)) },
                                onDelete = { viewModel.requestDeleteConfirmation(listOf(previewItem)) },
                                onToggleDetails = viewModel::togglePreviewDetails
                            )
                        }
                    }
                }

                else -> {
                    CompositionLocalProvider(LocalSpatialHoverEnabled provides !hasActiveOverlay) {
                        Box(modifier = Modifier.fillMaxSize().picoDisableHover(hasActiveOverlay)) {
                            GalleryMainScreen(
                                state = state,
                                onSelectCategory = viewModel::selectCategory,
                                onToggleSearch = viewModel::toggleSearchExpanded,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSizeFilterChange = viewModel::updateSizeFilter,
                                onToggleSpatialFilter = viewModel::toggleSpatialFilter,
                                onToggleSelectionMode = viewModel::toggleSelectionMode,
                                onExitSelectionMode = viewModel::exitSelectionMode,
                                onItemClick = { item ->
                                    if (state.isSelectionMode) {
                                        viewModel.toggleItemSelected(item.id)
                                    } else {
                                        viewModel.openPreview(item.id)
                                    }
                                },
                                onItemLongClick = { item ->
                                    viewModel.toggleItemSelected(item.id)
                                },
                                onToggleSectionSelected = viewModel::toggleSectionSelected,
                                onRefresh = { viewModel.refreshMedia(silent = false) },
                                onOpenSettings = viewModel::openSettingsDialog,
                                onRequestPermissions = {
                                    permissionLauncher.launch(StoragePermissionManager.requiredPermissions())
                                },
                                onShareSelected = { viewModel.openShareSheet(state.selectedItems) },
                                onToggleFavoriteSelected = { viewModel.toggleFavoritesFor(state.selectedItems) },
                                onDeleteSelected = { viewModel.requestDeleteConfirmation(state.selectedItems) },
                                onOpenQuickShotCapsule = { viewModel.openOrToggleQuickShotCapsule(context) },
                                gridState = galleryGridState
                            )
                        }
                    }
                }
            }

            // In-Window Floating Corner Capsule Fallback (used cleanly on non-PICO / Robolectric hosts)
            AnimatedVisibility(
                visible = state.quickShot.isInWindowCapsuleVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 74.dp, end = 24.dp)
            ) {
                QuickShotCapsulePanel(
                    status = state.quickShot,
                    onImmediateShot = viewModel::triggerQuickScreenshotImmediate,
                    onDelayedShot = viewModel::triggerQuickScreenshotDelayed,
                    onOpenGallery = viewModel::closeFallbackCapsule,
                    onCloseFallback = viewModel::closeFallbackCapsule
                )
            }

            // Post-Capture Compact Cloud Crystal Quick Share + Free-Drag Crop Overlay ("刚截的图")
            if (!state.isSettingsDialogOpen) state.instantShareState?.let { instant ->
                QuickShotInstantShareSheet(
                    state = instant,
                    pinnedChannels = state.pinnedChannels,
                    autoPushToMac = state.quickShot.autoPushToMac,
                    onCropChange = viewModel::updateInstantCropRegion,
                    onResetCrop = viewModel::resetInstantCropRegion,
                    onShareToChannel = viewModel::shareInstantScreenshotToChannel,
                    onPushToMac = viewModel::pushInstantScreenshotToMac,
                    onStartQrTransfer = viewModel::startInstantScreenshotQrTransfer,
                    onStopQrTransfer = viewModel::stopInstantScreenshotQrTransfer,
                    onOpenFullShareSheet = viewModel::openFullShareSheetFromInstant,
                    onToggleAutoPushMac = viewModel::toggleAutoPushToMac,
                    onDismiss = viewModel::dismissInstantShare
                )
            }

            // Full-channel Cloud Crystal Share Overlay
            if (state.isShareSheetOpen && !state.isSettingsDialogOpen) {
                ShareCloudSheet(
                    items = state.shareTargetItems,
                    shareMode = state.shareMode,
                    videoPreset = state.videoPreset,
                    pinnedChannels = state.pinnedChannels,
                    dynamicApps = state.dynamicApps,
                    isLocalSendInstalled = state.isLocalSendInstalled,
                    exportProgress = state.exportProgress,
                    qrSession = state.qrSession,
                    pendingGuardrail = state.pendingGuardrail,
                    macEndpointUrl = state.macEndpointUrl,
                    isPushingToMac = state.isPushingToMac,
                    onSelectShareMode = viewModel::setShareMode,
                    onSelectVideoPreset = viewModel::setVideoExportPreset,
                    onCancelExport = viewModel::cancelActiveExport,
                    onPinnedChannelClick = viewModel::onPinnedChannelClick,
                    onDynamicAppClick = viewModel::onDynamicAppClick,
                    onSystemChooserClick = viewModel::onSystemChooserClick,
                    onStartQrTransfer = viewModel::startQrTransfer,
                    onStopQrTransfer = viewModel::stopQrTransfer,
                    onPushToMac = { viewModel.pushToMacClipboard() },
                    onLocalSendClick = viewModel::onLocalSendClick,
                    onOpenSettings = viewModel::openSettingsDialog,
                    onDismissGuardrail = viewModel::dismissGuardrail,
                    onResolveWeChat24Mb = viewModel::resolveWeChatSwitchTo24MbAndSend,
                    onResolveSendSubset = viewModel::resolveSendSubsetToChannel,
                    onClose = viewModel::closeShareSheet
                )
            }



            // Delete Secondary Confirmation Modal
            if (state.pendingDeleteItems.isNotEmpty()) {
                DeleteConfirmDialog(
                    items = state.pendingDeleteItems,
                    onConfirm = viewModel::confirmDeletePendingItems,
                    onDismiss = viewModel::dismissDeleteConfirmation
                )
            }

            // Top Floating Cloud Crystal Toast Banner
            AnimatedVisibility(
                visible = state.statusBanner != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(30f)
                    .padding(top = 18.dp)
            ) {
                state.statusBanner?.let { msg ->
                    val isGreenSuccess = msg.startsWith("✓") || msg.contains("已复制到 Mac") || msg.contains("已推 Mac")
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(CloudCrystalColors.OverlaySurface)
                            .border(
                                1.dp,
                                if (isGreenSuccess) CloudCrystalColors.AccentSuccess.copy(alpha = 0.55f) else CloudCrystalColors.LineHairline,
                                RoundedCornerShape(999.dp)
                            )
                            .clickable(onClick = viewModel::dismissBanner)
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = msg,
                            style = CloudCrystalTypography.labelMedium().copy(
                                color = if (isGreenSuccess) CloudCrystalColors.AccentSuccess else CloudCrystalColors.TextPrimary
                            )
                        )
                    }
                }
            }
        }
    }
}
