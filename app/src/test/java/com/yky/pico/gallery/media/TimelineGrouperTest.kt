package com.yky.pico.gallery.media

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimelineGrouperTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val nowMs = LocalDateTime.of(2026, 12, 29, 22, 0).atZone(zone).toInstant().toEpochMilli()

    private fun epoch(year: Int, month: Int, day: Int, hour: Int): Long {
        return LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()
    }

    private fun sampleItem(
        id: Long,
        name: String,
        dateMs: Long,
        sizeBytes: Long = 5_000_000L,
        mediaType: MediaType = MediaType.PHOTO,
        spatialFormat: SpatialFormat = SpatialFormat.NONE,
        isScreenRecord: Boolean = false,
        isFavorite: Boolean = false
    ): MediaItem {
        return MediaItem(
            id = id,
            contentUri = Uri.parse("content://media/external/file/$id"),
            displayName = name,
            mimeType = if (mediaType == MediaType.VIDEO) "video/mp4" else "image/heic",
            dateTakenMs = dateMs,
            dateModifiedSec = dateMs / 1000L,
            sizeBytes = sizeBytes,
            width = 3840,
            height = 2160,
            durationMs = if (mediaType == MediaType.VIDEO) 42_000L else 0L,
            mediaType = mediaType,
            spatialFormat = spatialFormat,
            isScreenRecord = isScreenRecord,
            isFavorite = isFavorite
        )
    }

    @Test
    fun groupsItemsIntoTodayYesterdayAndYearMonthSections() {
        val items = listOf(
            sampleItem(1, "today_1.heic", epoch(2026, 12, 29, 20), spatialFormat = SpatialFormat.SPATIAL_PHOTO),
            sampleItem(2, "today_2.mp4", epoch(2026, 12, 29, 10), mediaType = MediaType.VIDEO),
            sampleItem(3, "yesterday.jpg", epoch(2026, 12, 28, 15)),
            sampleItem(4, "dec_early.mp4", epoch(2026, 12, 12, 9), mediaType = MediaType.VIDEO),
            sampleItem(5, "nov_pano.jpg", epoch(2026, 11, 18, 18), spatialFormat = SpatialFormat.PANORAMA_360)
        )

        val sections = TimelineGrouper.groupByTimeline(items, nowMillis = nowMs, zoneId = zone)
        assertEquals(listOf("今天", "昨天", "2026年12月", "2026年11月"), sections.map { it.title })
        assertEquals(2, sections[0].items.size)
        assertEquals(1L, sections[0].items.first().id)
        assertEquals(1, sections[1].items.size)
        assertEquals(1, sections[2].items.size)
        assertEquals(1, sections[3].items.size)
    }

    @Test
    fun computesExactCategoryCountsAndAppliesFilters() {
        val items = listOf(
            sampleItem(1, "spatial_sunset.heic", epoch(2026, 12, 29, 20), sizeBytes = 8_000_000L, spatialFormat = SpatialFormat.SPATIAL_PHOTO, isFavorite = true),
            sampleItem(2, "mvhevc_clip.mp4", epoch(2026, 12, 29, 18), sizeBytes = 42_000_000L, mediaType = MediaType.VIDEO, spatialFormat = SpatialFormat.SPATIAL_VIDEO),
            sampleItem(3, "vr_360_desert.jpg", epoch(2026, 12, 28, 16), sizeBytes = 15_000_000L, spatialFormat = SpatialFormat.PANORAMA_360),
            sampleItem(4, "pico_screen_rec.mp4", epoch(2026, 12, 28, 14), sizeBytes = 68_000_000L, mediaType = MediaType.VIDEO, isScreenRecord = true, isFavorite = true)
        )

        val counts = TimelineGrouper.categoryCounts(items)
        assertEquals(4, counts[GalleryCategory.ALL])
        assertEquals(2, counts[GalleryCategory.PHOTOS])
        assertEquals(2, counts[GalleryCategory.VIDEOS])
        assertEquals(2, counts[GalleryCategory.SPATIAL])
        assertEquals(1, counts[GalleryCategory.PANORAMA])
        assertEquals(1, counts[GalleryCategory.SCREEN_RECORD])
        assertEquals(2, counts[GalleryCategory.FAVORITES])

        val bigFiles = TimelineGrouper.filterMedia(
            items = items,
            category = GalleryCategory.ALL,
            filter = MediaFilter(sizeFilter = SizeFilter.OVER_50MB)
        )
        assertEquals(listOf(4L), bigFiles.map { it.id })

        val searchSpatial = TimelineGrouper.filterMedia(
            items = items,
            category = GalleryCategory.SPATIAL,
            filter = MediaFilter(searchQuery = "mvhevc")
        )
        assertEquals(listOf(2L), searchSpatial.map { it.id })
    }
}
