package com.yky.pico.gallery.media

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat

enum class MediaAccessLevel {
    FULL,
    PARTIAL_USER_SELECTED,
    DENIED
}

object StoragePermissionManager {

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
        } else {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        }
    }

    fun checkAccessLevel(context: Context): MediaAccessLevel {
        val hasImages = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_IMAGES
        ) == PackageManager.PERMISSION_GRANTED
        val hasVideos = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VIDEO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasImages && hasVideos) {
            return MediaAccessLevel.FULL
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasSelected = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
            if (hasSelected || hasImages || hasVideos) {
                return MediaAccessLevel.PARTIAL_USER_SELECTED
            }
        } else if (hasImages || hasVideos) {
            return MediaAccessLevel.PARTIAL_USER_SELECTED
        }

        return MediaAccessLevel.DENIED
    }

    /**
     * Guards against Android 15/16 reinstall stale user-selected URIs where MediaStore
     * still lists an entry whose grant has been revoked.
     */
    fun isUriReadable(contentResolver: ContentResolver, uri: Uri): Boolean {
        return try {
            contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
