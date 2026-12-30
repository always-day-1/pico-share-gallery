package com.yky.pico.gallery.share

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

enum class PinnedChannelId {
    FEISHU,
    LARK,
    WECHAT,
    WHATSAPP,
    INSTAGRAM,
    INSTAGRAM_STORY,
    MESSENGER,
    FACEBOOK,
    THREADS,
    META_HORIZON,
    META_AI
}

data class PinnedChannelSpec(
    val id: PinnedChannelId,
    val displayName: String,
    val shortBadge: String,
    val primaryPackage: String,
    val fallbackPackages: List<String> = emptyList(),
    val brandColorHex: Long,
    val accentColorHex: Long = brandColorHex,
    val customAction: String? = null,
    val singleItemOnly: Boolean = false,
    val supportsSpatialNative: Boolean = false,
    val groupLabel: String
)

data class ResolvedPinnedChannel(
    val spec: PinnedChannelSpec,
    val installedPackage: String?,
    val appIcon: Drawable? = null
) {
    val isInstalled: Boolean get() = installedPackage != null
}

data class DynamicShareApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable? = null
)

object ShareChannelCatalog {

    const val PKG_FEISHU = "com.ss.android.lark"
    const val PKG_LARK = "com.larksuite.suite"
    const val PKG_WECHAT = "com.tencent.mm"
    const val PKG_WHATSAPP = "com.whatsapp"
    const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    const val PKG_INSTAGRAM = "com.instagram.android"
    const val PKG_MESSENGER = "com.facebook.orca"
    const val PKG_FACEBOOK = "com.facebook.katana"
    const val PKG_THREADS = "com.instagram.barcelona"
    const val PKG_META_HORIZON = "com.oculus.twilight"
    const val PKG_META_AI = "com.facebook.stella"
    const val PKG_LOCALSEND = "org.localsend.localsend_app"

    const val ACTION_INSTAGRAM_STORY = "com.instagram.share.ADD_TO_STORY"

    val PINNED_CHANNELS: List<PinnedChannelSpec> = listOf(
        PinnedChannelSpec(
            id = PinnedChannelId.FEISHU,
            displayName = "飞书",
            shortBadge = "飞",
            primaryPackage = PKG_FEISHU,
            brandColorHex = 0xFF00D6B9,
            accentColorHex = 0xFF3370FF,
            groupLabel = "办公"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.LARK,
            displayName = "Lark",
            shortBadge = "Lk",
            primaryPackage = PKG_LARK,
            brandColorHex = 0xFF3370FF,
            accentColorHex = 0xFF00D6B9,
            groupLabel = "办公"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.WECHAT,
            displayName = "微信",
            shortBadge = "微",
            primaryPackage = PKG_WECHAT,
            brandColorHex = 0xFF07C160,
            accentColorHex = 0xFF28D17C,
            groupLabel = "社交"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.WHATSAPP,
            displayName = "WhatsApp",
            shortBadge = "WA",
            primaryPackage = PKG_WHATSAPP,
            fallbackPackages = listOf(PKG_WHATSAPP_BUSINESS),
            brandColorHex = 0xFF25D366,
            accentColorHex = 0xFF128C7E,
            groupLabel = "Meta"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.INSTAGRAM,
            displayName = "Instagram",
            shortBadge = "IG",
            primaryPackage = PKG_INSTAGRAM,
            brandColorHex = 0xFFE1306C,
            accentColorHex = 0xFFF77737,
            groupLabel = "Meta"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.INSTAGRAM_STORY,
            displayName = "IG Story",
            shortBadge = "St",
            primaryPackage = PKG_INSTAGRAM,
            brandColorHex = 0xFFFD5949,
            accentColorHex = 0xFFD6249F,
            customAction = ACTION_INSTAGRAM_STORY,
            singleItemOnly = true,
            groupLabel = "Meta"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.MESSENGER,
            displayName = "Messenger",
            shortBadge = "Ms",
            primaryPackage = PKG_MESSENGER,
            brandColorHex = 0xFF0084FF,
            accentColorHex = 0xFFA033FF,
            groupLabel = "Meta"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.FACEBOOK,
            displayName = "Facebook",
            shortBadge = "fb",
            primaryPackage = PKG_FACEBOOK,
            brandColorHex = 0xFF1877F2,
            accentColorHex = 0xFF429BFF,
            groupLabel = "Meta"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.THREADS,
            displayName = "Threads",
            shortBadge = "@",
            primaryPackage = PKG_THREADS,
            brandColorHex = 0xFF262A34,
            accentColorHex = 0xFF555E70,
            groupLabel = "Meta"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.META_HORIZON,
            displayName = "Meta Horizon",
            shortBadge = "HZ",
            primaryPackage = PKG_META_HORIZON,
            brandColorHex = 0xFF0064E0,
            accentColorHex = 0xFF38A1FF,
            supportsSpatialNative = true,
            groupLabel = "Meta"
        ),
        PinnedChannelSpec(
            id = PinnedChannelId.META_AI,
            displayName = "Meta AI",
            shortBadge = "AI",
            primaryPackage = PKG_META_AI,
            brandColorHex = 0xFF0082FB,
            accentColorHex = 0xFF8C45FF,
            groupLabel = "Meta"
        )
    )

    val PINNED_PACKAGE_SET: Set<String> = PINNED_CHANNELS.flatMap {
        listOf(it.primaryPackage) + it.fallbackPackages
    }.toSet()

    fun resolvePinnedChannels(packageManager: PackageManager): List<ResolvedPinnedChannel> {
        return PINNED_CHANNELS.map { spec ->
            val candidates = listOf(spec.primaryPackage) + spec.fallbackPackages
            var matchedPkg: String? = null
            var icon: Drawable? = null
            for (pkg in candidates) {
                if (isPackageInstalled(packageManager, pkg)) {
                    matchedPkg = pkg
                    icon = try {
                        packageManager.getApplicationIcon(pkg)
                    } catch (_: Throwable) {
                        null
                    }
                    break
                }
            }
            ResolvedPinnedChannel(
                spec = spec,
                installedPackage = matchedPkg,
                appIcon = icon
            )
        }
    }

    fun isPackageInstalled(packageManager: PackageManager, packageName: String): Boolean {
        return try {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun queryDynamicShareApps(
        packageManager: PackageManager,
        mimeType: String,
        isMultiple: Boolean,
        selfPackageName: String,
        excludePackages: Set<String> = PINNED_PACKAGE_SET
    ): List<DynamicShareApp> {
        val probe = Intent(if (isMultiple) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
            type = mimeType
        }
        val resolved = try {
            packageManager.queryIntentActivities(
                probe,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } catch (_: Throwable) {
            emptyList()
        }

        val seenPackages = LinkedHashSet<String>()
        val result = mutableListOf<DynamicShareApp>()

        for (info in resolved) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == selfPackageName || pkg in excludePackages) continue
            if (!seenPackages.add(pkg)) continue

            val label = try {
                info.loadLabel(packageManager)?.toString()?.takeIf { it.isNotBlank() }
                    ?: activityInfo.applicationInfo?.loadLabel(packageManager)?.toString()
                    ?: pkg
            } catch (_: Throwable) {
                pkg
            }

            val icon = try {
                info.loadIcon(packageManager)
            } catch (_: Throwable) {
                null
            }

            result.add(
                DynamicShareApp(
                    packageName = pkg,
                    activityName = activityInfo.name,
                    label = label,
                    icon = icon
                )
            )
        }
        return result.sortedBy { it.label.lowercase() }
    }
}
