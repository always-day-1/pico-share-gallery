package com.yky.pico.gallery.media

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class MediaRepository(private val context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val detectionCache = ConcurrentHashMap<String, SpatialDetectionResult>()

    fun observeMediaStoreChanges(): Flow<Unit> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(Unit)
            }
        }
        try {
            contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        } catch (_: SecurityException) {
            // Permission may not yet be granted; flow stays open until canceled
        }
        awaitClose {
            try {
                contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
            }
        }
    }

    suspend fun loadAllMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val favorites = loadLocalFavorites()
        val requirePerItemReadCheck =
            StoragePermissionManager.checkAccessLevel(context) == MediaAccessLevel.PARTIAL_USER_SELECTED
        val images = queryCollection(
            collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.PHOTO,
            localFavorites = favorites,
            requirePerItemReadCheck = requirePerItemReadCheck
        )
        val videos = queryCollection(
            collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.VIDEO,
            localFavorites = favorites,
            requirePerItemReadCheck = requirePerItemReadCheck
        )
        (images + videos).sortedByDescending { it.dateTakenMs }
    }

    private fun queryCollection(
        collectionUri: Uri,
        mediaType: MediaType,
        localFavorites: Set<String>,
        requirePerItemReadCheck: Boolean
    ): List<MediaItem> {
        val results = mutableListOf<MediaItem>()
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            add(MediaStore.MediaColumns.IS_FAVORITE)
            if (mediaType == MediaType.VIDEO) {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

        val cursor = try {
            contentResolver.query(collectionUri, projection, null, null, sortOrder)
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        } ?: return emptyList()

        cursor.use { c ->
            val idIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeIdx = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val dateTakenIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
            val dateModIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val widthIdx = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
            val heightIdx = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
            val pathIdx = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            val favIdx = c.getColumnIndex(MediaStore.MediaColumns.IS_FAVORITE)
            val durationIdx = if (mediaType == MediaType.VIDEO) {
                c.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
            } else {
                -1
            }

            while (c.moveToNext()) {
                val id = c.getLong(idIdx)
                val uri = ContentUris.withAppendedId(collectionUri, id)
                val size = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                if (size <= 0L) continue

                // Guard against Android 15/16 reinstall stale user-selected URIs
                if (requirePerItemReadCheck && !StoragePermissionManager.isUriReadable(contentResolver, uri)) continue

                val displayName = if (nameIdx >= 0) c.getString(nameIdx) ?: "media_$id" else "media_$id"
                val mimeType = if (mimeIdx >= 0) {
                    c.getString(mimeIdx) ?: defaultMime(mediaType)
                } else {
                    defaultMime(mediaType)
                }
                val dateModifiedSec = if (dateModIdx >= 0) c.getLong(dateModIdx) else 0L
                val rawDateTaken = if (dateTakenIdx >= 0) c.getLong(dateTakenIdx) else 0L
                val dateTakenMs = if (rawDateTaken > 0L) rawDateTaken else dateModifiedSec * 1000L
                val width = if (widthIdx >= 0) c.getInt(widthIdx) else 0
                val height = if (heightIdx >= 0) c.getInt(heightIdx) else 0
                val relativePath = if (pathIdx >= 0) c.getString(pathIdx).orEmpty() else ""
                val durationMs = if (durationIdx >= 0) c.getLong(durationIdx) else 0L
                val mediaStoreFav = favIdx >= 0 && c.getInt(favIdx) == 1
                val isFavorite = mediaStoreFav || localFavorites.contains(uri.toString())

                val cacheKey = "$uri:$dateModifiedSec:$size"
                val detection = detectionCache.getOrPut(cacheKey) {
                    val stream = try {
                        contentResolver.openInputStream(uri)
                    } catch (_: Exception) {
                        null
                    }
                    SpatialMediaDetector.detect(
                        inputStream = stream,
                        displayName = displayName,
                        relativePath = relativePath,
                        mimeType = mimeType,
                        mediaType = mediaType
                    )
                }

                results.add(
                    MediaItem(
                        id = id,
                        contentUri = uri,
                        displayName = displayName,
                        mimeType = mimeType,
                        dateTakenMs = dateTakenMs,
                        dateModifiedSec = dateModifiedSec,
                        sizeBytes = size,
                        width = width,
                        height = height,
                        durationMs = durationMs,
                        relativePath = relativePath,
                        mediaType = mediaType,
                        spatialFormat = detection.spatialFormat,
                        isHdr = detection.isHdr,
                        isScreenRecord = detection.isScreenRecord,
                        isScreenshot = detection.isScreenshot,
                        isFavorite = isFavorite,
                        diagnosticTags = detection.diagnosticTags
                    )
                )
            }
        }
        return results
    }

    suspend fun toggleFavorites(items: List<MediaItem>, targetFavorite: Boolean) =
        withContext(Dispatchers.IO) {
            val current = loadLocalFavorites().toMutableSet()
            for (item in items) {
                val key = item.contentUri.toString()
                if (targetFavorite) current.add(key) else current.remove(key)
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_FAVORITE, if (targetFavorite) 1 else 0)
                    }
                    contentResolver.update(item.contentUri, values, null, null)
                } catch (_: Exception) {
                    // Local favorite mirror still persists seamlessly on scoped storage
                }
            }
            prefs.edit().putStringSet(KEY_FAVORITES, current).apply()
        }

    fun createDeleteRequest(items: List<MediaItem>): PendingIntent? {
        if (items.isEmpty()) return null
        return try {
            MediaStore.createDeleteRequest(contentResolver, items.map { it.contentUri })
        } catch (_: Exception) {
            null
        }
    }

    private fun loadLocalFavorites(): Set<String> {
        return prefs.getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet()
    }

    private fun defaultMime(mediaType: MediaType): String =
        if (mediaType == MediaType.VIDEO) "video/mp4" else "image/jpeg"

    companion object {
        private const val PREFS_NAME = "pico_gallery_favorites"
        private const val KEY_FAVORITES = "favorite_uris"
    }
}
