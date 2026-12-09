package no.leapy.app.ui

import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.EvStation
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import no.leapy.app.CarViewModel
import no.leapy.app.R
import no.leapy.app.UiState
import no.leapy.core.CarStatus
import no.leapy.core.ChargeState
import no.leapy.core.Command
import no.leapy.core.ShareInvitation

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(state: UiState, vm: CarViewModel, confirmer: Confirmer, go: (Page) -> Unit) {
    val s = state.status
    var editing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = editing) { editing = false }

    PullToRefreshBox(isRefreshing = false, onRefresh = { vm.pullRefresh() }, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState(), enabled = !editing).padding(horizontal = 20.dp)) {
            // Name, state and battery
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Image(
                        painterResource(R.drawable.leapy_wordmark),
                        contentDescription = "Leapy",
                        modifier = Modifier.padding(top = 6.dp).height(26.dp),
                    )
                    Text(state.vehicle?.displayName ?: "Leapmotor", fontSize = 13.sp, color = Color.White, modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        s?.soc?.let { soc -> BatteryGlyph(soc, s.isCharging); Spacer(Modifier.width(10.dp)) }
                        Text(headline(s), fontSize = 14.sp, color = C.Sub)
                    }
                    FreshnessLine(state, onWake = { vm.wakeCar() })
                }
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { go(Page.SETTINGS) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Settings, "Innstillinger", tint = C.Sub)
                }
            }

            // Car picture from Leapmotor; tap it to pick its colour
            var picking by remember { mutableStateOf(false) }
            CarPicture(state, onTap = { picking = true })
            if (picking) CarColorSheet(state, vm) { picking = false }

            // Battery and charging
            ChargePanel(state, vm)

            // Quick actions (long-press to rearrange)
            Spacer(Modifier.height(14.dp))
            QuickBar(
                items = QuickItem.from(state.quickItems),
                editing = editing,
                onEditingChange = { editing = it },
                onChange = { l -> vm.setQuickItems(l.map { it.name }) },
            ) { quickSpec(it, state, vm, confirmer) }

            // Areas
            Spacer(Modifier.height(8.dp))
            NavRow(Icons.Outlined.Thermostat, "Klima", climateLine(s)) { go(Page.CLIMATE) }
            NavRow(Icons.Outlined.NearMe, "Posisjon", if (s?.latitude != null) "Vis i kart" else null) { go(Page.LOCATION) }
            NavRow(Icons.Outlined.Shield, "Sikkerhet", securityLine(s)) { go(Page.SECURITY) }
            NavRow(Icons.Outlined.DirectionsCar, "Bil", carLine(s)) { go(Page.CAR) }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun quickSpec(item: QuickItem, state: UiState, vm: CarViewModel, confirmer: Confirmer): QuickSpec {
    val s = state.status
    fun cmd(c: Command) { if (sensitive(c)) confirmer.confirm(c.label) { vm.send(c) } else vm.send(c) }

    /**
     * Text under the icon. White/idle: [idle]. Blue: what the car is doing for the command that was sent.
     * Green: the result. Red: "Feilet".
     */
    fun spec(
        icon: ImageVector, description: String, active: Boolean, idle: String, vararg texts: Triple<Command, String, String>,
        moving: Boolean = false, onClick: () -> Unit,
    ): QuickSpec {
        val cmds = texts.map { it.first }.toTypedArray()
        val phase = state.phaseOf(*cmds)
        val t = state.activeOf(*cmds)?.let { c -> texts.first { it.first == c } }
        val caption = when (phase) {
            CmdPhase.Sent -> t?.second ?: idle
            CmdPhase.Confirmed -> t?.third ?: idle
            CmdPhase.Failed -> "Feilet"
            CmdPhase.Idle -> idle
        }
        return QuickSpec(icon, description, active = active, phase = phase, caption = caption, moving = moving, onClick = onClick)
    }

    return when (item) {
        QuickItem.LOCK -> {
            val locked = s?.locked != false
            spec(
                if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen, if (locked) "Lås opp" else "Lås", locked,
                when (s?.locked) { true -> "Låst"; false -> "Ulåst"; null -> "Lås" },
                Triple(Command.LOCK, "Låser", "Låst"), Triple(Command.UNLOCK, "Låser opp", "Låst opp"),
            ) { cmd(if (locked) Command.UNLOCK else Command.LOCK) }
        }
        QuickItem.CLIMATE -> {
            val on = s?.acOn == true
            // Every climate start command has a label starting with "Klima " plus the temperature.
            val startLabel = state.sending.plus(state.confirmed).plus(state.failed).firstOrNull { it.startsWith("Klima") && it != Command.AC_OFF.label }
            val start = Command(startLabel ?: "Klima på", "170", "")
            spec(
                Icons.Outlined.Air, "Klima", on, if (on) "Klima aktivert" else "Klima",
                Triple(start, "Klima aktiveres", "Klima aktivert"), Triple(Command.AC_OFF, "Klima deaktiveres", "Klima deaktivert"),
                moving = on,
            ) {
                if (on) vm.send(Command.AC_OFF)
                else vm.startClimate(defaultMode(s?.interiorTemp, state.climateTemp), state.climateTemp, 4)
            }
        }
        QuickItem.TAILGATE -> {
            val open = s?.tailgateOpen == true
            spec(
                ImageVector.vectorResource(R.drawable.ic_tailgate), if (open) "Lukk bakluke" else "Åpne bakluke", open,
                if (open) "Åpen" else "Lukket",
                Triple(Command.TRUNK_OPEN, "Bakluke åpner", "Åpen"), Triple(Command.TRUNK_CLOSE, "Bakluke lukker", "Lukket"),
            ) { cmd(if (open) Command.TRUNK_CLOSE else Command.TRUNK_OPEN) }
        }
        QuickItem.CHARGE_PORT -> {
            val plugged = s?.pluggedIn == true
            spec(
                Icons.Outlined.EvStation, "Frigjør ladekabel", plugged,
                when (s?.pluggedIn) { true -> "Tilkoblet"; false -> "Frakoblet"; null -> "Ladekabel" },
                Triple(Command.UNLOCK_CHARGER, "Frigjør kabel", "Kabel frigjort"),
            ) { cmd(Command.UNLOCK_CHARGER) }
        }
        QuickItem.FIND -> spec(Icons.Outlined.Campaign, "Finn bilen", false, "Finn bilen",
            Triple(Command.FIND_CAR, "Finner bilen", "Bilen blinker")) { vm.send(Command.FIND_CAR) }
        QuickItem.SENTRY -> {
            val on = s?.sentryMode == true
            spec(
                Icons.Outlined.Videocam, "Vaktmodus", on, if (on) "Vaktmodus på" else "Vaktmodus",
                Triple(Command.SENTRY_ON, "Vaktmodus slås på", "Vaktmodus på"), Triple(Command.SENTRY_OFF, "Vaktmodus slås av", "Vaktmodus av"),
            ) { vm.send(if (on) Command.SENTRY_OFF else Command.SENTRY_ON) }
        }
        QuickItem.PREHEAT -> spec(ImageVector.vectorResource(R.drawable.ic_battery_heat), "Forvarm batteri", false, "Forvarm",
            Triple(Command.BATTERY_PREHEAT_ON, "Starter forvarming", "Forvarmer")) { vm.send(Command.BATTERY_PREHEAT_ON) }
        QuickItem.CHARGE -> {
            val charging = s?.isCharging == true
            spec(
                Icons.Outlined.BatteryChargingFull, if (charging) "Stopp lading" else "Start lading", charging,
                if (charging) "Lader" else "Lading",
                Triple(Command.CHARGE_START, "Starter lading", "Lader"), Triple(Command.CHARGE_STOP, "Stopper lading", "Lading stoppet"),
            ) { vm.send(if (charging) Command.CHARGE_STOP else Command.CHARGE_START) }
        }
        QuickItem.SUNSHADE -> {
            val open = (s?.sunshadePct ?: 0) > 0
            spec(
                Icons.Outlined.WbSunny, if (open) "Lukk solskjerm" else "Åpne solskjerm", open,
                when { s?.sunshadePct == null -> "Solskjerm"; open -> "Åpen"; else -> "Lukket" },
                Triple(Command.SUNSHADE_OPEN, "Solskjerm åpner", "Åpen"), Triple(Command.SUNSHADE_CLOSE, "Solskjerm lukker", "Lukket"),
            ) { vm.send(if (open) Command.SUNSHADE_CLOSE else Command.SUNSHADE_OPEN) }
        }
        QuickItem.WINDOWS -> {
            val open = s?.windowsOpen?.isNotEmpty() == true
            spec(
                ImageVector.vectorResource(R.drawable.ic_window), if (open) "Lukk vinduer" else "Åpne vinduer", open,
                if (open) "Åpne" else "Lukket",
                Triple(Command.WINDOWS_OPEN, "Vinduer åpner", "Åpne"), Triple(Command.WINDOWS_CLOSE, "Vinduer lukker", "Lukket"),
            ) { cmd(if (open) Command.WINDOWS_CLOSE else Command.WINDOWS_OPEN) }
        }
    }
}

/** Leapmotor's picture of the car in its current state, in the colour picked under Bilfarge. */
@Composable
fun CarPicture(state: UiState, onTap: (() -> Unit)? = null) {
    val pkg = state.carImage ?: run { Spacer(Modifier.height(28.dp)); return }
    val s = state.status
    // Cycle the charging animation frames while charging.
    var frame by remember { mutableIntStateOf(2) }
    val animate = s?.isCharging == true && pkg.chargeFrameCount > 1
    LaunchedEffect(animate) {
        while (animate) { delay(160); frame = if (frame >= 15) 2 else frame + 1 }
    }
    val color = state.carColor
    val bitmap = remember(pkg, s, if (animate) frame else 0, color) { pkg.compose(s, if (animate) frame else null, color)?.asImageBitmap() }
    if (bitmap != null) {
        Image(
            bitmap, contentDescription = "Bilen din",
            modifier = Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height)
                .then(if (onTap != null) Modifier.pointerInput(onTap) { detectTapGestures { onTap() } } else Modifier)
                .padding(vertical = 8.dp),
            contentScale = ContentScale.Fit,
        )
    }
}

/** Battery outline filled to the charge level, with the percentage inside. */
@Composable
fun BatteryGlyph(soc: Int, charging: Boolean) {
    val fill = when { charging -> C.Accent; soc <= 15 -> C.Danger; else -> C.Sub }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(40.dp).height(20.dp).border(1.5.dp, C.Sub, RoundedCornerShape(5.dp)).padding(2.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(soc.coerceIn(0, 100) / 100f)
                .clip(RoundedCornerShape(3.dp)).background(fill.copy(alpha = 0.45f)))
            Text("$soc", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = C.On)
        }
        Box(Modifier.padding(start = 1.dp).width(2.dp).height(7.dp).clip(RoundedCornerShape(1.dp)).background(C.Sub))
    }
}

fun defaultMode(inside: Double?, target: Int) =
    if (inside != null && inside > target + 1) Command.Companion.ClimateMode.COOL else Command.Companion.ClimateMode.HEAT

private fun headline(s: CarStatus?): String = when {
    s == null -> ""
    s.driving -> "Kjører"
    s.isCharging -> "Lader" + if (s.locked == true) " · Låst" else ""
    else -> "Parkert" + when (s.locked) { true -> " · Låst"; false -> " · Ulåst"; null -> "" }
}

private fun climateLine(s: CarStatus?): String? = s?.let {
    listOfNotNull(if (it.acOn == true) "På" + (it.acSetting?.let { t -> " · ${fmt1(t)}°" } ?: "") else "Av",
        it.interiorTemp?.let { t -> "${fmt1(t)}° inne" }).joinToString(" · ")
}

fun chargeLine(s: CarStatus?): String? = s?.let {
    when (it.chargeState) {
        ChargeState.CHARGING -> listOfNotNull("Lader", it.chargingPowerKw?.takeIf { p -> p > 0 }?.let { p -> "%.1f kW".format(p) },
            it.chargeRemainMin?.takeIf { m -> m > 0 }?.let(::hm)).joinToString(" · ")
        ChargeState.FINISHED -> "Ferdig ladet"
        ChargeState.PAUSED -> "Pause"
        ChargeState.ERROR -> "Feil ved lading"
        else -> if (it.pluggedIn == true) "Kabel tilkoblet" else "Ikke tilkoblet"
    }
}

private fun securityLine(s: CarStatus?): String? = s?.let {
    when {
        it.doorsOpen.isNotEmpty() -> "Åpen: " + it.doorsOpen.joinToString()
        it.windowsOpen.isNotEmpty() -> "Vinduer åpne"
        else -> "Alt lukket" + if (it.sentryMode == true) " · Vaktmodus på" else ""
    }
}

private fun carLine(s: CarStatus?): String? = s?.let {
    listOfNotNull(it.odometerKm?.let { km -> "%,d km".format(km).replace(',', ' ') },
        when (it.tires.allOk) { true -> "Dekktrykk OK"; false -> "Sjekk dekktrykk"; null -> null }).joinToString(" · ")
}

@Composable
fun InvitationScreen(invitations: List<ShareInvitation>, onAccept: (ShareInvitation) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Bil delt med deg", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = C.On)
        invitations.forEach { inv ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card).padding(16.dp)) {
                Text(inv.carType?.uppercase()?.let { "Leapmotor $it" } ?: "Leapmotor", fontSize = 16.sp, color = C.On)
                inv.ownerNickname?.let { Text("Fra $it", color = C.Sub) }
                Spacer(Modifier.height(12.dp))
                BigButton("Godta") { onAccept(inv) }
            }
        }
    }
}

@Composable
fun NoCarScreen(onRetry: () -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Ingen bil", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = C.On)
        Text("Del bilen til denne kontoen fra Leapmotor-appen.", color = C.Sub)
        BigButton("Prøv igjen", onClick = onRetry)
        TextButton(onClick = onLogout) { Text("Logg ut", color = C.Sub) }
    }
}


// ---------------------------------------------------------------- Charging panel

private const val MIN_LIMIT = 20

/** Battery %, range, charge bar with a draggable limit, and the charging state. */
@Composable
private fun ChargePanel(state: UiState, vm: CarViewModel) {
    val s = state.status
    var dragging by remember { mutableStateOf<Int?>(null) }
    var committed by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(s?.chargeLimit) { if (s?.chargeLimit == committed) committed = null }
    LaunchedEffect(state.error) { if (state.error != null) committed = null }
    val limit = dragging ?: committed ?: s?.chargeLimit

    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
        LiveSoc(s, state.lastFetchMillis)
        s?.rangeKm?.let { Text("$it km", fontSize = 22.sp, color = C.Sub, modifier = Modifier.padding(start = 10.dp, bottom = 10.dp)) }
        Spacer(Modifier.weight(1f))
        if (s?.pluggedIn == true || s?.isCharging == true) {
            val charging = s.isCharging
            val phase = state.phaseOf(Command.CHARGE_START, Command.CHARGE_STOP)
            CmdPill(if (charging) "Stopp" else "Start", phase, modifier = Modifier.padding(bottom = 12.dp)) {
                vm.send(if (charging) Command.CHARGE_STOP else Command.CHARGE_START)
            }
        }
    }
    val limitPhase = state.phaseOf { it.startsWith("Ladegrense") }
    LimitBar(
        soc = s?.soc ?: 0, limit = limit, charging = s?.isCharging == true, phase = limitPhase,
        onChange = { dragging = it },
        onCommit = { v ->
            dragging = null
            if (v != s?.chargeLimit) { committed = v; vm.setChargeLimit(v) }
        },
    )
    Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Text(chargeLine(s) ?: "", fontSize = 13.sp, color = C.Sub, modifier = Modifier.weight(1f))
        limit?.let { Text("Grense $it %", fontSize = 13.sp, color = cmdColor(limitPhase, if (dragging != null) C.On else C.Sub)) }
    }
}

/**
 * Battery percentage. While charging it shows two decimals that keep counting up between status
 * updates, estimated from the charging power (like fast-charging phones do).
 */
@Composable
private fun LiveSoc(s: CarStatus?, fetchedAt: Long?) {
    val base = s?.preciseSoc ?: s?.soc?.toDouble()
    if (s == null || base == null) { Text("–", fontSize = 56.sp, fontWeight = FontWeight.Light, color = C.On); return }
    val charging = s.isCharging && (s.chargingPowerKw ?: 0.0) > 0
    if (!charging) {
        Text("${s.soc ?: base.toInt()} %", fontSize = 56.sp, fontWeight = FontWeight.Light, color = C.On, letterSpacing = (-1.5).sp)
        return
    }
    val capacityKwh = s.remainingKwh?.takeIf { it > 0 && base > 5 }?.let { it / (base / 100.0) } ?: 69.9
    val pctPerMs = (s.chargingPowerKw ?: 0.0) / capacityKwh * 100.0 / 3_600_000.0
    val cap = (s.chargeLimit ?: 100).toDouble()
    var shown by remember { mutableDoubleStateOf(base) }
    LaunchedEffect(base, fetchedAt) {
        val start = fetchedAt ?: System.currentTimeMillis()
        // Never jump backwards by a small amount; snap only on a real correction.
        if (base > shown || shown - base > 0.5) shown = base
        while (true) {
            val est = (base + pctPerMs * (System.currentTimeMillis() - start)).coerceAtMost(cap)
            if (est > shown) shown = est
            delay(100)
        }
    }
    Text("%.2f %%".format(Locale("nb", "NO"), shown), fontSize = 56.sp, fontWeight = FontWeight.Light, color = C.On, letterSpacing = (-1.5).sp)
}

/** Charge bar. Drag sideways to set the charge limit (1 % steps); marks at 80 and 90 %. */
@Composable
private fun LimitBar(soc: Int, limit: Int?, charging: Boolean, phase: CmdPhase, onChange: (Int) -> Unit, onCommit: (Int) -> Unit) {
    val handle = cmdTint(phase, Color.White)
    val haptic = LocalHapticFeedback.current
    val change by rememberUpdatedState(onChange)
    val commit by rememberUpdatedState(onCommit)
    var widthPx by remember { mutableFloatStateOf(1f) }
    var last by remember { mutableIntStateOf(-1) }
    fun valueAt(x: Float) = (x / widthPx * 100f).roundToInt().coerceIn(MIN_LIMIT, 100)
    fun update(v: Int) {
        if (v == last) return
        last = v
        haptic.performHapticFeedback(if (v == 80 || v == 90 || v == 100) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        change(v)
    }
    val fillColor = if (charging) C.Accent else C.On
    val locked = LocalCarBusy.current
    Canvas(
        Modifier.fillMaxWidth().height(40.dp).lockedLook(locked).onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(locked) {
                if (locked) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { update(valueAt(it.x)) },
                    onDragEnd = { if (last >= 0) commit(last); last = -1 },
                    onDragCancel = { if (last >= 0) commit(last); last = -1 },
                ) { ch, _ -> ch.consume(); update(valueAt(ch.position.x)) }
            },
    ) {
        val h = 10.dp.toPx()
        val cy = size.height / 2
        val r = CornerRadius(h / 2, h / 2)
        drawRoundRect(C.Card, Offset(0f, cy - h / 2), Size(size.width, h), r)
        val fw = size.width * soc.coerceIn(0, 100) / 100f
        if (fw > 0) drawRoundRect(fillColor, Offset(0f, cy - h / 2), Size(fw, h), r)
        // Marks at 80 and 90 %
        for (m in listOf(80, 90)) {
            val x = size.width * m / 100f
            drawLine(C.Sub, Offset(x, cy - h / 2 - 5.dp.toPx()), Offset(x, cy + h / 2 + 5.dp.toPx()), strokeWidth = 1.5.dp.toPx())
        }
        // Limit handle
        if (limit != null && limit in 1..100) {
            val w = 4.dp.toPx(); val hh = 26.dp.toPx()
            val x = (size.width * limit / 100f - w / 2).coerceIn(0f, size.width - w)
            drawRoundRect(handle, Offset(x, cy - hh / 2), Size(w, hh), CornerRadius(w / 2, w / 2))
        }
    }
}
