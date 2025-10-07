package de.lukasneugebauer.nextcloudcookbook.testing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import de.lukasneugebauer.nextcloudcookbook.R
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.io.FileOutputStream

object ScreenshotCapture {
    private val screenshotDir =
        File(System.getProperty("user.dir"), "build/reports/screenshots").apply { mkdirs() }

    fun capture(
        name: String,
        width: Int = 1080,
        height: Int = 1920,
        captureDialog: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.setTheme(R.style.Theme_NextcloudCookbook)
        val themedContext = ContextThemeWrapper(activity, R.style.Theme_NextcloudCookbook)
        activity.setContent {
            CompositionLocalProvider(LocalContext provides themedContext) {
                content()
            }
        }

        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        mainLooper.idle()

        val targetView =
            if (captureDialog) {
                val dialog = ShadowDialog.getLatestDialog() ?: error("No dialog displayed")
                dialog.show()
                mainLooper.idle()
                dialog.window?.decorView ?: error("Dialog decor view missing")
            } else {
                activity.window.decorView
            }

        val (measuredWidth, measuredHeight) =
            measureAndLayout(
                target = targetView,
                width = width,
                height = height,
                matchParent = !captureDialog,
            )

        require(measuredWidth > 0 && measuredHeight > 0) {
            "Unable to capture screenshot for '$name' because measured size was ${measuredWidth}x${measuredHeight}."
        }

        saveBitmap(name, targetView, measuredWidth, measuredHeight)

        if (captureDialog) {
            ShadowDialog.getLatestDialog()?.dismiss()
            ShadowDialog.reset()
        }

        controller.pause().stop().destroy()
    }

    private fun measureAndLayout(
        target: View,
        width: Int,
        height: Int,
        matchParent: Boolean,
    ): Pair<Int, Int> {
        val widthMode = if (matchParent) View.MeasureSpec.EXACTLY else View.MeasureSpec.AT_MOST
        val heightMode = if (matchParent) View.MeasureSpec.EXACTLY else View.MeasureSpec.AT_MOST

        target.measure(
            View.MeasureSpec.makeMeasureSpec(width, widthMode),
            View.MeasureSpec.makeMeasureSpec(height, heightMode),
        )
        val measuredWidth = target.measuredWidth
        val measuredHeight = target.measuredHeight
        target.layout(0, 0, measuredWidth, measuredHeight)
        return measuredWidth to measuredHeight
    }

    private fun saveBitmap(
        name: String,
        view: View,
        width: Int,
        height: Int,
    ) {
        val sanitizedName = name.replace("[^A-Za-z0-9_-]".toRegex(), "_")
        val file = File(screenshotDir, "$sanitizedName.png")
        screenshotDir.mkdirs()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        FileOutputStream(file).use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }
}
