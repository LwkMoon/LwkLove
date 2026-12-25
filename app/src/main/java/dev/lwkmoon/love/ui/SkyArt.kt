package dev.lwkmoon.love.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.lwkmoon.love.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*
import kotlin.random.Random

/** Sky colors for a sun height in degrees: night, dusk, low sun, day. Always a little dark, like a film. */
class SkyTone(sun: Double) {
    val top = FloatArray(3); val mid = FloatArray(3); val low = FloatArray(3); val glow = FloatArray(3)
    val shine: Float
    val dark = ((2 - sun) / 12).coerceIn(.0, 1.0).toFloat()

    private class Stop(val at: Double, val top: Int, val mid: Int, val low: Int, val glow: Int, val shine: Float)

    init {
        val s = sun.coerceIn(-14.0, 16.0); val i = stops.indexOfLast { it.at <= s }.coerceIn(0, stops.size - 2)
        val a = stops[i]; val b = stops[i + 1]; val k = ((s - a.at) / (b.at - a.at)).toFloat()
        fun mix(to: FloatArray, x: Int, y: Int) { for (c in 0..2) { val sh = 16 - 8 * c; to[c] = (x shr sh and 255) * (1 - k) + (y shr sh and 255) * k } }
        mix(top, a.top, b.top); mix(mid, a.mid, b.mid); mix(low, a.low, b.low); mix(glow, a.glow, b.glow)
        shine = a.shine * (1 - k) + b.shine * k
    }

    private companion object {
        val stops = listOf(
            Stop(-14.0, 0x05060B, 0x0B0D15, 0x241A17, 0xB8743C, .42f), Stop(-4.0, 0x080B14, 0x231F2B, 0x7E452C, 0xF29A4B, .95f),
            Stop(4.0, 0x152032, 0x4C4550, 0xC07F4E, 0xFFB468, 1f), Stop(16.0, 0x1D2D40, 0x435868, 0xA59884, 0xFFE0B0, .6f))
    }
}

/** One horizon with your light on the left and theirs on the right. Everything that doesn't move is painted once. */
object SkyArt {
    const val W = 720
    /** The city's feet end this far above the bottom of the picture. */
    private const val FEET = 112

    private fun mask(c: Context, id: Int, w: Int, h: Int): IntArray {
        val b = BitmapFactory.decodeResource(c.resources, id, BitmapFactory.Options().apply { inScaled = false })
        val s = if (b.width == w && b.height == h) b else Bitmap.createScaledBitmap(b, w, h, true)
        return IntArray(w * h).also { s.getPixels(it, 0, w, 0, 0, w, h) }
    }

    private val noise = Random(3).let { r -> FloatArray(4096) { (r.nextFloat() - .5f) * 3.4f } }

    fun paint(c: Context, left: SkyTone, right: SkyTone, height: Int): ImageBitmap {
        val h = height.coerceIn(360, 2000); val ground = h - FEET; val px = IntArray(W * h)
        val stars = mask(c, R.drawable.stars, W, 900); val clouds = mask(c, R.drawable.clouds, W, 760); val lit = mask(c, R.drawable.clouds_lit, W, 760)
        val far = mask(c, R.drawable.city_far, W, 250); val city = mask(c, R.drawable.city, W, 250)
        val cloudTop = ground - 740; val cityTop = ground - 118
        val mix = FloatArray(W) { val x = it / (W - 1f); x * x * (3 - 2 * x) }
        val shine = (left.shine + right.shine) / 2; val dark = (left.dark + right.dark) / 2
        for (y in 0 until h) {
            val v = y / ground.toFloat(); val k1 = (v / .62f).coerceIn(0f, 1f); val k2 = ((v - .62f) / .38f).coerceIn(0f, 1f).pow(1.5f)
            val near = .30f * exp(-((1 - v) / .10f).pow(2)) + .16f * exp(-((1 - v) / .24f).pow(2))
            val fall = ((y - cloudTop) / 760f).coerceIn(0f, 1f).pow(1.5f); val fade = ((y - cityTop - 150) / 80f).coerceIn(0f, 1f)
            // The stars thin out towards the horizon, and end before their picture does
            val thin = ((900 - y) / 330f).coerceIn(0f, 1f)
            for (x in 0 until W) {
                val m = mix[x]; val i = y * W + x; val g = (left.shine * (1 - m) + right.shine * m) * near
                val st = if (y < 900) (stars[y * W + x] ushr 24) / 255f * dark * .95f * thin else 0f
                val cy = y - cloudTop; val cl = if (cy in 0 until 760) (clouds[cy * W + x] ushr 24) / 255f * .8f else 0f
                val li = if (cy in 0 until 760) (lit[cy * W + x] ushr 24) / 255f * (.85f * shine + .1f) else 0f
                val fy = y - cityTop + 14; val fa = if (fy in 0 until 250) (far[fy * W + x] ushr 24) / 255f * .96f else if (fy >= 250) .96f else 0f
                val by = y - cityTop; val bl = if (by in 0 until 250) (city[by * W + x] ushr 24) / 255f else if (by >= 250) 1f else 0f
                var out = 255 shl 24
                for (ch in 0..2) {
                    val a = 1 - m
                    val mid = left.mid[ch] * a + right.mid[ch] * m; val low = left.low[ch] * a + right.low[ch] * m; val glow = left.glow[ch] * a + right.glow[ch] * m
                    var q = ((left.top[ch] * a + right.top[ch] * m) * (1 - k1) + mid * k1) * (1 - k2) + low * k2 + glow * g
                    q = q * (1 - st) + STAR[ch] * st
                    val base = mid * .62f + low * .10f
                    q = q * (1 - cl) + base * cl
                    q = q * (1 - li) + (base * (1 - fall) + glow * fall) * li
                    q = q * (1 - fa) + (low * .30f + 6) * fa
                    q = q * (1 - bl) + NIGHT[ch] * bl
                    q = q * (1 - fade) + NIGHT[ch] * fade + (if (fade < 1f) noise[(i * 31 + ch * 977 + y * 7) and 4095] * (1 - fade) else 0f)
                    out = out or (q.roundToInt().coerceIn(0, 255) shl (16 - 8 * ch))
                }
                px[i] = out
            }
        }
        return Bitmap.createBitmap(px, W, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private val STAR = floatArrayOf(255f, 240f, 222f)
    private val NIGHT = floatArrayOf(5f, 5f, 7f)
}

/** The painted sky for these two suns. Repainted off the main thread when either sun has moved enough to see. */
@Composable fun rememberSky(left: Double, right: Double, height: Int): ImageBitmap? {
    val c = LocalContext.current; val still = LocalStillPicture.current
    val l = (left * 4).roundToInt() / 4.0; val r = (right * 4).roundToInt() / 4.0
    if (still) return remember(l, r, height) { if (height > 0) SkyArt.paint(c, SkyTone(l), SkyTone(r), height) else null }
    var b by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(l, r, height) { if (height > 0) b = withContext(Dispatchers.Default) { SkyArt.paint(c, SkyTone(l), SkyTone(r), height) } }
    return b
}

@Composable fun rememberLayer(id: Int): ImageBitmap {
    val c = LocalContext.current
    return remember(id) { BitmapFactory.decodeResource(c.resources, id, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap() }
}

/** Draws the sky so that its lower edge sits at [bottom]. */
fun DrawScope.sky(b: ImageBitmap?, bottom: Float) {
    if (b == null) return
    val h = (size.width / b.width * b.height).roundToInt()
    drawImage(b, dstOffset = IntOffset(0, bottom.roundToInt() - h), dstSize = IntSize(ceil(size.width).toInt(), h), filterQuality = FilterQuality.Low)
}

/** Lit windows. A whole side goes dark when that person says goodnight. */
fun DrawScope.windows(b: ImageBitmap, bottom: Float, left: Float, right: Float) {
    val k = size.width / SkyArt.W; val top = bottom - (112 + 118) * k
    fun half(from: Float, to: Float, a: Float) = clipRect(from, 0f, to, size.height) {
        drawImage(b, dstOffset = IntOffset(0, top.roundToInt()), dstSize = IntSize(ceil(size.width).toInt(), (250 * k).roundToInt()), alpha = a, colorFilter = ColorFilter.tint(Color(0xFFFFBE70)))
    }
    half(0f, size.width * .5f, left); half(size.width * .5f, size.width, right)
}

private val places = Random(21).let { r -> List(600) { Triple(r.nextFloat(), r.nextFloat().pow(1.2f), r.nextFloat()) } }

/** One star for every moment you shared, on top of the ordinary ones. */
fun DrawScope.moments(count: Int, bottom: Float, dark: Float, t: Float, newest: Float) {
    if (dark <= 0f) return
    val n = min(count, places.size)
    for (i in 0 until n) {
        val (x, y, s) = places[i]; val c = Offset(x * size.width, y * bottom * .62f); val r = (.45f + s * s * .75f) * density
        drawCircle(Hue.star, r, c, alpha = (.55f + .45f * sin(t * (.4f + s) + i)) * dark * (.35f + s * .6f))
        if (i == n - 1 && newest > 0) drawCircle(Brush.radialGradient(listOf(Hue.gold.copy(alpha = newest * .8f), Color.Transparent), c, 22 * density), 22 * density, c)
    }
}

/** A small point of light with a soft halo. */
fun DrawScope.light(c: Offset, color: Color, power: Float, flare: Float = 0f) {
    val r = (19 + 30 * flare) * density
    drawCircle(Brush.radialGradient(0f to Hue.ember.copy(alpha = (.75f * power).coerceIn(0f, 1f)), .45f to Hue.ember.copy(alpha = .22f * power), 1f to Color.Transparent, center = c, radius = r), r, c)
    drawCircle(color, (4.2f + 1.8f * flare) * density, c, alpha = .4f + .6f * power.coerceAtMost(1f))
}

fun DrawScope.moon(b: ImageBitmap?, c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(0f to Color(0x38FFD6A5), .4f to Color(0x18FFD6A5), 1f to Color.Transparent, center = c, radius = r * 3), r * 3, c)
    if (b != null) drawImage(b, dstOffset = IntOffset((c.x - r).roundToInt(), (c.y - r).roundToInt()), dstSize = IntSize((r * 2).roundToInt(), (r * 2).roundToInt()), filterQuality = FilterQuality.High)
}

/** The quiet version behind every other screen: a few stars above, a last bit of warmth below. */
@Composable fun Modifier.nightSky(): Modifier {
    val stars = rememberLayer(R.drawable.stars)
    return background(Hue.night).drawWithCache {
        val warm = Brush.radialGradient(listOf(Hue.ember.copy(alpha = .13f), Color.Transparent), Offset(size.width / 2, size.height * 1.12f), size.width * 1.1f)
        val gone = Brush.verticalGradient(listOf(Color.Transparent, Hue.night), 0f, size.width * 1.1f)
        onDrawBehind {
            drawImage(stars, dstSize = IntSize(size.width.toInt(), (size.width * 1.25f).toInt()), alpha = .5f, colorFilter = ColorFilter.tint(Hue.star))
            drawRect(gone, size = Size(size.width, size.width * 1.25f)); drawRect(warm)
        }
    }
}
