package com.yky.pico.gallery

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import com.yky.pico.gallery.window.WindowInstanceArbiter
import com.yky.pico.gallery.window.WindowInstanceArbiter.Role

/**
 * Primary Spatial Launcher Activity integrated with PICO Spatial SDK 6.3.4.
 * Enforces strict single-instance ownership via [WindowInstanceArbiter] alongside
 * `launchMode="singleTask"` in `AndroidManifest.xml`.
 */
@SuppressLint("CustomSplashScreen")
class LaunchActivity : SpatialLaunchActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        if (!WindowInstanceArbiter.claim(this, Role.MAIN)) {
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
        WindowInstanceArbiter.dedupe(this, Role.MAIN)
    }

    override fun onDestroy() {
        WindowInstanceArbiter.release(this, Role.MAIN)
        super.onDestroy()
    }
}
