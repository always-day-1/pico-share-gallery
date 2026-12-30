package com.yky.pico.gallery

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import com.pico.spatial.ui.platform.stub.SpatialStubActivity
import com.yky.pico.gallery.quickshot.QuickShotCoordinator
import com.yky.pico.gallery.window.WindowInstanceArbiter
import com.yky.pico.gallery.window.WindowInstanceArbiter.Role

/**
 * Dedicated PICO Spatial SDK 6.3.4 second window host Activity for the compact 3-button
 * Mint QuickShot Capsule (`QuickShotCapsule`, 246×64dp pill bottom-aligned inside PICO OS's
 * 320×180dp minimum window, isolated taskAffinity, anchored +10dp right of the main gallery).
 *
 * Persistence invariant:
 * - Only clears `capsulePinnedEnabled` when the legitimate owner instance is explicitly
 *   closed (`ownsCapsuleSlot && isFinishing && !isChangingConfigurations`).
 * - System sleep, process reclaim, configuration changes, or duplicate-instance rejection
 *   keep `capsulePinnedEnabled = true` so the capsule auto-restores on next gallery resume.
 */
@SuppressLint("CustomSplashScreen")
class QuickShotCapsuleActivity : SpatialStubActivity() {

    private var ownsCapsuleSlot: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        ownsCapsuleSlot = WindowInstanceArbiter.claim(this, Role.CAPSULE)
        if (!ownsCapsuleSlot) {
            finish()
        }
        super.onCreate(savedInstanceState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (ownsCapsuleSlot) {
            WindowInstanceArbiter.dedupe(this, Role.CAPSULE)
        }
    }

    override fun onDestroy() {
        if (ownsCapsuleSlot && isFinishing && !isChangingConfigurations) {
            QuickShotCoordinator.getInstance(applicationContext).setCapsulePinnedEnabled(false)
        }
        WindowInstanceArbiter.release(this, Role.CAPSULE)
        super.onDestroy()
    }
}
