package com.yky.pico.gallery.media

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

object TimelineGrouper {

    private const val MB_10 = 10L * 1024L * 1024L
    private const val MB_50 = 50L * 1024L * 1024L

    fun categoryCounts(items: List<MediaItem>): Map<GalleryCategory, Int> {
        return mapOf(
            GalleryCategory.ALL to items.size,
            GalleryCategory.PHOTOS to items.count { it.isPhoto },
            GalleryCategory.VIDEOS to items.count { it.isVideo },
            GalleryCategory.SPATIAL to items.count { it.isSpatial },
            GalleryCategory.PANORAMA to items.count { it.isPanorama },
            GalleryCategory.SCREEN_RECORD to items.count { it.isScreenRecord },
            GalleryCategory.FAVORITES to items.count { it.isFavorite }
        )
    }

    fun filterMedia(
        items: List<MediaItem>,
        category: GalleryCategory,
        filter: MediaFilter
    ): List<MediaItem> {
        val query = filter.searchQuery.trim().lowercase(Locale.getDefault())
        return items.asSequence()
            .filter { item ->
                when (category) {
                    GalleryCategory.ALL -> true
                    GalleryCategory.PHOTOS -> item.isPhoto
                    GalleryCategory.VIDEOS -> item.isVideo
                    GalleryCategory.SPATIAL -> item.isSpatial
                    GalleryCategory.PANORAMA -> item.isPanorama
                    GalleryCategory.SCREEN_RECORD -> item.isScreenRecord
                    GalleryCategory.FAVORITES -> item.isFavorite
                }
            }
            .filter { item ->
                if (query.isEmpty()) {
                    true
                } else {
                    item.displayName.lowercase(Locale.getDefault()).contains(query) ||
                        item.relativePath.lowercase(Locale.getDefault()).contains(query) ||
                        item.formatExtension().lowercase(Locale.getDefault()).contains(query) ||
                        (item.spatialFormat.badgeLabel?.lowercase(Locale.getDefault())?.contains(query) == true)
                }
            }
            .filter { item ->
                when (filter.sizeFilter) {
                    SizeFilter.ALL -> true
                    SizeFilter.UNDER_10MB -> item.sizeBytes < MB_10
                    SizeFilter.BETWEEN_10_AND_50MB -> item.sizeBytes in MB_10..MB_50
                    SizeFilter.OVER_50MB -> item.sizeBytes > MB_50
                }
            }
            .filter { item -> !filter.onlySpatial || item.isSpatial }
            .filter { item -> !filter.onlyHdr || item.isHdr }
            .sortedByDescending { it.dateTakenMs }
            .toList()
    }

    fun groupByTimeline(
        items: List<MediaItem>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TimelineSection> {
        if (items.isEmpty()) return emptyList()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val yesterday = today.minusDays(1)

        val grouped = LinkedHashMap<String, Pair<String, MutableList<MediaItem>>>()
        val sorted = items.sortedByDescending { it.dateTakenMs }

        for (item in sorted) {
            val date = Instant.ofEpochMilli(item.dateTakenMs).atZone(zoneId).toLocalDate()
            val (key, label) = sectionKeyAndTitle(date, today, yesterday)
            val entry = grouped.getOrPut(key) { label to mutableListOf() }
            entry.second.add(item)
        }

        return grouped.map { (key, pair) ->
            TimelineSection(
                id = key,
                title = pair.first,
                items = pair.second
            )
        }
    }

    private fun sectionKeyAndTitle(
        itemDate: LocalDate,
        today: LocalDate,
        yesterday: LocalDate
    ): Pair<String, String> {
        return when {
            itemDate == today -> "today" to "今天"
            itemDate == yesterday -> "yesterday" to "昨天"
            else -> {
                val key = String.format(Locale.US, "%04d-%02d", itemDate.year, itemDate.monthValue)
                val title = "${itemDate.year}年${itemDate.monthValue}月"
                key to title
            }
        }
    }
}
