package org.allpick.autoclicker

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.Button
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AllpickApp::class)
class MainActivityRuntimeTest {

    @Test
    fun manifestContainsValidAdMobApplicationId() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        val appInfo = ctx.packageManager.getApplicationInfo(
            ctx.packageName,
            PackageManager.GET_META_DATA
        )
        val appId = appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")
        assertNotNull("APPLICATION_ID metadata must not be null", appId)
        assertTrue(
            "APPLICATION_ID must start with ca-app-pub-, got: '$appId'",
            appId!!.startsWith("ca-app-pub-")
        )
        assertTrue(
            "BuildConfig.ADMOB_BANNER_ID must start with ca-app-pub-",
            BuildConfig.ADMOB_BANNER_ID.startsWith("ca-app-pub-")
        )
        assertTrue(
            "BuildConfig.ADMOB_INTERSTITIAL_ID must start with ca-app-pub-",
            BuildConfig.ADMOB_INTERSTITIAL_ID.startsWith("ca-app-pub-")
        )
    }

    @Test
    fun mainActivityLaunchesAndHandlesAllFiveTargetButtonsWithoutCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        val activity = controller.get()

        val btnCount5 = activity.findViewById<Button>(R.id.btnCount5)
        val btnSave = activity.findViewById<Button>(R.id.btnSaveSettings)
        val btnTest = activity.findViewById<Button>(R.id.btnTestTarget)

        assertNotNull(btnCount5)
        assertNotNull(btnSave)
        assertNotNull(btnTest)

        btnCount5.performClick()
        btnSave.performClick()
        btnTest.performClick()
        btnTest.performClick()
        btnTest.performClick()

        assertTrue(btnTest.text.toString().contains("3회"))

        controller.pause().stop().destroy()
    }

    @Test
    fun clickPrefsClampsToMaxFiveTargetsAndMinimumDelay() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        val input = (1..7).map { i ->
            TargetPoint(id = i, x = 100 * i, y = 200 * i, delayMs = 5L, holdMs = 5L)
        }
        ClickPrefs.saveTargets(ctx, input)
        val loaded = ClickPrefs.loadTargets(ctx)

        assertEquals(ClickPrefs.MAX_TARGETS, loaded.size)
        assertEquals(ClickPrefs.MIN_INTERVAL_MS, loaded.first().delayMs)
        assertEquals(ClickPrefs.MIN_HOLD_MS, loaded.first().holdMs)
    }

    @Test
    fun targetBubbleViewDrawsAllFiveIndexesCleanly() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (i in 1..5) {
            val view = TargetBubbleView(ctx, i)
            view.layout(0, 0, 120, 120)
            view.isFiring = (i % 2 == 0)
            view.isPassThrough = (i == 5)
            view.draw(canvas)
        }
    }
}
