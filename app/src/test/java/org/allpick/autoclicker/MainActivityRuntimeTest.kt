package org.allpick.autoclicker

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AllpickApp::class, qualifiers = "w360dp-h800dp-xhdpi")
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
    fun mainActivityLaunchesAndNoButtonClipsTextEvenAtLargeFontScale() {
        RuntimeEnvironment.setFontScale(1.3f)
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        val activity = controller.get()

        val btnOpenAppDetails = activity.findViewById<Button>(R.id.btnOpenAppDetails)
        val btnCount5 = activity.findViewById<Button>(R.id.btnCount5)
        val btnToggle = activity.findViewById<Button>(R.id.btnToggleOverlay)
        val btnSave = activity.findViewById<Button>(R.id.btnSaveSettings)
        val btnTest = activity.findViewById<Button>(R.id.btnTestTarget)

        assertNotNull("Restricted-settings shortcut button must exist", btnOpenAppDetails)
        assertNotNull(btnCount5)
        assertNotNull(btnToggle)
        assertNotNull(btnSave)
        assertNotNull(btnTest)

        // Force full measure & layout at 360dp width (720px @ xhdpi) with 1.3x font scale
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val widthSpec = View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY)
        root.measure(widthSpec, heightSpec)
        root.layout(0, 0, 720, 1600)

        val allButtons = mutableListOf<Button>()
        collectButtons(root, allButtons)
        assertTrue("Expected at least 9 buttons in MainActivity", allButtons.size >= 9)

        for (btn in allButtons) {
            assertEquals(
                "Button '${btn.text}' must use WRAP_CONTENT height to prevent vertical text clipping",
                ViewGroup.LayoutParams.WRAP_CONTENT,
                btn.layoutParams.height
            )
            val textLayout = btn.layout
            if (textLayout != null) {
                val neededHeight = textLayout.height + btn.totalPaddingTop + btn.totalPaddingBottom
                assertTrue(
                    "Button '${btn.text}' clipped vertically! measuredHeight=${btn.measuredHeight} < neededHeight=$neededHeight",
                    btn.measuredHeight >= neededHeight
                )
            }
        }

        btnCount5.performClick()
        btnSave.performClick()
        btnTest.performClick()
        btnTest.performClick()
        btnTest.performClick()

        assertTrue(btnTest.text.toString().contains("누적 3회"))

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

    private fun collectButtons(parent: ViewGroup, out: MutableList<Button>) {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child is Button) {
                out.add(child)
            } else if (child is ViewGroup) {
                collectButtons(child, out)
            }
        }
    }
}
