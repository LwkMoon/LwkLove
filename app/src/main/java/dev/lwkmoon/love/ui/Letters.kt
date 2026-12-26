package dev.lwkmoon.love.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as Outline
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lwkmoon.love.core.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.*

private val PAPER = Color(0xFF2B1D12); private val FLAP = Color(0xFF38271A); private val FOLD = Color(0xFF7A5630)
private val LETTER = Type.title.copy(fontSize = 20.sp, lineHeight = 31.sp)
private const val WRITE = "write"

private fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM"))

/** People type the whole sentence sometimes. The card already says "Open when". */
fun moment(text: String) = text.trim().replace(Regex("^open (this )?when\\s+", RegexOption.IGNORE_CASE), "").trimEnd('.', ' ')

/** Letters for later. The partner sees what each one is for, and opens it when that moment comes. */
@Composable fun LettersScreen(s: LoveState, moment: MutableState<String>, text: MutableState<String>, post: (Event) -> Unit, onBack: () -> Unit, first: String = "") {
    var at by rememberSaveable { mutableStateOf(first) }
    BackHandler(at.isNotEmpty()) { at = "" }
    val letter = s.letters.firstOrNull { it.id == at }
    when {
        at == WRITE -> WriteLetter(s.partner?.name.orEmpty(), moment, text, { at = "" }) { post(it); moment.value = ""; text.value = ""; at = "" }
        letter != null -> ReadLetter(letter, s.partner?.name.orEmpty(), { post(Opened(letter.id)) }) { at = "" }
        else -> LetterList(s, moment.value.isNotEmpty() || text.value.isNotEmpty(), { at = it }, onBack)
    }
}

@Composable private fun LetterList(s: LoveState, draft: Boolean, open: (String) -> Unit, onBack: () -> Unit) = Page("Letters", onBack) {
    val name = s.partner?.name.orEmpty(); val feeling = s.myMood?.value?.let { Content.momentFor(it.mood) }
    val sealed = s.sealed.sortedByDescending { it.moment == feeling }
    val read = s.letters.filter { !it.mine && it.openedAt != null }; val mine = s.letters.filter { it.mine }
    if (sealed.isEmpty()) {
        Words("Open when...", Type.huge.copy(fontStyle = FontStyle.Italic), Modifier.padding(top = 12.dp, bottom = 8.dp))
        Words("Write something now for a moment later. $name sees what it's for, and opens it when that moment comes.", color = Hue.soft)
    }
    sealed.forEach { l ->
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).press("Open when ${l.moment}") { open(l.id) }.card(26.dp, PAPER, FOLD)) {
            Canvas(Modifier.fillMaxWidth().height(104.dp)) { flap(1f); seal(Offset(size.width / 2, size.height * .74f), 21.dp.toPx(), 0f) }
            Column(Modifier.fillMaxWidth().padding(20.dp, 6.dp, 20.dp, 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Words("Open when", Type.small, color = Hue.gold)
                Words(l.moment, Type.title, align = TextAlign.Center)
            }
        }
    }
    Spacer(Modifier.height(if (sealed.isEmpty()) 24.dp else 8.dp))
    val ready = s.partner?.readsLetters == true
    BigButton(if (draft) "Finish your letter" else "Write a letter", enabled = ready) { open(WRITE) }
    if (!ready) Words("$name's LwkLove is too old to open letters. Ask them to update it first.", Type.small, Modifier.padding(18.dp, 12.dp, 18.dp, 0.dp), color = Hue.gold)
    Shelf("From $name", read, open) { "Opened ${date(it.openedAt!!)}" }
    Shelf("From you", mine, open) { if (it.openedAt == null) "Still sealed" else "Opened ${date(it.openedAt)}" }
}

@Composable private fun Shelf(title: String, letters: List<Envelope>, open: (String) -> Unit, about: (Envelope) -> String) {
    if (letters.isEmpty()) return
    Words(title, Type.title, Modifier.padding(top = 36.dp, bottom = 12.dp))
    letters.forEach { l ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).press("Read: open when ${l.moment}") { open(l.id) }.card(20.dp).padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Words("Open when ${l.moment}", lines = 2); Words(about(l), Type.small) }
            Canvas(Modifier.padding(start = 12.dp).size(26.dp)) { seal(center, 10.dp.toPx(), if (l.openedAt == null) 0f else 1f) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun WriteLetter(name: String, moment: MutableState<String>, text: MutableState<String>, onBack: () -> Unit, onSeal: (Letter) -> Unit) = Page("A letter for $name", onBack) {
    val c = LocalContext.current; val own = Content.moments.none { it.first == moment.value }; val ready = moment(moment.value)
    Words("Open when", Type.huge.copy(fontStyle = FontStyle.Italic), Modifier.padding(bottom = 14.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Content.moments.forEach { (m, _) -> Pill(m, moment.value == m) { moment.value = if (moment.value == m) "" else m } }
    }
    Spacer(Modifier.height(10.dp))
    Field(if (own) moment.value else "", "Or finish it yourself", max = 50, caps = androidx.compose.ui.text.input.KeyboardCapitalization.None) { moment.value = it }
    Words("Your letter", Type.title, Modifier.padding(top = 28.dp, bottom = 12.dp))
    Field(text.value, "Dear $name", max = 3000, single = false, tall = 200.dp) { text.value = it }
    Words("$name sees \"Open when ${ready.ifEmpty { "..." }}\" right away, but not what's inside. You can't change it after sealing.", Type.small, Modifier.padding(18.dp, 12.dp, 18.dp, 20.dp))
    BigButton("Seal it", enabled = ready.isNotEmpty() && text.value.isNotBlank()) { Haptics.tick(c); onSeal(Letter(ready, text.value.trim())) }
}

@Composable private fun ReadLetter(l: Envelope, name: String, onOpen: () -> Unit, onBack: () -> Unit) = Page(if (l.mine) "To $name" else "From $name", onBack) {
    val closed = !l.mine && l.openedAt == null; val still = LocalStillPicture.current
    Words("Open when", Type.body, Modifier.fillMaxWidth().padding(top = 8.dp), color = Hue.gold, align = TextAlign.Center)
    Words(l.moment, Type.huge.copy(fontSize = 36.sp, lineHeight = 41.sp), Modifier.fillMaxWidth().padding(bottom = 28.dp), align = TextAlign.Center)
    if (closed) return@Page Sealed(name, date(l.at), onOpen)
    val show = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { show.animateTo(1f, tween(1100)) }
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = show.value; translationY = (1 - show.value) * 26.dp.toPx() }) {
        Column(Modifier.fillMaxWidth().card(26.dp, PAPER, FOLD).padding(24.dp, 26.dp)) {
            Words(l.text, LETTER)
            if (!l.mine) Words(name, LETTER.copy(fontStyle = FontStyle.Italic), Modifier.fillMaxWidth().padding(top = 20.dp), color = Hue.gold, align = TextAlign.End)
        }
        Words("Written ${date(l.at)}. " + if (l.openedAt != null) "Opened ${date(l.openedAt)}." else "$name hasn't opened it yet.", Type.small, Modifier.fillMaxWidth().padding(top = 16.dp), align = TextAlign.Center)
    }
}

/** Holding the seal is the question "are you sure", so nothing opens by accident. */
@Composable private fun ColumnScope.Sealed(name: String, written: String, onOpen: () -> Unit) {
    val c = LocalContext.current; val done by rememberUpdatedState(onOpen)
    var held by remember { mutableStateOf(false) }; var gone by remember { mutableStateOf(false) }
    val warm = remember { Animatable(0f) }
    fun open() { if (!gone) { gone = true; Haptics.beat(c); done() } }
    LaunchedEffect(held) {
        if (held) { Haptics.tick(c); warm.animateTo(1f, tween((1400 * (1 - warm.value)).roundToInt(), easing = LinearEasing)); open() }
        else if (!gone) warm.animateTo(0f, tween(350))
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.45f).card(28.dp, PAPER, FOLD)
        .semantics { contentDescription = "Hold to open the letter"; role = Role.Button; onClick { open(); true } }
        .pointerInput(Unit) {
            detectTapGestures(onPress = { held = true; try { awaitRelease() } finally { held = false } })
        }) {
        flap(.62f)
        val p = Offset(size.width / 2, size.height * .56f); val r = 34.dp.toPx(); val w = warm.value
        drawCircle(Brush.radialGradient(listOf(Hue.ember.copy(alpha = .25f + .5f * w), Color.Transparent), p, r * (2.4f + 2.6f * w)), r * (2.4f + 2.6f * w), p)
        seal(p, r * (1f - .06f * w), 0f)
        val ring = r * 1.42f
        drawCircle(Hue.gold.copy(alpha = .22f), ring, p, style = Outline(2.dp.toPx()))
        drawArc(Hue.gold, -90f, 360f * w, false, p - Offset(ring, ring), Size(ring * 2, ring * 2), style = Outline(3.dp.toPx(), cap = StrokeCap.Round))
    }
    Words("Hold the seal to open it", Type.title, Modifier.fillMaxWidth().padding(top = 28.dp), align = TextAlign.Center)
    Words("$name sealed this on $written. Once it's open it stays open, and $name will know.", Type.body, Modifier.fillMaxWidth().padding(top = 8.dp), color = Hue.soft, align = TextAlign.Center)
}

/** The folded top of an envelope. [deep] is how far down its point reaches. */
private fun DrawScope.flap(deep: Float) {
    val tip = Offset(size.width / 2, size.height * deep * .74f)
    val p = Path().apply { moveTo(0f, 0f); lineTo(tip.x - 14.dp.toPx(), tip.y - 5.dp.toPx()); quadraticTo(tip.x, tip.y + 3.dp.toPx(), tip.x + 14.dp.toPx(), tip.y - 5.dp.toPx()); lineTo(size.width, 0f); close() }
    drawPath(p, Brush.verticalGradient(listOf(FLAP, PAPER), 0f, tip.y)); drawPath(p, FOLD, style = Outline(1.dp.toPx()))
}

/** Gold wax with a heart pressed into it. [broken] turns it into a quiet outline. */
private fun DrawScope.seal(c: Offset, r: Float, broken: Float) {
    if (broken > 0f) { drawPath(heart(c, r * .9f), Hue.gold.copy(alpha = .7f), style = Outline(1.4.dp.toPx(), join = StrokeJoin.Round)); return }
    val wax = Path().apply { for (i in 0..72) { val a = i / 72f * 2 * PI.toFloat(); val q = r * (1f + .035f * sin(a * 5 + 1) + .03f * sin(a * 3)); val x = c.x + q * cos(a); val y = c.y + q * sin(a); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
    drawPath(wax, Brush.radialGradient(listOf(Color(0xFFFFD59A), Hue.gold, Color(0xFFC47E36)), c - Offset(r * .3f, r * .35f), r * 1.6f))
    drawCircle(Color(0xFFB87433), r * .74f, c, style = Outline(r * .05f))
    drawPath(heart(c, r * .42f), Color(0xFF9A5C22))
}
