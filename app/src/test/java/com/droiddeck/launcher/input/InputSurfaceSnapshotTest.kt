package com.droiddeck.launcher.input

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import com.droiddeck.launcher.ui.InputSurfaceView
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the on-screen controls with the real view code (Robolectric NATIVE) and writes PNGs,
 * so layout reviews compare the shipped drawing instead of an external mock-up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InputSurfaceSnapshotTest {
    private val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    private val activity = controller.get()

    @After fun close() {
        controller.pause().stop().destroy()
    }

    private fun snapshot(name: String, elements: List<InputSurfaceElement>) {
        val view = InputSurfaceView(activity, null, elements)
        activity.setContentView(view)
        val width = 1600
        val height = 900
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(24, 28, 38))
        view.draw(canvas)
        val dir = File("build/snapshots").apply { mkdirs() }
        val out = File(dir, "$name.png")
        FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SNAPSHOT ${out.absolutePath}")
    }

    @Test fun deckGamepad() = snapshot("deck-gamepad",
        InputStockLayouts.layouts().first { it.id == DeckPanel.GAMEPAD.layout }.elements)

    @Test fun deckGripsAndTrackpads() = snapshot("deck-grips-trackpads", InputStockLayouts.layouts()[0].elements)

    @Test fun deckTrackpadKeyboard() = snapshot("deck-trackpad", InputStockLayouts.layouts()[1].elements)

    @Test fun mainScreenDefaults() = snapshot("main-screen", InputSurfaceLayout.defaults())
}
