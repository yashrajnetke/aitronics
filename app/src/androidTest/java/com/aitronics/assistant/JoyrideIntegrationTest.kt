package com.aitronics.assistant

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import inc.`fun`.joyride.MainActivity as JoyrideMainActivity
import inc.`fun`.joyride.skydive.SkydiveWindows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JoyrideIntegrationTest {
    @Test
    fun screenControlActivityLaunchesInsideAitronics() {
        ActivityScenario.launch(JoyrideMainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse(activity.isFinishing)
            }
        }
    }

    @Test
    fun screenControlAccessibilityServiceIsRegistered() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getServiceInfo(
            ComponentName(context, SkydiveWindows::class.java),
            PackageManager.GET_META_DATA
        )
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", info.permission)
        assertTrue(info.exported)
    }
}
