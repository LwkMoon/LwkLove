package dev.lwkmoon.love.ui

import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import dev.lwkmoon.love.R

object Hue {
    val night = Color(0xFF050507)
    val card = Color(0xFF121014)
    val raised = Color(0xFF1C191D)
    val line = Color(0xFF3B3028)
    val cream = Color(0xFFF6EADA)
    val soft = Color(0xFFB9AC9E)
    val gold = Color(0xFFF2B469)
    val ember = Color(0xFFE8893A)
    val star = Color(0xFFFFF0DE)
    /** Your partner's color next to your gold. */
    val silver = Color(0xFFCBD0DB)
    val onGold = Color(0xFF1E1206)
}

@OptIn(ExperimentalTextApi::class)
private fun serif(file: Int, style: FontStyle, size: Float) = listOf(250, 300, 400).map {
    Font(file, FontWeight(it), style, variationSettings = FontVariation.Settings(FontVariation.weight(it), FontVariation.Setting("opsz", size)))
}
val Serif = FontFamily(serif(R.font.serif, FontStyle.Normal, 60f) + serif(R.font.serif_italic, FontStyle.Italic, 60f))
@OptIn(ExperimentalTextApi::class)
val Figtree = FontFamily(listOf(400, 500, 600).map {
    Font(R.font.figtree, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

object Type {
    val huge = TextStyle(fontFamily = Serif, fontWeight = FontWeight(300), fontSize = 42.sp, lineHeight = 46.sp, letterSpacing = (-.01).em, color = Hue.cream)
    val title = TextStyle(fontFamily = Serif, fontWeight = FontWeight(400), fontSize = 27.sp, lineHeight = 33.sp, color = Hue.cream)
    val number = TextStyle(fontFamily = Serif, fontWeight = FontWeight(300), fontStyle = FontStyle.Italic, fontSize = 34.sp, lineHeight = 38.sp, color = Hue.cream)
    val body = TextStyle(fontFamily = Figtree, fontSize = 16.sp, lineHeight = 23.sp, color = Hue.cream)
    val small = TextStyle(fontFamily = Figtree, fontSize = 14.sp, lineHeight = 20.sp, color = Hue.soft)
    val button = TextStyle(fontFamily = Figtree, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}

/** The one surface used for everything that sits on the sky. */
fun Modifier.card(round: Dp = 24.dp, fill: Color = Hue.card, edge: Color = Hue.line) =
    clip(RoundedCornerShape(round)).background(fill).border(1.dp, edge, RoundedCornerShape(round))

@Composable fun Words(text: String, style: TextStyle = Type.body, modifier: Modifier = Modifier, color: Color = Color.Unspecified, align: TextAlign? = null, lines: Int = Int.MAX_VALUE) =
    Text(text, modifier, color, style = style, textAlign = align, maxLines = lines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

@Composable fun Modifier.press(label: String? = null, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) .95f else 1f, label = "press")
    return scale(s).clickable(source, null, enabled, label, Role.Button, onClick)
}

@Composable fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, quiet: Boolean = false, onClick: () -> Unit) =
    Box(modifier.fillMaxWidth().press(text, enabled, onClick).heightIn(min = 56.dp)
        .card(28.dp, if (quiet) Hue.card else if (enabled) Hue.gold else Hue.raised, if (quiet || !enabled) Hue.line else Hue.gold).padding(horizontal = 20.dp, vertical = 16.dp),
        Alignment.Center) { Words(text, Type.button, color = if (quiet) Hue.cream else if (enabled) Hue.onGold else Hue.soft, align = TextAlign.Center) }

@Composable fun Pill(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.press(text, onClick = onClick).heightIn(min = 48.dp).card(24.dp, if (on) Hue.gold else Hue.card, if (on) Hue.gold else Hue.line)
        .padding(horizontal = 18.dp, vertical = 12.dp), Alignment.Center) { Words(text, Type.button.copy(fontSize = 15.sp), color = if (on) Hue.onGold else Hue.cream, align = TextAlign.Center) }

@Composable fun Field(value: String, hint: String, modifier: Modifier = Modifier, max: Int = 200, single: Boolean = true, tall: Dp = 56.dp, caps: KeyboardCapitalization = KeyboardCapitalization.Sentences, onChange: (String) -> Unit) =
    BasicTextField(value, { onChange(it.take(max)) }, modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = single, textStyle = Type.body, cursorBrush = SolidColor(Hue.gold),
        keyboardOptions = KeyboardOptions(capitalization = caps)) { inner ->
        Box(Modifier.card(20.dp).heightIn(min = tall).padding(18.dp, 16.dp), if (tall > 56.dp) Alignment.TopStart else Alignment.CenterStart) {
            if (value.isEmpty()) Words(hint, color = Hue.soft)
            inner()
        }
    }

/** A plain screen with a back arrow and a title. */
@Composable fun Page(title: String, onBack: () -> Unit, scroll: Boolean = true, end: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().nightSky().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp, 8.dp, 16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph("Back", onBack) { arrow() }
            Words(title, Type.title, Modifier.weight(1f).padding(start = 4.dp), lines = 1)
            end()
        }
        Column(Modifier.fillMaxSize().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(20.dp, 12.dp, 20.dp, 24.dp), content = content)
    }

@Composable fun Glyph(label: String, onClick: () -> Unit, tint: Color = Hue.cream, back: Color = Color.Transparent, draw: DrawScope.() -> Unit) =
    Box(Modifier.press(label, onClick = onClick).size(48.dp).clip(CircleShape).background(back).semantics { contentDescription = label }, Alignment.Center) {
        Canvas(Modifier.size(24.dp)) { drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), Paint().apply { colorFilter = ColorFilter.tint(tint) }); draw(); drawContext.canvas.restore() }
    }

// Icons share one 24 unit grid and one line weight.
private fun DrawScope.line(d: String, fill: Boolean = false) {
    val p = androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath()
    val k = size.width / 24f
    p.transform(Matrix().apply { scale(k, k) })
    if (fill) drawPath(p, Color.White) else drawPath(p, Color.White, style = Stroke(1.5f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
fun DrawScope.arrow() = line("M19 12H5M11 6l-6 6 6 6")
fun DrawScope.kissIcon() = line("M12 20C5.5 15.5 3 12.4 3 8.9 3 6.2 5 4.5 7.3 4.5c2 0 3.700 1.100 4.700 3 1-1.900 2.700-3 4.700-3C19 4.500 21 6.200 21 8.900c0 3.500-2.500 6.600-9 11.100z")
fun DrawScope.drawIcon() = line("M4 20c4 0 5-1 5-3.500A2.500 2.500 0 0 0 4.600 15C3.600 16.500 4.500 18.500 4 20zM9.500 14.500L19 4.500c1-1 2.500.500 1.500 1.600L11.500 16")
fun DrawScope.todayIcon() = line("M5 5h14a1.500 1.500 0 0 1 1.500 1.500v9A1.500 1.500 0 0 1 19 17h-7l-4.500 3.500V17H5a1.500 1.500 0 0 1-1.500-1.500v-9A1.500 1.500 0 0 1 5 5zM8 9.500h8M8 12.800h5")
fun DrawScope.chevron() = line("M9 5.500l6.500 6.500L9 18.500")
fun DrawScope.playIcon() { line("M4 4h16v16H4z"); line("M9 9m-1.600 0a1.600 1.600 0 1 0 3.200 0a1.600 1.600 0 1 0-3.200 0M15 15m-1.600 0a1.600 1.600 0 1 0 3.200 0a1.600 1.600 0 1 0-3.200 0", true) }
fun DrawScope.watchIcon() = line("M3.500 6h17v11h-17zM8.500 20.500h7M10.500 9l4 2.500-4 2.500z")
fun DrawScope.gearIcon() = line("M4 7h9M17 7h3M4 17h3M11 17h9M15 7m-2 0a2 2 0 1 0 4 0a2 2 0 1 0-4 0M9 17m-2 0a2 2 0 1 0 4 0a2 2 0 1 0-4 0")
fun DrawScope.undoIcon() = line("M8 5L4 9l4 4M4 9h10a5.500 5.500 0 0 1 0 11H9")
fun DrawScope.photoIcon() = line("M4 5h16v14H4zM4 16l4.500-4.500 4 4 2.500-2.500 5 5M15.500 9.200h.010")
fun DrawScope.clearIcon() = line("M5 7h14M9.500 7V4.500h5V7M7 7l1 13h8l1-13")

/** Both phones count beats from the same clock, so two people feel the same heart. */
object Haptics {
    const val BEAT = 1200L
    private fun v(c: Context) = c.getSystemService(Vibrator::class.java)

    /** Sent the way a call is, because it comes from a person. */
    private fun Vibrator.play(e: VibrationEffect) =
        if (Build.VERSION.SDK_INT >= 33) vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_COMMUNICATION_REQUEST))
        else @Suppress("DEPRECATION") vibrate(e, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())

    fun beat(c: Context) {
        val v = v(c); if (!v.hasVibrator()) return
        v.play(if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(longArrayOf(0, 55, 110, 80), intArrayOf(0, 255, 0, 190), -1)
            // Simple motors take a while to get going, so both beats last at least 250 ms
            else VibrationEffect.createWaveform(longArrayOf(0, 250, 130, 320), intArrayOf(0, 255, 0, 255), -1))
    }
    fun tick(c: Context) = v(c).run { if (hasVibrator()) play(if (hasAmplitudeControl()) VibrationEffect.createOneShot(14, 70) else VibrationEffect.createOneShot(60, 255)) }
}
