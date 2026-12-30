package com.yky.pico.gallery.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.filled.Settings
import com.pico.spatial.ui.design.icons.outlined.Search
import com.yky.pico.gallery.R
import com.yky.pico.gallery.media.GalleryCategory
import com.yky.pico.gallery.media.MediaAccessLevel
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.SizeFilter
import com.yky.pico.gallery.ui.components.CloudCrystalActionPill
import com.yky.pico.gallery.ui.components.CloudCrystalIconCircleButton
import com.yky.pico.gallery.ui.components.CloudCrystalSelectionDock
import com.yky.pico.gallery.ui.components.GalleryVectors
import com.yky.pico.gallery.ui.components.MediaGridTile
import com.yky.pico.gallery.ui.components.categoryIcon
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.ui.theme.isHeadlessTestHost
import com.yky.pico.gallery.ui.theme.picoHoverEffect
import com.yky.pico.gallery.viewmodel.GalleryUiState

@Composable
fun GalleryMainScreen(
    state: GalleryUiState,
    onSelectCategory: (GalleryCategory) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSizeFilterChange: (SizeFilter) -> Unit,
    onToggleSpatialFilter: () -> Unit,
    onToggleSelectionMode: () -> Unit,
    onExitSelectionMode: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onItemLongClick: (MediaItem) -> Unit,
    onToggleSectionSelected: (List<Long>) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestPermissions: () -> Unit,
    onShareSelected: () -> Unit,
    onToggleFavoriteSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onOpenQuickShotCapsule: () -> Unit = {},
    gridState: LazyGridState = rememberLazyGridState(),
    modifier: Modifier = Modifier
) {
    // S1: Thin translucent tint over OS material on PICO (borderless; OS handles window corner radius)
    val rootBg = if (isHeadlessTestHost()) {
        CloudCrystalColors.WindowFallback
    } else {
        CloudCrystalColors.WindowTint
    }
    val isCapsuleActive = state.isCapsuleWindowAlive || state.quickShot.isInWindowCapsuleVisible
    val isMacConnected = state.quickShot.macReachable && state.quickShot.macAdbReady

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(rootBg)
            .padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left Borderless Cloud Crystal Frost Sidebar Navigation
        CloudCrystalSidebar(
            selectedCategory = state.selectedCategory,
            categoryCounts = state.categoryCounts,
            isMacConnected = isMacConnected,
            onSelectCategory = onSelectCategory,
            onOpenSettings = onOpenSettings,
            modifier = Modifier
                .width(224.dp)
                .fillMaxHeight()
        )

        // Right Main Spatial Content Pane
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                GalleryTopToolbar(
                    category = state.selectedCategory,
                    visibleCount = state.visibleItems.size,
                    isSelectionMode = state.isSelectionMode,
                    isSearchExpanded = state.isSearchExpanded,
                    isCapsuleActive = isCapsuleActive,
                    searchQuery = state.filter.searchQuery,
                    sizeFilter = state.filter.sizeFilter,
                    onlySpatial = state.filter.onlySpatial,
                    onOpenQuickShotCapsule = onOpenQuickShotCapsule,
                    onToggleSearch = onToggleSearch,
                    onSearchQueryChange = onSearchQueryChange,
                    onSizeFilterChange = onSizeFilterChange,
                    onToggleSpatialFilter = onToggleSpatialFilter,
                    onToggleSelectionMode = onToggleSelectionMode,
                    onOpenSettings = onOpenSettings
                )

                // Android 15/16 Partial Permission Banner
                if (state.accessLevel == MediaAccessLevel.PARTIAL_USER_SELECTED) {
                    Spacer(modifier = Modifier.height(12.dp))
                    PartialPermissionBanner(onGrantAll = onRequestPermissions)
                }

                Spacer(modifier = Modifier.height(12.dp))

                when {
                    state.accessLevel == MediaAccessLevel.DENIED -> {
                        PermissionRequiredPlaceholder(
                            onGrant = onRequestPermissions,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    state.timelineSections.isEmpty() && !state.isLoading -> {
                        EmptyGalleryPlaceholder(
                            category = state.selectedCategory,
                            hasActiveFilter = state.filter.isActive,
                            onRefresh = onRefresh,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }

                    else -> {
                        val bottomDockSpace = if (state.isSelectionMode) 96.dp else 16.dp
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(5),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(
                                start = 2.dp,
                                end = 4.dp,
                                top = 2.dp,
                                bottom = bottomDockSpace
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            state.timelineSections.forEach { section ->
                                item(
                                    key = "header_${section.id}",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    val sectionIds = section.items.map { it.id }
                                    val allSectionSelected = sectionIds.isNotEmpty() &&
                                        sectionIds.all { it in state.selectedIds }
                                    TimelineSectionHeader(
                                        title = section.title,
                                        count = section.items.size,
                                        selectionMode = state.isSelectionMode,
                                        allSelected = allSectionSelected,
                                        onToggleSelectGroup = {
                                            onToggleSectionSelected(sectionIds)
                                        }
                                    )
                                }

                                items(
                                    items = section.items,
                                    key = { "media_${it.id}" }
                                ) { mediaItem ->
                                    MediaGridTile(
                                        item = mediaItem,
                                        selectionMode = state.isSelectionMode,
                                        isSelected = mediaItem.id in state.selectedIds,
                                        onClick = { onItemClick(mediaItem) },
                                        onLongClick = { onItemLongClick(mediaItem) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Centered Floating Selection Pill Dock
            val selectedItems = state.selectedItems
            val allSelectedFav = selectedItems.isNotEmpty() && selectedItems.all { it.isFavorite }

            androidx.compose.animation.AnimatedVisibility(
                visible = state.isSelectionMode,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                CloudCrystalSelectionDock(
                    selectedCount = state.selectedIds.size,
                    allSelectedFavorited = allSelectedFav,
                    onShare = onShareSelected,
                    onToggleFavorite = onToggleFavoriteSelected,
                    onDelete = onDeleteSelected,
                    onCancel = onExitSelectionMode
                )
            }
        }
    }
}

@Composable
private fun CloudCrystalSidebar(
    selectedCategory: GalleryCategory,
    categoryCounts: Map<GalleryCategory, Int>,
    isMacConnected: Boolean,
    onSelectCategory: (GalleryCategory) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(CloudCrystalColors.SidebarSurface)
            .border(1.dp, CloudCrystalColors.LineSubtleControl, RoundedCornerShape(24.dp))
            .padding(horizontal = 12.dp, vertical = 16.dp)
    ) {
        // S7: Brand Header — 28dp Mint Smiling Camera icon + "空间相册+" (no internal subtitle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_brand_mint_camera),
                contentDescription = "空间相册+",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Text(
                text = "空间相册+",
                style = CloudCrystalTypography.sectionTitle().copy(fontSize = 17.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // S8: 16dp breathing room instead of hairline divider
        Spacer(modifier = Modifier.height(16.dp))

        // Category Navigation List
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f)
        ) {
            GalleryCategory.entries.forEach { category ->
                val isSelected = category == selectedCategory
                val count = categoryCounts[category] ?: 0
                SidebarNavRow(
                    category = category,
                    count = count,
                    selected = isSelected,
                    onClick = { onSelectCategory(category) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // S11: Compact single-line bottom status pill (LAN IP moved to Settings)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .picoHoverEffect(RoundedCornerShape(999.dp))
                .clip(RoundedCornerShape(999.dp))
                .background(
                    if (isMacConnected) CloudCrystalColors.AccentSuccessSoft else CloudCrystalColors.CardSurface
                )
                .clickable(onClick = onOpenSettings)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isMacConnected) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(CloudCrystalColors.AccentSuccess)
                )
                Text(
                    text = "Mac 已连接",
                    style = CloudCrystalTypography.labelMedium().copy(
                        fontSize = 13.sp,
                        color = CloudCrystalColors.AccentSuccess
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Icon(
                    imageVector = GalleryVectors.LaptopMac,
                    contentDescription = null,
                    tint = CloudCrystalColors.TextTertiary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "快传设置",
                    style = CloudCrystalTypography.labelMedium().copy(
                        fontSize = 13.sp,
                        color = CloudCrystalColors.TextSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SidebarNavRow(
    category: GalleryCategory,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    // v1.2.1: Soft Mint glass highlight harmonized with the Mint Smiling Camera icon
    val bgColor = if (selected) CloudCrystalColors.SelectedSurface else Color.Transparent
    val borderMod = if (selected) {
        Modifier.border(1.dp, CloudCrystalColors.AccentPrimaryBorder, shape)
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .picoHoverEffect(shape)
            .clip(shape)
            .background(bgColor, shape)
            .then(borderMod)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Icon(
            imageVector = categoryIcon(category),
            contentDescription = category.label,
            tint = if (selected) CloudCrystalColors.AccentMint else CloudCrystalColors.TextTertiary,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = category.label,
            style = CloudCrystalTypography.titleMedium().copy(
                fontSize = 14.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) CloudCrystalColors.TextPrimary else CloudCrystalColors.TextSecondary
            ),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        // S9: Hide zero count; subtle mint badge when selected, plain tertiary count when unselected
        if (count > 0) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(CloudCrystalColors.AccentPrimarySoft)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = count.toString(),
                        style = CloudCrystalTypography.badge().copy(
                            color = CloudCrystalColors.AccentPrimaryOnGlass
                        )
                    )
                }
            } else {
                Text(
                    text = count.toString(),
                    style = CloudCrystalTypography.badge().copy(
                        fontWeight = FontWeight.Medium,
                        color = CloudCrystalColors.TextTertiary
                    ),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun GalleryTopToolbar(
    category: GalleryCategory,
    visibleCount: Int,
    isSelectionMode: Boolean,
    isSearchExpanded: Boolean,
    isCapsuleActive: Boolean,
    searchQuery: String,
    sizeFilter: SizeFilter,
    onlySpatial: Boolean,
    onOpenQuickShotCapsule: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSizeFilterChange: (SizeFilter) -> Unit,
    onToggleSpatialFilter: () -> Unit,
    onToggleSelectionMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // S2-S6: Streamlined 4-control toolbar: [Title · Count] ...... [🔍] [Capsule] [选择] [⚙]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = category.label,
                    style = CloudCrystalTypography.displayTitle()
                )
                Text(
                    text = "· $visibleCount",
                    style = CloudCrystalTypography.bodyMedium().copy(
                        fontSize = 16.sp,
                        color = CloudCrystalColors.TextTertiary,
                        fontFeatureSettings = "tnum"
                    )
                )
            }

            // 1. Search / Filter 40dp Circle Button (S4)
            CloudCrystalIconCircleButton(
                icon = PicoIcons.Outlined.Search,
                contentDescription = "搜索筛选",
                active = isSearchExpanded || searchQuery.isNotBlank() || onlySpatial || sizeFilter != SizeFilter.ALL,
                onClick = onToggleSearch
            )

            // 2. Floating Capsule 40dp Circle Button (S3)
            CloudCrystalIconCircleButton(
                icon = GalleryVectors.FloatingCapsule,
                contentDescription = "悬浮胶囊",
                active = isCapsuleActive,
                badgeDotColor = if (isCapsuleActive) CloudCrystalColors.AccentMint else null,
                onClick = onOpenQuickShotCapsule
            )

            // 3. Selection Toggle Text Pill (sole text button in top bar)
            CloudCrystalActionPill(
                label = if (isSelectionMode) "完成" else "选择",
                primary = isSelectionMode,
                onClick = onToggleSelectionMode
            )

            // 4. Settings 40dp Circle Button
            CloudCrystalIconCircleButton(
                icon = PicoIcons.Filled.Settings,
                contentDescription = "设置",
                onClick = onOpenSettings
            )
        }

        // Expandable Frosted Search & Filter Bar (S4)
        if (isSearchExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CloudCrystalColors.CardSurface)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = PicoIcons.Outlined.Search,
                    contentDescription = null,
                    tint = CloudCrystalColors.TextTertiary,
                    modifier = Modifier.size(16.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "按文件名、格式（HEIC / MP4 / 3D）搜索...",
                            style = CloudCrystalTypography.bodySmall().copy(fontSize = 13.sp)
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = CloudCrystalTypography.bodyMedium().copy(color = CloudCrystalColors.TextPrimary),
                        cursorBrush = SolidColor(CloudCrystalColors.AccentPrimaryOnGlass),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                SizeFilter.entries.forEach { sf ->
                    val active = sf == sizeFilter
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) CloudCrystalColors.AccentPrimary else CloudCrystalColors.ControlFill)
                            .clickable { onSizeFilterChange(sf) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = sf.label,
                            style = CloudCrystalTypography.badge().copy(
                                fontSize = 11.5.sp,
                                color = if (active) CloudCrystalColors.OnAccentPrimary else CloudCrystalColors.TextSecondary
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (onlySpatial) CloudCrystalColors.AccentPrimarySoft else CloudCrystalColors.ControlFill
                        )
                        .clickable(onClick = onToggleSpatialFilter)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "仅 3D",
                        style = CloudCrystalTypography.badge().copy(
                            fontSize = 11.5.sp,
                            color = if (onlySpatial) CloudCrystalColors.AccentPrimaryOnGlass else CloudCrystalColors.TextSecondary
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineSectionHeader(
    title: String,
    count: Int,
    selectionMode: Boolean,
    allSelected: Boolean,
    onToggleSelectGroup: () -> Unit
) {
    // S12: "今天 · 2" with tertiary numeric count & 16sp SemiBold title
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = CloudCrystalTypography.sectionTitle()
            )
            Text(
                text = "· $count",
                style = CloudCrystalTypography.bodySmall().copy(
                    fontSize = 13.sp,
                    color = CloudCrystalColors.TextTertiary,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        if (selectionMode) {
            Box(
                modifier = Modifier
                    .picoHoverEffect(RoundedCornerShape(999.dp))
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (allSelected) CloudCrystalColors.AccentPrimarySoft else CloudCrystalColors.ControlFill
                    )
                    .clickable(onClick = onToggleSelectGroup)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (allSelected) "取消本组" else "全选本组",
                    style = CloudCrystalTypography.badge().copy(
                        fontSize = 12.sp,
                        color = if (allSelected) CloudCrystalColors.AccentPrimaryOnGlass else CloudCrystalColors.TextSecondary
                    )
                )
            }
        }
    }
}

@Composable
private fun PartialPermissionBanner(onGrantAll: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CloudCrystalColors.AccentAlertSoft)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "当前仅授权「部分照片」，新拍空间照片或录屏可能不会自动显示",
            style = CloudCrystalTypography.bodySmall().copy(
                color = CloudCrystalColors.TextPrimary,
                fontSize = 12.5.sp
            ),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        CloudCrystalActionPill(
            label = "授权全部照片",
            primary = true,
            onClick = onGrantAll
        )
    }
}

@Composable
private fun PermissionRequiredPlaceholder(
    onGrant: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(CloudCrystalColors.CardSurface)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_brand_mint_camera),
                contentDescription = "空间相册+",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Text(text = "授权访问本机空间相册", style = CloudCrystalTypography.sectionTitle())
            Text(
                text = "用于读取 PICO Space Pro 中的照片、视频、3D 空间媒体、全景与录屏，并支持一键分享至飞书、微信与 Meta。",
                style = CloudCrystalTypography.bodySmall()
            )
            Spacer(modifier = Modifier.height(4.dp))
            CloudCrystalActionPill(
                label = "授予媒体访问权限",
                primary = true,
                onClick = onGrant
            )
        }
    }
}

@Composable
private fun EmptyGalleryPlaceholder(
    category: GalleryCategory,
    hasActiveFilter: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = CloudCrystalColors.TextDisabled,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = if (hasActiveFilter) "没有符合筛选条件的媒体" else "「${category.label}」暂无内容",
                style = CloudCrystalTypography.titleMedium().copy(color = CloudCrystalColors.TextTertiary)
            )
            CloudCrystalActionPill(
                label = "重新扫描",
                icon = GalleryVectors.Refresh,
                onClick = onRefresh
            )
        }
    }
}
