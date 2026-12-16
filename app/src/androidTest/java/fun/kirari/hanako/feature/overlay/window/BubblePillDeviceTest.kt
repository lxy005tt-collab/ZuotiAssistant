package `fun`.kirari.hanako.feature.overlay.window

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View.MeasureSpec
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BubblePillDeviceTest {
    @Test
    fun renderedControlsStayAlignedAndClickableAsTheBarResizes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val actions = mutableListOf<String>()
            val bar = DualBubbleView(context, 1f, { actions += "settings" }, { actions += "capture" },
                {}, { _, _ -> }, {})
            for (scale in listOf(1f, .6f, .85f)) {
                bar.updateAppearance(scale, .9f)
                val width = bar.desiredWidth * 2
                val height = bar.desiredHeight
                bar.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
                bar.layout(0, 0, width, height)
                val left = bar.getChildAt(0)
                val right = bar.getChildAt(1)
                for (current in listOf(width, bar.desiredWidth, width)) {
                    bar.setExpanded(current == width)
                    bar.setVisualWidth(current)
                    assertEquals(left.y, right.y, 0.5f)
                    assertEquals(left.x, current - right.x - right.width, 0.5f)
                    assertTrue(left.x + left.width < right.x)
                    val pixels = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        bar.draw(Canvas(pixels))
                        for (button in listOf(left, right)) {
                            val x = button.x.toInt() + button.width / 2
                            assertTrue(Color.alpha(pixels.getPixel(x, height / 2)) > 0)
                            assertTrue(button.performClick())
                        }
                    } finally {
                        pixels.recycle()
                    }
                    assertEquals(listOf("settings", "capture"), actions)
                    actions.clear()
                }
                bar.update(busy = true, menuOpen = false)
                assertTrue(!right.isEnabled)
                bar.update(busy = false, menuOpen = false)
                assertTrue(right.isEnabled)
            }
        }
    }
}
