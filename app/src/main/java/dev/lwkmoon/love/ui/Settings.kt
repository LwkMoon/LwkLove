package dev.lwkmoon.love.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.widget.LoveWidget
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable private fun Line(label: String, value: String? = null, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().press(label, onClick = onClick).heightIn(min = 60.dp).padding(18.dp, 12.dp, 12.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Words(label); if (value != null) Words(value, Type.small) }
        Canvas(Modifier.size(20.dp)) { drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { colorFilter = ColorFilter.tint(Hue.gold) }); chevron(); drawContext.canvas.restore() }
    }

@Composable private fun Rule() = Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Hue.line))

private fun day(d: Long) = LocalDate.ofEpochDay(d).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SettingsScreen(s: LoveState, cities: List<City>, demo: Boolean, post: (Event) -> Unit, onUnpair: () -> Unit, onBack: () -> Unit) = Page("The two of you", onBack) {
    val me = s.me ?: return@Page; val name = s.partner?.name.orEmpty(); val ctx = LocalContext.current
    var pick by remember { mutableStateOf(0) }; var bye by remember { mutableStateOf(false) }
    var mine by remember { mutableStateOf(me.name) }; var city by remember { mutableStateOf<City?>(City(me.city, "", "", "", me.lat, me.lng, me.zone)) }
    Column(Modifier.card()) {
        Line("Together since", s.since?.let(::day) ?: "Add your first day") { pick = 1 }
        Rule(); Line("The day you meet", s.meet?.let(::day) ?: "Your lights move closer as it comes") { pick = 2 }
        if (s.meet != null) { Rule(); Line("Remove the day you meet") { post(Meet(null)) } }
    }
    Words("Every star that twinkles is something you did together. You have ${"%,d".format(s.stars)}.", Type.small, Modifier.padding(18.dp, 12.dp, 18.dp, 0.dp))

    Words("You", Type.title, Modifier.padding(top = 32.dp, bottom = 12.dp))
    Field(mine, "Your name", max = 24, caps = KeyboardCapitalization.Words) { mine = it }
    Spacer(Modifier.height(10.dp))
    CityPicker(cities, city) { city = it }
    val next = city?.let { me.copy(name = mine.trim(), city = it.name, lat = it.lat, lng = it.lng, zone = it.zone) }
    if (next != null && next.name.isNotEmpty() && next != me) { Spacer(Modifier.height(12.dp)); BigButton("Save") { post(next) } }

    if (!demo) {
        val widgets = remember { AppWidgetManager.getInstance(ctx) }
        Words("On your phone", Type.title, Modifier.padding(top = 32.dp, bottom = 12.dp))
        Column(Modifier.card()) {
            if (widgets.isRequestPinAppWidgetSupported) { Line("Add the widget", "Your last drawing or photo, on your home screen") { widgets.requestPinAppWidget(ComponentName(ctx, LoveWidget::class.java), null, null) }; Rule() }
            var sound by remember { mutableStateOf(HeartSound.on(ctx)) }
            Line("Heartbeat sound", if (sound) "On. Plays softly during a thumb kiss" else "Off") { sound = !sound; HeartSound.set(ctx, sound) }; Rule()
            Line("Notifications", "Heartbeats, drawings and answers") { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
        }
    }

    Words("Privacy", Type.title, Modifier.padding(top = 32.dp, bottom = 8.dp))
    Words("Everything you share is locked on your phone and only opens on $name's. The server can see when your phones connect, but not what you send. Messages leave the server once they arrive.", Type.body, color = Hue.soft)
    Spacer(Modifier.height(20.dp))
    BigButton(if (demo) "Leave the preview" else "Unpair from $name", quiet = true) { if (demo) onUnpair() else bye = true }

    if (pick != 0) {
        val first = pick == 1; val now = LocalDate.now().toEpochDay()
        val st = rememberDatePickerState((if (first) s.since ?: now else s.meet ?: (now + 30)) * 86_400_000)
        DatePickerDialog({ pick = 0 }, { TextButton({ pick = 0; st.selectedDateMillis?.let { val d = it / 86_400_000; post(if (first) Since(minOf(d, now)) else Meet(d)) } }) { Words("Save", Type.button, color = Hue.gold) } },
            dismissButton = { TextButton({ pick = 0 }) { Words("Cancel", Type.button) } }) { DatePicker(st) }
    }
    if (bye) Ask("Unpair from $name?", "This deletes everything you two shared from both phones and the server. It can't be undone.", "Unpair and delete", { bye = false }) { bye = false; onUnpair() }
}
