package app.treeviewer

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class IconRenderTest {
    @Test fun renderIcon() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val size = 432
        val layer = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(layer)
        for (id in listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground)) {
            val d = ContextCompat.getDrawable(ctx, id)!!
            d.setBounds(0, 0, size, size); d.draw(c)
        }
        // Squircle-/Kreismaske wie auf dem Startbildschirm (sichtbarer Bereich 72/108)
        val out = Bitmap.createBitmap(size * 2 + 40, size, Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        oc.drawColor(Color.rgb(240, 240, 245))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(layer, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        val inset = size * 18f / 108f
        oc.drawCircle(size / 2f, size / 2f, size / 2f - inset, p)
        oc.save(); oc.translate(size + 40f, 0f)
        oc.drawRoundRect(inset, inset, size - inset, size - inset, size * 0.22f, size * 0.22f, p)
        oc.restore()
        val dir = File(System.getProperty("user.dir"), "build/test-out").apply { mkdirs() }
        File(dir, "icon.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
