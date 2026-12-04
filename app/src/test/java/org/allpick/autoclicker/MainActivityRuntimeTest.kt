package org.allpick.autoclicker

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun mainActivityLaunchesPerButtonControlsAndNoButtonClipsAtLargeFontScale() {
        RuntimeEnvironment.setFontScale(1.3f)
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        val activity = controller.get()

        val btnOpenAppDetails = activity.findViewById<Button>(R.id.btnOpenAppDetails)
        val btnCount5 = activity.findViewById<Button>(R.id.btnCount5)
        val perButtonContainer = activity.findViewById<LinearLayout>(R.id.perButtonContainer)
        val btnSavePerButtons = activity.findViewById<Button>(R.id.btnSavePerButtons)
        val btnApplyAll = activity.findViewById<Button>(R.id.btnApplyAllTargets)
        val btnTest = activity.findViewById<Button>(R.id.btnTestTarget)

        assertNotNull(btnOpenAppDetails)
        assertNotNull(btnCount5)
        assertNotNull(perButtonContainer)
        assertNotNull(btnSavePerButtons)
        assertNotNull(btnApplyAll)
        assertNotNull(btnTest)

        // Switch to 5 targets and verify 5 individual config rows appear
        btnCount5.performClick()
        assertEquals("Selecting 5 targets must render 5 individual config rows", 5, perButtonContainer.childCount)
        btnSavePerButtons.performClick()

        // Measure & layout at 360dp width (720px @ xhdpi) with 1.3x font scale
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val widthSpec = View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        root.measure(widthSpec, heightSpec)
        root.layout(0, 0, 720, 2400)

        val allButtons = mutableListOf<Button>()
        collectButtons(root, allButtons)
        assertTrue("Expected at least 11 buttons in MainActivity", allButtons.size >= 11)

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

        // Verify prominent disclosure dialog opens cleanly without crashing
        activity.showAccessibilityProminentDisclosure()

        btnTest.performClick()
        btnTest.performClick()
        btnTest.performClick()
        assertTrue(btnTest.text.toString().contains("누적 3회"))

        controller.pause().stop().destroy()
    }

    @Test
    fun clickPrefsPersistsPerButtonRepeatDelayHoldAndEnabledState() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        val input = (1..7).map { i ->
            TargetPoint(
                id = i,
                x = 100 * i,
                y = 200 * i,
                delayMs = if (i == 1) 5L else 100L * i,
                holdMs = if (i == 1) 5L else 40L + i * 10L,
                repeatCount = if (i == 2) 99 else i,
                enabled = (i != 3)
            )
        }
        ClickPrefs.saveTargets(ctx, input)
        val loaded = ClickPrefs.loadTargets(ctx)

        assertEquals(ClickPrefs.MAX_TARGETS, loaded.size)
        assertEquals(ClickPrefs.MIN_INTERVAL_MS, loaded[0].delayMs)
        assertEquals(ClickPrefs.MIN_HOLD_MS, loaded[0].holdMs)
        assertEquals(ClickPrefs.MAX_REPEAT, loaded[1].repeatCount)
        assertFalse(loaded[2].enabled)
        assertEquals(400L, loaded[3].delayMs)
        assertEquals(5, loaded[4].repeatCount)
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
