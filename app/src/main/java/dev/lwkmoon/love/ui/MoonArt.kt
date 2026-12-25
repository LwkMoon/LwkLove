package dev.lwkmoon.love.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*
import kotlin.random.Random

/** A moon with real craters, lit from wherever the sun really is tonight. */
object MoonArt {
    private var cache: Pair<Int, ImageBitmap>? = null

    fun paint(phase: Double, size: Int = 560): ImageBitmap {
        val step = (phase * 60).roundToInt()
        cache?.let { if (it.first == step * 10_000 + size) return it.second }
        val h = heights(size)
        val r = size / 2f; val px = IntArray(size * size)
        val a = phase * 2 * PI // 0 is new, so the sun starts behind the moon
        val lx = sin(a).toFloat(); val lz = -cos(a).toFloat(); val ly = -.12f
        val ln = sqrt(lx * lx + ly * ly + lz * lz)
        for (y in 0 until size) for (x in 0 until size) {
            val nx = (x + .5f - r) / r; val ny = (y + .5f - r) / r; val d2 = nx * nx + ny * ny
            if (d2 > 1f) continue
            val nz = sqrt(1 - d2); val i = y * size + x
            val dx = (h[min(i + 1, h.size - 1)] - h[max(i - 1, 0)]) * 5.5f
            val dy = (h[min(i + size, h.size - 1)] - h[max(i - size, 0)]) * 5.5f
            val lit = ((nx - dx) * lx + (ny - dy) * ly + nz * lz) / ln
            val day = smooth(-.08f, .42f, lit)
            val tone = (.93f + h[i] * .36f).coerceIn(.6f, 1.06f)
            val rim = smooth(.55f, 1f, 1 - nz) * .16f
            val e = smooth(1f, .985f, sqrt(d2))
            fun ch(light: Float, dark: Float) = ((dark + (light * tone * (1 - rim) - dark) * day).coerceIn(0f, 1f) * 255).toInt()
            px[i] = ((e * (.72f + .28f * day) * 255).toInt() shl 24) or (ch(1f, .070f) shl 16) or (ch(.935f, .070f) shl 8) or ch(.840f, .095f)
        }
        val b = Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
        cache = step * 10_000 + size to b
        return b
    }

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    private fun heights(n: Int): FloatArray {
        val rnd = Random(7); val out = FloatArray(n * n)
        val grid = FloatArray(4096) { rnd.nextFloat() }
        fun noise(x: Float, y: Float): Float {
            val xi = floor(x).toInt(); val yi = floor(y).toInt(); val u = smooth(0f, 1f, x - xi); val v = smooth(0f, 1f, y - yi)
            fun g(a: Int, b: Int) = grid[((a and 63) + (b and 63) * 64)]
            return (g(xi, yi) * (1 - u) + g(xi + 1, yi) * u) * (1 - v) + (g(xi, yi + 1) * (1 - u) + g(xi + 1, yi + 1) * u) * v
        }
        for (y in 0 until n) for (x in 0 until n) {
            val u = x / n.toFloat(); val v = y / n.toFloat()
            // Wide dark seas, then finer ground
            val sea = smooth(.42f, .66f, noise(u * 3.4f + 9, v * 3.4f + 4) * .7f + noise(u * 8 + 3, v * 8) * .3f)
            out[y * n + x] = -.52f * sea + (noise(u * 22, v * 22) - .5f) * .16f + (noise(u * 60, v * 60) - .5f) * .07f + .25f
        }
        repeat(85) {
            val r = (.010f + rnd.nextFloat().pow(4) * .062f) * n; val cx = rnd.nextFloat() * n; val cy = rnd.nextFloat() * n
            for (y in max(0, (cy - r * 1.7f).toInt()) until min(n, (cy + r * 1.7f).toInt())) for (x in max(0, (cx - r * 1.7f).toInt()) until min(n, (cx + r * 1.7f).toInt())) {
                val d = hypot(x - cx, y - cy) / r
                if (d < 1.7f) out[y * n + x] += (if (d < 1) -.17f * (1 - d * d) else 0f) + .06f * exp(-((d - 1) * 4).pow(2))
            }
        }
        return out
    }
}

@Composable fun rememberMoon(phase: Double): ImageBitmap? {
    val sync = LocalStillPicture.current
    var b by remember { mutableStateOf(if (sync) MoonArt.paint(phase) else null) }
    LaunchedEffect((phase * 60).roundToInt()) { if (!sync) b = withContext(Dispatchers.Default) { MoonArt.paint(phase) } }
    return b
}

/** On in tests, where pictures have to come out the same every time. */
val LocalStillPicture = staticCompositionLocalOf { false }

@Composable fun rememberTime(): State<Float> {
    if (LocalStillPicture.current) return remember { mutableFloatStateOf(1f) }
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val start = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - start) / 1e9f } }
    return t
}
