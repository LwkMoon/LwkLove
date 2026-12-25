package dev.lwkmoon.love.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import dev.lwkmoon.love.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.lwkmoon.love.BuildConfig
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.data.Engine
import dev.lwkmoon.love.net.Ended
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Two lights over one horizon, before there is anything else to show. */
@Composable fun Backdrop(content: @Composable BoxScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().background(Hue.night)) {
    val t by rememberTime(); val glass = rememberLayer(R.drawable.windows)
    val wide = constraints.maxWidth.toFloat(); val bottom = constraints.maxHeight * .60f
    val sky = rememberSky(-14.0, -3.0, (bottom / wide * SkyArt.W).toInt())
    Canvas(Modifier.fillMaxSize()) {
        sky(sky, bottom); if (sky != null) windows(glass, bottom, 1f, 1f)
        val y = bottom * .60f; val a = Offset(size.width * .22f, y); val b = Offset(size.width * .78f, y)
        fun at(p: Float) = Offset(a.x + (b.x - a.x) * p, y - size.width * .13f * sin(PI.toFloat() * p))
        for (i in 0 until 48) drawLine(Hue.gold, at(i / 48f), at((i + 1) / 48f), 1.1.dp.toPx(), alpha = .42f + .5f * abs(i / 48f - .5f) * 2)
        val p = (t * .28f) % 1.6f
        if (p in .02f..1f) for (i in 0..14) { val q = p - i * .012f; if (q > 0) drawCircle(if (i == 0) Hue.cream else Hue.gold, (3.2f - i * .19f).dp.toPx(), at(q), alpha = 1f - i / 15f) }
        light(a, Hue.cream, 1f); light(b, Hue.cream, 1f)
    }
    content()
}

@Composable fun CityPicker(cities: List<City>, chosen: City?, onChoose: (City?) -> Unit) {
    var q by remember { mutableStateOf("") }
    if (chosen != null) Row(Modifier.fillMaxWidth().press("Change city") { onChoose(null); q = "" }.card(20.dp).padding(18.dp, 16.dp)) {
        Words(listOf(chosen.name, chosen.country).filter(String::isNotEmpty).joinToString(", "), modifier = Modifier.weight(1f), lines = 1); Words("Change", Type.small, color = Hue.gold)
    } else {
        Field(q, "Your city", max = 40, caps = KeyboardCapitalization.Words) { q = it }
        val hits = remember(q) { City.search(cities, q) }
        Column { hits.forEach { c ->
            Column(Modifier.fillMaxWidth().press("Choose ${c.name}") { onChoose(c) }.padding(18.dp, 10.dp)) {
                Words(c.name, lines = 1); Words(listOf(c.region, c.country).filter(String::isNotEmpty).distinct().joinToString(", "), Type.small, lines = 1)
            } }
            if (q.length > 2 && hits.isEmpty()) Words("No match. Try the nearest bigger city.", Type.small, Modifier.padding(18.dp, 12.dp))
        }
    }
}

@Composable fun Welcome(cities: List<City>, invite: ByteArray?, ended: Ended?, onPair: (ByteArray, Boolean, Profile) -> Unit, onLook: (Profile) -> Unit) {
    var step by remember { mutableIntStateOf(if (invite != null) 1 else 0) }
    var joining by remember { mutableStateOf(invite != null) }
    var name by remember { mutableStateOf("") }; var city by remember { mutableStateOf<City?>(null) }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(invite) { if (invite != null) { joining = true; step = 1 } }
    if (step == 0) Backdrop {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), Arrangement.Bottom) {
            Words(when (ended) {
                null -> "One sky,\ntwo of you"
                Ended.NoRoom -> "That invite\ndidn't work"
                Ended.Full -> "That invite\nwas already used"
                Ended.Closed -> "This sky\nhas closed"
                Ended.WrongKey -> "That invite\ndidn't match"
            }, Type.huge)
            Words(when (ended) {
                null -> "A private little world for two people who are far apart."
                Ended.Closed -> "One of you unpaired, so everything you shared was deleted from this phone and the server."
                else -> "Ask your partner to send you a new link."
            }, Type.body, Modifier.padding(top = 12.dp, bottom = 28.dp), color = Hue.soft)
            BigButton("Invite my person") { joining = false; step = 1 }
            Spacer(Modifier.height(12.dp))
            BigButton("I have an invite", quiet = true) { joining = true; step = 1 }
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).press("Look around first") {
                onLook(Profile("You", "Karachi", 24.87, 66.99, "Asia/Karachi"))
            }.heightIn(min = 48.dp), Alignment.Center) { Words("Look around first", Type.button, color = Hue.gold) }
        }
    } else Page(if (joining) "Join your person" else "About you", { step = 0 }) {
        val secret = invite ?: Invite.read(text)
        Words("Your name", Type.small, Modifier.padding(bottom = 8.dp)); Field(name, "What they call you", max = 24, caps = KeyboardCapitalization.Words) { name = it }
        Words("Where you are", Type.small, Modifier.padding(top = 20.dp, bottom = 8.dp)); CityPicker(cities, city) { city = it }
        Words("Only your partner sees this. It sets the clock, the sky and the distance.", Type.small, Modifier.padding(top = 8.dp))
        if (joining) {
            Words("Your invite", Type.small, Modifier.padding(top = 20.dp, bottom = 8.dp))
            if (invite != null) Words("Your invite is ready.", color = Hue.gold) else Field(text, "Paste the link they sent you", max = 600) { text = it }
            if (invite == null && text.length > 10 && secret == null) Words("That doesn't look like a whole invite link.", Type.small, Modifier.padding(top = 8.dp), color = Hue.gold)
        }
        Spacer(Modifier.height(28.dp))
        BigButton(if (joining) "Join" else "Create our sky", enabled = name.isNotBlank() && city != null && (!joining || secret != null)) {
            val c = city!!
            onPair(if (joining) secret!! else Invite.new(), !joining, Profile(name.trim(), c.name, c.lat, c.lng, c.zone))
        }
    }
}

@Composable fun Waiting(e: Engine, onCancel: () -> Unit) = Backdrop {
    val c = LocalContext.current; val link by e.link.collectAsState()
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), Arrangement.Bottom) {
        Words(if (e.pairing.creator) "Now bring\nyour person" else "Finding\nyour person", Type.huge)
        Words(when {
            !link.on -> "Connecting. Check your internet if this takes long."
            e.pairing.creator -> "Send them this link. It works for one person only, so keep it between you two."
            else -> "Connected. This finishes as soon as your partner's phone is online."
        }, Type.body, Modifier.padding(top = 12.dp, bottom = 28.dp), color = Hue.soft)
        if (e.pairing.creator) BigButton("Send the invite", enabled = link.on) {
            val text = "I saved you a place under our sky: ${Invite.link(BuildConfig.SERVER, e.pairing.secret)}"
            c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).press("Start over", onClick = onCancel).heightIn(min = 48.dp), Alignment.Center) { Words("Start over", Type.button, color = Hue.gold) }
    }
}
