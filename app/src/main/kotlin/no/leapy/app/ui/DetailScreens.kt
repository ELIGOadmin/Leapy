package no.leapy.app.ui

import android.Manifest
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.roundToInt
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AirlineSeatReclineNormal
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.SensorDoor
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import no.leapy.app.CarViewModel
import no.leapy.app.DoorAlerts
import no.leapy.app.R
import no.leapy.app.UiState
import no.leapy.core.CarStatus
import no.leapy.core.Command
import java.util.Locale

// ---------------------------------------------------------------- Climate

@Composable
fun ClimateScreen(state: UiState, vm: CarViewModel, onBack: () -> Unit) {
    val s = state.status
    var temp by remember { mutableIntStateOf(state.climateTemp) }
    val busy = state.busy
    DetailPage("Klima", onBack) {
        Text(s?.interiorTemp?.let { "Inne ${fmt1(it)}°" } ?: "", color = C.Sub, fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center)

        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Outlined.ChevronLeft, "Kaldere") { temp = (temp - 1).coerceAtLeast(18) }
            Text("$temp°", fontSize = 76.sp, fontWeight = FontWeight.Light, color = C.On,
                modifier = Modifier.weight(1f), textAlign = TextAlign.Center, letterSpacing = (-2).sp)
            RoundIcon(Icons.Outlined.ChevronRight, "Varmere") { temp = (temp + 1).coerceAtMost(32) }
        }

        // Which control sent the latest command, so only that one turns blue and then green
        // (several controls share a command, e.g. "Klima av" or "Setevarme").
        var origin by remember { mutableStateOf<String?>(null) }
        fun phase(id: String, match: (String) -> Boolean) = if (origin == id) state.phaseOf(match) else CmdPhase.Idle
        fun send(id: String, cmd: Command) { origin = id; vm.send(cmd) }

        // One big on/off button
        val on = s?.acOn == true
        val powerPhase = phase("power") { it.startsWith("Klima") }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(76.dp).lockedLook(busy != null && powerPhase == CmdPhase.Idle).clip(CircleShape)
                    .background(cmdTint(powerPhase, if (on) C.Accent else C.CardHigh))
                    .clickable(enabled = busy == null) {
                        origin = "power"
                        if (on && temp == state.climateTemp) vm.send(Command.AC_OFF)
                        else vm.startClimate(defaultMode(s?.interiorTemp, temp), temp, 4)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.PowerSettingsNew, if (on) "Slå av" else "Slå på", tint = onCmd(powerPhase, if (on) C.Bg else C.On), modifier = Modifier.size(34.dp))
            }
        }
        if (on && temp != state.climateTemp) Text("Trykk for å bytte til $temp°", color = C.Sub, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center)

        // Seats and wheel: tap cycles the level
        val seat: (String) -> Boolean = { it == "Setevarme" }
        val wheel: (String) -> Boolean = { it == Command.STEERING_HEAT_ON.label || it == Command.STEERING_HEAT_OFF.label }
        Row(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeatTile(Icons.Outlined.AirlineSeatReclineNormal, "Fører", s?.driverSeatHeat ?: 0, 3, phase("driver", seat), Modifier.weight(1f)) {
                send("driver", Command.seatHeat(1, it))
            }
            HeatTile(Icons.Outlined.AirlineSeatReclineNormal, "Passasjer", s?.passengerSeatHeat ?: 0, 3, phase("passenger", seat), Modifier.weight(1f)) {
                send("passenger", Command.seatHeat(2, it))
            }
            HeatTile(ImageVector.vectorResource(R.drawable.ic_steering_heat), "Ratt", if (s?.steeringWheelHeat == true) 1 else 0, 1, phase("wheel", wheel), Modifier.weight(1f)) {
                send("wheel", if (it > 0) Command.STEERING_HEAT_ON else Command.STEERING_HEAT_OFF)
            }
        }

        Spacer(Modifier.height(20.dp))
        val acOff = Command.AC_OFF.label
        SwitchRow("Avising", s?.defrostOn, phase = phase("defrost") { it == Command.DEFROST.label || it == acOff }) {
            send("defrost", if (it) Command.DEFROST else Command.AC_OFF)
        }
        SwitchRow("Hurtigvarme", s?.rapidHeatOn, phase = phase("rapid") { it == Command.QUICK_HEAT.label || it == acOff }) {
            send("rapid", if (it) Command.QUICK_HEAT else Command.AC_OFF)
        }
        SwitchRow("Speilvarme", s?.mirrorHeatOn, phase = phase("mirror") { it == Command.MIRROR_HEAT_ON.label || it == Command.MIRROR_HEAT_OFF.label }) {
            send("mirror", if (it) Command.MIRROR_HEAT_ON else Command.MIRROR_HEAT_OFF)
        }
        ActionRow("Hurtigkjøling", "Start", phase = phase("cool") { it == Command.QUICK_COOL.label }) { send("cool", Command.QUICK_COOL) }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(C.Card).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = C.On)
    }
}

/**
 * Tap to step the level (off → 1 → 2 → 3 → off). Taps are counted on the phone first, and one
 * command with the chosen level is sent once the taps have stopped, so three quick taps give
 * level 3 without waiting for the car between each tap.
 */
@Composable
private fun HeatTile(icon: ImageVector, label: String, level: Int, max: Int, cmdPhase: CmdPhase, modifier: Modifier, onSet: (Int) -> Unit) {
    val locked = LocalCarBusy.current
    // Level picked by taps that have not been sent yet; null when nothing is waiting.
    var pending by remember { mutableStateOf<Int?>(null) }
    var taps by remember { mutableIntStateOf(0) }
    // Level that was sent and is waiting for the car's answer, so the dots do not jump back meanwhile.
    var sent by remember { mutableStateOf<Int?>(null) }
    val lockedNow by rememberUpdatedState(locked)
    val levelNow by rememberUpdatedState(level)
    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        delay(1200)
        // Another command (e.g. the other seat) may still be running: send ours right after it.
        while (lockedNow) delay(300)
        val want = pending
        if (want != null && want != levelNow) { sent = want; onSet(want) }
        pending = null
    }
    LaunchedEffect(sent) {
        if (sent == null) return@LaunchedEffect
        delay(1000)
        while (lockedNow) delay(300)
        sent = null
    }
    val shown = pending ?: sent ?: level
    val on = shown > 0
    // Blue from the first tap (taps waiting to be sent count as sent), green when the car has answered.
    val phase = if (pending != null && cmdPhase != CmdPhase.Sent) CmdPhase.Sent else cmdPhase
    Column(
        modifier.lockedLook(locked && pending == null && phase == CmdPhase.Idle).clip(RoundedCornerShape(18.dp)).background(C.Card).background(cmdBackground(phase))
            .clickable(enabled = !locked || pending != null) {
                pending = if (shown >= max) 0 else shown + 1
                taps++
            }.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, label, tint = cmdTint(phase, if (on) C.Heat else C.Sub), modifier = Modifier.size(26.dp))
        Text(label, fontSize = 13.sp, color = cmdColor(phase, if (on) C.On else C.Sub))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(max) { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(if (i < shown) C.Heat else C.CardHigh)) }
        }
    }
}

// ---------------------------------------------------------------- Location

@Composable
fun LocationScreen(state: UiState, onBack: () -> Unit) {
    val s = state.status
    val context = LocalContext.current
    val lat = s?.latitude; val lon = s?.longitude
    val address by produceState<String?>(null, lat, lon) {
        value = if (lat == null || lon == null) null else withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale("nb", "NO")).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { a ->
                    listOfNotNull(a.thoroughfare?.let { t -> listOfNotNull(t, a.subThoroughfare).joinToString(" ") }, a.locality).joinToString(", ")
                }
            }.getOrNull()
        }
    }
    DetailPage("Posisjon", onBack) {
        if (lat == null || lon == null) {
            Text("Posisjonen er ikke tilgjengelig.", color = C.Sub, modifier = Modifier.padding(top = 16.dp))
            return@DetailPage
        }
        Text(address ?: "%.5f, %.5f".format(Locale.US, lat, lon), fontSize = 22.sp, fontWeight = FontWeight.Medium, color = C.On, modifier = Modifier.padding(top = 16.dp))
        Text("Oppdatert ${ago(s.collectedAtMillis ?: state.lastFetchMillis)}", color = C.Sub, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(28.dp))
        BigButton("Åpne i kart") {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(Bilen)")))
        }
        Spacer(Modifier.height(10.dp))
        BigButton("Veibeskrivelse", primary = false) {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lon&mode=w")))
        }
    }
}

// ---------------------------------------------------------------- Security

@Composable
fun SecurityScreen(state: UiState, vm: CarViewModel, confirmer: Confirmer, onBack: () -> Unit) {
    val s = state.status
    fun busyWith(vararg c: Command) = c.any { it.label == state.busy }
    fun phaseFor(vararg c: Command) = state.phaseOf(*c)
    val tailgate = ImageVector.vectorResource(R.drawable.ic_tailgate)
    val window = ImageVector.vectorResource(R.drawable.ic_window)
    DetailPage("Sikkerhet", onBack) {
        Spacer(Modifier.height(12.dp))
        val locked = s?.locked != false
        TileRow {
            Tile(if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen, "Lås", when (s?.locked) { true -> "Låst"; false -> "Åpen"; null -> null },
                active = s?.locked == true, phase = phaseFor(Command.LOCK, Command.UNLOCK), modifier = Modifier.weight(1f)) {
                if (locked) confirmer.confirm(Command.UNLOCK.label) { vm.send(Command.UNLOCK) } else vm.send(Command.LOCK)
            }
            Tile(Icons.Outlined.Videocam, "Vaktmodus", when (s?.sentryMode) { true -> "På"; false -> "Av"; null -> null },
                active = s?.sentryMode == true, phase = phaseFor(Command.SENTRY_ON, Command.SENTRY_OFF), modifier = Modifier.weight(1f)) {
                vm.send(if (s?.sentryMode == true) Command.SENTRY_OFF else Command.SENTRY_ON)
            }
        }
        val windowsOpen = s?.windowsOpen?.isNotEmpty() == true
        TileRow {
            Tile(window, "Vinduer", s?.let { if (windowsOpen) "Åpne" else "Lukket" }, active = windowsOpen,
                phase = phaseFor(Command.WINDOWS_OPEN, Command.WINDOWS_CLOSE), modifier = Modifier.weight(1f)) {
                if (windowsOpen) vm.send(Command.WINDOWS_CLOSE) else confirmer.confirm(Command.WINDOWS_OPEN.label) { vm.send(Command.WINDOWS_OPEN) }
            }
            Tile(tailgate, "Bakluke", s?.let { if (it.tailgateOpen) "Åpen" else "Lukket" }, active = s?.tailgateOpen == true,
                phase = phaseFor(Command.TRUNK_OPEN, Command.TRUNK_CLOSE), modifier = Modifier.weight(1f)) {
                if (s?.tailgateOpen == true) vm.send(Command.TRUNK_CLOSE) else confirmer.confirm(Command.TRUNK_OPEN.label) { vm.send(Command.TRUNK_OPEN) }
            }
        }
        val isShade = { l: String -> l == Command.SUNSHADE_OPEN.label || l == Command.SUNSHADE_CLOSE.label || l.startsWith("Solskjerm til") }
        SunshadeCard(s?.sunshadeLevel, state.phaseOf(isShade), state.busy?.let(isShade) == true) { level ->
            vm.send(Command.sunshade(level))
        }
        Spacer(Modifier.height(12.dp))

        SectionLabel("Status")
        StatusLine(Icons.Outlined.SensorDoor, "Dører", s?.doorsOpen?.let { if (it.isEmpty()) "Lukket" else it.joinToString() })
        StatusLine(window, "Vinduer", s?.windowsOpen?.let { if (it.isEmpty()) "Lukket" else it.joinToString() })
        StatusLine(tailgate, "Bakluke", s?.let { if (it.tailgateOpen) "Åpen" else "Lukket" })
        Spacer(Modifier.height(32.dp))
    }
}

/**
 * Sunshade position as a picture of the glass roof (the shade slides in from the front)
 * plus a slider in steps of 10 %. The picture shows what the car last reported; the slider
 * is where you want it. Lifting the finger sends the command.
 */
@Composable
private fun SunshadeCard(level: Int?, phase: CmdPhase, busy: Boolean, onSet: (Int) -> Unit) {
    val locked = LocalCarBusy.current && !busy
    var target by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(busy, level) { if (!busy) target = null }
    val shown = target ?: (level ?: 0).toFloat()
    val anim by animateFloatAsState((level ?: 0) / 10f, tween(900), label = "shade")
    Column(Modifier.fillMaxWidth().lockedLook(locked).clip(RoundedCornerShape(18.dp)).background(C.Card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.CenterStart) {
                Icon(Icons.Outlined.WbSunny, null, tint = cmdTint(phase, if (level == 0) C.Accent else C.On), modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text("Solskjerm", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = C.On, modifier = Modifier.weight(1f))
            Text(
                when {
                    phase == CmdPhase.Sent -> "Sender …"
                    busy -> "Flytter …"
                    level == null -> "–"
                    level == 0 -> "Lukket"
                    level >= 10 -> "Helt åpen"
                    else -> "${level * 10} % åpen"
                },
                fontSize = 13.sp, color = cmdTint(phase, if (level == 0 && !busy) C.Accent else C.Sub),
            )
        }
        Spacer(Modifier.height(14.dp))
        // The glass roof seen from above, front to the left. Open part shows sky, closed part the pleated shade.
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val r = CornerRadius(14.dp.toPx())
            val openW = size.width * anim
            drawRoundRect(C.CardHigh, cornerRadius = r)
            clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), r)) }) {
                drawRect(Brush.horizontalGradient(listOf(Color(0xFF2B4A6F), Color(0xFF4F86B8))), size = Size(openW, size.height))
                val step = 7.dp.toPx()
                var x = openW + step / 2
                while (x < size.width) {
                    drawLine(C.Line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
                    x += step
                }
                if (anim > 0f && anim < 1f) drawLine(C.Sub, Offset(openW, 0f), Offset(openW, size.height), strokeWidth = 3.dp.toPx())
            }
            drawRoundRect(C.Line, cornerRadius = r, style = Stroke(1.dp.toPx()))
        }
        Spacer(Modifier.height(6.dp))
        Slider(
            value = shown,
            onValueChange = { target = it },
            onValueChangeFinished = { val l = shown.roundToInt(); if (l != level) onSet(l) else target = null },
            valueRange = 0f..10f, steps = 9, enabled = !busy && !locked && level != null,
            colors = SliderDefaults.colors(
                thumbColor = C.On, activeTrackColor = cmdTint(phase, C.Accent), inactiveTrackColor = C.CardHigh,
                activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
                disabledThumbColor = C.Sub, disabledActiveTrackColor = cmdTint(phase, C.Faint), disabledInactiveTrackColor = C.CardHigh,
            ),
        )
        Row(Modifier.fillMaxWidth()) {
            Text("Lukket", fontSize = 12.sp, color = C.Faint, modifier = Modifier.weight(1f))
            if (target != null) Text("${shown.roundToInt() * 10} %", fontSize = 12.sp, color = C.On)
            Spacer(Modifier.weight(1f))
            Text("Åpen", fontSize = 12.sp, color = C.Faint)
        }
    }
}

@Composable
private fun StatusLine(icon: ImageVector?, label: String, value: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = C.Sub, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(14.dp)) }
        Text(label, color = C.Sub, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value ?: "–", color = C.On, fontSize = 15.sp)
    }
}

// ---------------------------------------------------------------- Car

@Composable
fun CarScreen(state: UiState, vm: CarViewModel, onBack: () -> Unit) {
    val s = state.status
    val busy = state.busy
    DetailPage("Bil", onBack) {
        Spacer(Modifier.height(12.dp))
        StatStrip(
            (s?.odometerKm?.let { "%,d".format(it).replace(',', ' ') } ?: "–") to "km",
            (s?.batteryTempC?.let { "$it°" } ?: "–") to "Batteri",
            (s?.interiorTemp?.let { "${fmt1(it)}°" } ?: "–") to "Inne",
        )
        SectionLabel("Batteri")
        val heat = ImageVector.vectorResource(R.drawable.ic_battery_heat)
        TileRow {
            Tile(heat, "Forvarm batteri", "Start", phase = state.phaseOf(Command.BATTERY_PREHEAT_ON), modifier = Modifier.weight(1f)) { vm.send(Command.BATTERY_PREHEAT_ON) }
            Tile(heat, "Forvarm batteri", "Stopp", phase = state.phaseOf(Command.BATTERY_PREHEAT_OFF), modifier = Modifier.weight(1f)) { vm.send(Command.BATTERY_PREHEAT_OFF) }
        }
        SectionLabel("Dekktrykk (bar)")
        val t = s?.tires
        fun bar(k: Int?) = k?.let { "%.1f".format(Locale("nb", "NO"), it / 100.0) } ?: "–"
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row { TireValue("Venstre foran", bar(t?.flKpa), Modifier.weight(1f)); TireValue("Høyre foran", bar(t?.frKpa), Modifier.weight(1f)) }
            Row { TireValue("Venstre bak", bar(t?.rlKpa), Modifier.weight(1f)); TireValue("Høyre bak", bar(t?.rrKpa), Modifier.weight(1f)) }
        }
        if (t?.allOk == false) Text("Sjekk dekktrykket", color = C.Warn, modifier = Modifier.padding(top = 10.dp))
        SectionLabel("Bil")
        StatusLine(null, "Modell", state.vehicle?.carType?.uppercase())
        StatusLine(null, "Skilt", state.vehicle?.plateNumber)
        StatusLine(null, "VIN", state.vehicle?.vin)
        StatusLine(null, "Oppdatert", stamp(s?.collectedAtMillis ?: state.lastFetchMillis))
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun TireValue(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Light, color = C.On)
        Text(label, fontSize = 12.sp, color = C.Sub)
    }
}

// ---------------------------------------------------------------- Settings

@Composable
fun SettingsScreen(state: UiState, vm: CarViewModel, onBack: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    DetailPage("Innstillinger", onBack) {
        if (state.vehicles.size > 1) {
            SectionLabel("Bil")
            state.vehicles.forEach { v ->
                ActionRow(v.displayName, if (v.vin == state.vehicle?.vin) "Valgt" else "Velg") { vm.selectVehicle(v) }
            }
        }
        SectionLabel(if (state.hasPin) "PIN-kode (lagret)" else "PIN-kode")
        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, singleLine = true, placeholder = { Text("Ny PIN-kode") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        BigButton("Lagre PIN", primary = false) { if (pin.length >= 4) { vm.updatePin(pin); pin = "" } }

        SectionLabel("Varsler")
        DoorAlertRow()

        SectionLabel("Bluetooth-nøkkel")
        ActionRow("Start nøkkelen i bilen på nytt", "Start", phase = state.phaseOf(Command.BLE_KEY_RESTART)) { vm.send(Command.BLE_KEY_RESTART) }

        Spacer(Modifier.height(32.dp))
        BigButton("Logg ut", primary = false, onClick = vm::logout)
        Text("Leapy er uoffisiell og ikke laget av Leapmotor.", color = C.Faint, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 32.dp), textAlign = TextAlign.Center)
    }
}


/** On/off for the "door open for 15 minutes" notification. Turning it on asks for notification permission if needed. */
@Composable
private fun DoorAlertRow() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(DoorAlerts.enabled(ctx) && DoorAlerts.canNotify(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        DoorAlerts.setEnabled(ctx, granted); on = granted
    }
    ActionRow("Varsle hvis en dør står åpen i 15 min", if (on) "På" else "Av") {
        when {
            on -> { DoorAlerts.setEnabled(ctx, false); on = false }
            Build.VERSION.SDK_INT >= 33 && !DoorAlerts.canNotify(ctx) -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> { DoorAlerts.setEnabled(ctx, true); on = true }
        }
    }
}
