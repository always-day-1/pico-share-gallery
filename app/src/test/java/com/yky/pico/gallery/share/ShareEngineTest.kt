package com.yky.pico.gallery.share

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.yky.pico.gallery.export.ShareMode
import com.yky.pico.gallery.export.VideoExportPreset
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.MediaType
import com.yky.pico.gallery.media.SpatialFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareEngineTest {

    private fun registerShareApp(
        pkg: String,
        activityName: String,
        label: String,
        action: String = Intent.ACTION_SEND,
        mimeType: String = "image/*"
    ) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val shadowPm = Shadows.shadowOf(context.packageManager)

        val appInfo = ApplicationInfo().apply {
            packageName = pkg
            nonLocalizedLabel = label
        }
        val actInfo = ActivityInfo().apply {
            packageName = pkg
            name = activityName
            exported = true
            nonLocalizedLabel = label
            applicationInfo = appInfo
        }
        val pkgInfo = PackageInfo().apply {
            packageName = pkg
            applicationInfo = appInfo
            activities = arrayOf(actInfo)
        }
        shadowPm.installPackage(pkgInfo)

        val resolveInfo = ResolveInfo().apply {
            activityInfo = actInfo
            nonLocalizedLabel = label
        }
        @Suppress("DEPRECATION")
        shadowPm.addResolveInfoForIntent(Intent(action).apply { type = mimeType }, resolveInfo)
        @Suppress("DEPRECATION")
        shadowPm.addResolveInfoForIntent(
            Intent(action).apply {
                type = mimeType
                setPackage(pkg)
            },
            resolveInfo
        )
    }

    @Test
    fun catalogContainsAllRequiredFeishuWeChatAndMetaTargets() {
        val pkgs = ShareChannelCatalog.PINNED_CHANNELS.map { it.primaryPackage }.toSet()
        assertTrue(ShareChannelCatalog.PKG_FEISHU in pkgs)
        assertTrue(ShareChannelCatalog.PKG_LARK in pkgs)
        assertTrue(ShareChannelCatalog.PKG_WECHAT in pkgs)
        assertTrue(ShareChannelCatalog.PKG_WHATSAPP in pkgs)
        assertTrue(ShareChannelCatalog.PKG_INSTAGRAM in pkgs)
        assertTrue(ShareChannelCatalog.PKG_MESSENGER in pkgs)
        assertTrue(ShareChannelCatalog.PKG_FACEBOOK in pkgs)
        assertTrue(ShareChannelCatalog.PKG_THREADS in pkgs)
        assertTrue(ShareChannelCatalog.PKG_META_HORIZON in pkgs)
        assertTrue(ShareChannelCatalog.PKG_META_AI in pkgs)

        val storySpec = ShareChannelCatalog.PINNED_CHANNELS.first { it.id == PinnedChannelId.INSTAGRAM_STORY }
        assertEquals(ShareChannelCatalog.ACTION_INSTAGRAM_STORY, storySpec.customAction)
        assertTrue(storySpec.singleItemOnly)
    }

    @Test
    fun buildsMultiUriShareIntentWithClipDataGrantFlagsAndNoHardcodedWeChatActivity() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        registerShareApp(
            pkg = ShareChannelCatalog.PKG_WECHAT,
            activityName = "com.tencent.mm.public.ShareEntryActivity",
            label = "微信",
            action = Intent.ACTION_SEND_MULTIPLE,
            mimeType = "image/*"
        )

        val uris = listOf(
            Uri.parse("content://com.yky.pico.gallery.fileprovider/shared_exports/a.jpg"),
            Uri.parse("content://com.yky.pico.gallery.fileprovider/shared_exports/b.jpg"),
            Uri.parse("content://com.yky.pico.gallery.fileprovider/shared_exports/c.jpg")
        )

        val intent = ShareIntentBuilder.buildDirectShareIntent(
            context = context,
            uris = uris,
            mimeTypes = listOf("image/jpeg", "image/png", "image/jpeg"),
            targetPackage = ShareChannelCatalog.PKG_WECHAT
        )

        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("image/*", intent.type)
        assertEquals(ShareChannelCatalog.PKG_WECHAT, intent.`package`)
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNotNull(intent.clipData)
        assertEquals(3, intent.clipData!!.itemCount)
        assertEquals(uris[0], intent.clipData!!.getItemAt(0).uri)
        assertEquals(uris[2], intent.clipData!!.getItemAt(2).uri)
        assertFalse(intent.component?.className?.contains("ShareImgUI") == true)
    }

    @Test
    fun buildsInstagramStoryAndSystemChooserIntentsProperly() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val uri = Uri.parse("content://com.yky.pico.gallery.fileprovider/shared_exports/story.jpg")

        val storyIntent = ShareIntentBuilder.buildDirectShareIntent(
            context = context,
            uris = listOf(uri),
            mimeTypes = listOf("image/jpeg"),
            targetPackage = ShareChannelCatalog.PKG_INSTAGRAM,
            customAction = ShareChannelCatalog.ACTION_INSTAGRAM_STORY
        )
        assertEquals(ShareChannelCatalog.ACTION_INSTAGRAM_STORY, storyIntent.action)
        assertEquals(uri, storyIntent.data)
        assertEquals("image/jpeg", storyIntent.type)
        assertEquals(context.packageName, storyIntent.getStringExtra("source_application"))
        assertTrue((storyIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        val chooser = ShareIntentBuilder.buildSystemChooserIntent(
            context = context,
            uris = listOf(uri),
            mimeTypes = listOf("image/jpeg")
        )
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertTrue((chooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNotNull(chooser.clipData)
    }

    @Test
    fun dynamicDiscoveryDeduplicatesPinnedAppsAndSelf() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        registerShareApp(ShareChannelCatalog.PKG_FEISHU, "com.ss.android.lark.ShareAct", "飞书")
        registerShareApp("org.telegram.messenger", "org.telegram.ui.ShareAct", "Telegram")
        registerShareApp("com.slack.app", "com.slack.ShareAct", "Slack")
        registerShareApp(context.packageName, "${context.packageName}.SelfAct", "空间相册+")

        val dynamic = ShareChannelCatalog.queryDynamicShareApps(
            packageManager = context.packageManager,
            mimeType = "image/*",
            isMultiple = false,
            selfPackageName = context.packageName
        )

        val foundPkgs = dynamic.map { it.packageName }
        assertTrue("org.telegram.messenger" in foundPkgs)
        assertTrue("com.slack.app" in foundPkgs)
        assertFalse(ShareChannelCatalog.PKG_FEISHU in foundPkgs)
        assertFalse(context.packageName in foundPkgs)
    }

    @Test
    fun preflightGuardrailsCatchWeChatCountAndOversizedVideo() {
        val wechatSpec = ShareChannelCatalog.PINNED_CHANNELS.first { it.id == PinnedChannelId.WECHAT }
        val installedWeChat = ResolvedPinnedChannel(wechatSpec, ShareChannelCatalog.PKG_WECHAT)

        val tenPhotos = (1L..10L).map { idx ->
            MediaItem(
                id = idx,
                contentUri = Uri.parse("content://media/external/images/$idx"),
                displayName = "p_$idx.jpg",
                mimeType = "image/jpeg",
                dateTakenMs = 1000L * idx,
                dateModifiedSec = idx,
                sizeBytes = 2_000_000L,
                width = 1920,
                height = 1080,
                mediaType = MediaType.PHOTO
            )
        }
        val countGuard = SharePreflightAnalyzer.analyzeForPinnedChannel(
            channel = installedWeChat,
            items = tenPhotos,
            mode = ShareMode.COMPATIBLE_2D,
            videoPreset = VideoExportPreset.WECHAT_25MB
        )
        assertTrue(countGuard is ShareGuardrail.WeChatImageCountExceeded)

        val bigVideo = listOf(
            MediaItem(
                id = 99L,
                contentUri = Uri.parse("content://media/external/video/99"),
                displayName = "big_hdr_spatial.mp4",
                mimeType = "video/mp4",
                dateTakenMs = 99_000L,
                dateModifiedSec = 99L,
                sizeBytes = 68L * 1024L * 1024L,
                width = 3840,
                height = 2160,
                durationMs = 35_000L,
                mediaType = MediaType.VIDEO,
                spatialFormat = SpatialFormat.SPATIAL_VIDEO,
                isHdr = true
            )
        )
        val originalGuard = SharePreflightAnalyzer.analyzeForPinnedChannel(
            channel = installedWeChat,
            items = bigVideo,
            mode = ShareMode.ORIGINAL,
            videoPreset = VideoExportPreset.HD_1080P
        )
        assertTrue(originalGuard is ShareGuardrail.WeChatVideoSizeExceeded)

        val compressedClear = SharePreflightAnalyzer.analyzeForPinnedChannel(
            channel = installedWeChat,
            items = bigVideo,
            mode = ShareMode.COMPATIBLE_2D,
            videoPreset = VideoExportPreset.WECHAT_25MB
        )
        assertEquals(ShareGuardrail.Clear, compressedClear)
    }
}
