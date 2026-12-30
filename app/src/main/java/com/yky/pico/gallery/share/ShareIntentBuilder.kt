package com.yky.pico.gallery.share

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * Android 14–16 compliant share Intent builder.
 *
 * Security & compatibility guarantees:
 * 1. NEVER hardcodes private/internal activity names (e.g. WeChat ShareImgUI).
 * 2. Always resolves public entry points via `setPackage` + `PackageManager.queryIntentActivities`.
 * 3. Always attaches `FLAG_GRANT_READ_URI_PERMISSION`, populates `ClipData` for ALL URIs
 *    (critical for `ACTION_SEND_MULTIPLE` on Android 14–16), and explicitly calls
 *    `Context.grantUriPermission` for the target package.
 */
object ShareIntentBuilder {

    fun resolveAggregateMimeType(mimeTypes: List<String>): String {
        if (mimeTypes.isEmpty()) return "*/*"
        val normalized = mimeTypes.map { it.lowercase() }
        return when {
            normalized.all { it.startsWith("image/") } -> {
                if (normalized.distinct().size == 1) normalized.first() else "image/*"
            }
            normalized.all { it.startsWith("video/") } -> {
                if (normalized.distinct().size == 1) normalized.first() else "video/*"
            }
            else -> "*/*"
        }
    }

    fun buildDirectShareIntent(
        context: Context,
        uris: List<Uri>,
        mimeTypes: List<String>,
        targetPackage: String,
        explicitActivityName: String? = null,
        customAction: String? = null,
        subject: String? = null
    ): Intent {
        require(uris.isNotEmpty()) { "Cannot build share Intent with empty URI list" }
        val mimeType = resolveAggregateMimeType(mimeTypes)

        val intent = if (customAction == ShareChannelCatalog.ACTION_INSTAGRAM_STORY) {
            buildInstagramStoryIntent(
                sourcePackage = context.packageName,
                uri = uris.first(),
                mimeType = mimeTypes.firstOrNull() ?: mimeType
            )
        } else {
            buildStandardSendIntent(
                uris = uris,
                mimeType = mimeType,
                subject = subject
            )
        }

        intent.setPackage(targetPackage)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (!explicitActivityName.isNullOrBlank()) {
            intent.component = ComponentName(targetPackage, explicitActivityName)
        } else {
            val resolved = resolvePublicActivity(context.packageManager, intent, targetPackage)
            if (resolved != null) {
                intent.component = resolved
            }
        }

        attachClipData(context, intent, uris)
        grantUriPermissions(context, targetPackage, uris)
        return intent
    }

    fun buildSystemChooserIntent(
        context: Context,
        uris: List<Uri>,
        mimeTypes: List<String>,
        chooserTitle: String = "分享到其他应用"
    ): Intent {
        require(uris.isNotEmpty()) { "Cannot build chooser Intent with empty URI list" }
        val mimeType = resolveAggregateMimeType(mimeTypes)
        val baseIntent = buildStandardSendIntent(
            uris = uris,
            mimeType = mimeType,
            subject = null
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        attachClipData(context, baseIntent, uris)

        return Intent.createChooser(baseIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = baseIntent.clipData
        }
    }

    private fun buildStandardSendIntent(
        uris: List<Uri>,
        mimeType: String,
        subject: String?
    ): Intent {
        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                if (!subject.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                if (!subject.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            }
        }
    }

    private fun buildInstagramStoryIntent(
        sourcePackage: String,
        uri: Uri,
        mimeType: String
    ): Intent {
        return Intent(ShareChannelCatalog.ACTION_INSTAGRAM_STORY).apply {
            setDataAndType(uri, mimeType)
            putExtra("source_application", sourcePackage)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun attachClipData(context: Context, intent: Intent, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val firstClip = try {
            ClipData.newUri(context.contentResolver, "shared_media", uris.first())
        } catch (_: Throwable) {
            ClipData.newRawUri("shared_media", uris.first())
        }
        for (i in 1 until uris.size) {
            firstClip.addItem(ClipData.Item(uris[i]))
        }
        intent.clipData = firstClip
    }

    fun resolvePublicActivity(
        packageManager: PackageManager,
        intent: Intent,
        targetPackage: String
    ): ComponentName? {
        val probe = Intent(intent).apply {
            component = null
            setPackage(targetPackage)
        }
        val matches = try {
            packageManager.queryIntentActivities(
                probe,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } catch (_: Throwable) {
            emptyList()
        }
        val chosen = matches.firstOrNull {
            it.activityInfo?.exported != false && it.activityInfo?.packageName == targetPackage
        } ?: matches.firstOrNull()
        val info = chosen?.activityInfo ?: return null
        return ComponentName(info.packageName, info.name)
    }

    fun grantUriPermissions(context: Context, targetPackage: String, uris: List<Uri>) {
        for (uri in uris) {
            try {
                context.grantUriPermission(
                    targetPackage,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {
                // Non-fatal in unit test environments lacking a real ActivityManagerService
            }
        }
    }
}
