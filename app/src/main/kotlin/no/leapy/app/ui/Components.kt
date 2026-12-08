package no.leapy.app.ui

import androidx.compose.animation.animateColorAsState
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.leapy.app.UiState
import no.leapy.core.Command

/**
 * Where a control's command is: [Sent] = on its way to the car (blue), [Confirmed] = the car answered
 * (green for a few seconds), [Failed] = it did not work (red for a few seconds).
 */
enum class CmdPhase { Idle, Sent, Confirmed, Failed }

/** Phase of the command with one of these labels. */
fun UiState.phaseOf(vararg labels: String): CmdPhase = phaseOf { it in labels }

fun UiState.phaseOf(vararg cmds: Command): CmdPhase = phaseOf { l -> cmds.any { it.label == l } }

fun UiState.phaseOf(match: (String) -> Boolean): CmdPhase = when {
    failed.any(match) -> CmdPhase.Failed
    confirmed.any(match) -> CmdPhase.Confirmed
    sending.any(match) -> CmdPhase.Sent
    else -> CmdPhase.Idle
}

/** Which of these commands is running or just finished, so a caption can say "opens" or "closes". */
fun UiState.activeOf(vararg cmds: Command): Command? =
    cmds.firstOrNull { it.label in failed || it.label in confirmed || it.label in sending }

/** The colour a control takes for its command phase, or [idle] when nothing is going on. */
fun cmdColor(phase: CmdPhase, idle: Color): Color = when (phase) {
    CmdPhase.Sent -> C.Sent
    CmdPhase.Confirmed -> C.Accent
    CmdPhase.Failed -> C.Danger
    CmdPhase.Idle -> idle
}

/** Animated [cmdColor], with a gentle pulse while the car has not answered yet. */
@Composable
fun cmdTint(phase: CmdPhase, idle: Color): Color {
    val c by animateColorAsState(cmdColor(phase, idle), label = "cmdTint")
    if (phase != CmdPhase.Sent) return c
    val pulse by rememberInfiniteTransition(label = "pulse")
        .animateFloat(1f, 0.45f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "pulseAlpha")
    return c.copy(alpha = pulse)
}

/** Text/icon colour on top of a filled [cmdColor] background. */
fun onCmd(phase: CmdPhase, idle: Color): Color = when (phase) {
    CmdPhase.Idle -> idle
    CmdPhase.Sent -> Color.White
    else -> C.Bg
}

/** Soft background behind an icon while its command runs or has just finished. */
@Composable
fun cmdBackground(phase: CmdPhase, idle: Color = Color.Transparent): Color {
    val c by animateColorAsState(if (phase == CmdPhase.Idle) idle else cmdColor(phase, idle).copy(alpha = 0.16f), label = "cmdBg")
    return c
}

/** Locks other controls while a command runs. Always false now: Torben wants every control usable. */
val LocalCarBusy = compositionLocalOf { false }

/** Dims a control that is locked because another command is running. */
fun Modifier.lockedLook(locked: Boolean) = if (locked) alpha(0.35f) else this

/** Pull down from the top of a page to fetch fresh status; provided by LeapyApp. */
class PullRefresh(val refreshing: Boolean, val onRefresh: () -> Unit)
val LocalPullRefresh = androidx.compose.runtime.compositionLocalOf<PullRefresh?> { null }

/** Scrollable detail page with a back arrow and title; pull down to refresh. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DetailPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = "Tilbake", tint = C.On)
            }
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = C.On)
        }
        val pull = LocalPullRefresh.current
        val body: @Composable () -> Unit = {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                content = content,
            )
        }
        if (pull == null) body()
        else androidx.compose.material3.pulltorefresh.PullToRefreshBox(isRefreshing = pull.refreshing, onRefresh = pull.onRefresh, modifier = Modifier.fillMaxSize()) { body() }
    }
}

/**
 * Round quick action (Tesla style). The icon turns blue while the command is on its way, green when
 * the car has answered (red if it failed). [caption] is a short state text under the icon;
 * [onLongClick] starts editing the row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickAction(
    icon: ImageVector, description: String, active: Boolean = false, busy: Boolean = false,
    caption: String? = null, enabled: Boolean = true, moving: Boolean = false, onLongClick: (() -> Unit)? = null,
    phase: CmdPhase = if (busy) CmdPhase.Sent else CmdPhase.Idle, onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val idle by animateColorAsState(if (active) C.Accent else C.On, label = "tint")
    val tint = cmdTint(phase, idle)
    val running = phase == CmdPhase.Sent
    val locked = LocalCarBusy.current && phase == CmdPhase.Idle
    Column(Modifier.lockedLook(locked), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).combinedClickable(
                enabled = enabled && !running && !locked,
                onLongClick = onLongClick?.let { l -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); l() } },
                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (moving) BlowingWind(tint, Modifier.size(27.dp))
            else Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(27.dp))
        }
        Text(
            caption ?: "", fontWeight = FontWeight.Medium,
            color = cmdColor(phase, if (active) C.Accent else C.On.copy(alpha = 0.85f)),
            fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(70.dp).height(28.dp),
        )
    }
}

/** List row: icon, title, live value, chevron. */
@Composable
fun NavRow(icon: ImageVector, title: String, value: String?, onClick: () -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = C.On, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = C.On)
                if (!value.isNullOrBlank()) Text(value, fontSize = 13.sp, color = C.Sub, maxLines = 1)
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = C.Faint)
        }
    }
}

/** Row with a label and a switch. [on] = null means the car does not report the state. */
@Composable
fun SwitchRow(
    label: String, on: Boolean?, busy: Boolean = false,
    phase: CmdPhase = if (busy) CmdPhase.Sent else CmdPhase.Idle, onChange: (Boolean) -> Unit,
) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
        val locked = LocalCarBusy.current && phase == CmdPhase.Idle
        val running = phase == CmdPhase.Sent
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).lockedLook(locked), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 16.sp, color = cmdColor(phase, C.On), modifier = Modifier.weight(1f))
            val track = cmdTint(phase, C.Accent)
            val offTrack = cmdTint(phase, C.CardHigh)
            Switch(
                checked = on == true, onCheckedChange = { if (!running) onChange(it) }, enabled = !locked,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = track, checkedThumbColor = Color.White,
                    uncheckedTrackColor = offTrack, uncheckedThumbColor = if (phase == CmdPhase.Idle) Color(0xFF9AA1AD) else Color.White,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

/** Row with a label and a small action button, for commands whose state the car does not report. */
@Composable
fun ActionRow(
    label: String, action: String, busy: Boolean = false,
    phase: CmdPhase = if (busy) CmdPhase.Sent else CmdPhase.Idle, onClick: () -> Unit,
) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
        val locked = LocalCarBusy.current && phase == CmdPhase.Idle
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).lockedLook(locked), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 16.sp, color = C.On, modifier = Modifier.weight(1f))
            CmdPill(action, phase, enabled = !locked, onClick = onClick)
        }
    }
}

/** Small button for a car command: blue while sent, green when the car has answered. */
@Composable
fun CmdPill(text: String, phase: CmdPhase, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(cmdTint(phase, C.CardHigh))
            .clickable(enabled = enabled && phase != CmdPhase.Sent, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = onCmd(phase, C.On))
    }
}

/** Card with values side by side, separated by thin lines. */
@Composable
fun StatStrip(vararg stats: Pair<String, String>) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card)) {
        stats.forEachIndexed { i, (value, label) ->
            if (i > 0) Box(Modifier.width(1.dp).height(64.dp).padding(vertical = 0.dp).background(C.Line))
            Column(Modifier.weight(1f).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = C.On, maxLines = 1)
                Text(label, fontSize = 12.sp, color = C.Sub)
            }
        }
    }
}

/** Segmented choice in a pill. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T?, enabled: Boolean = true, onSelect: (T) -> Unit) {
    val locked = LocalCarBusy.current
    Row(Modifier.fillMaxWidth().lockedLook(locked).clip(RoundedCornerShape(14.dp)).background(C.Card).padding(4.dp)) {
        options.forEach { (value, label) ->
            val sel = value == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (sel) C.CardHigh else Color.Transparent)
                    .clickable(enabled = enabled && !sel && !locked) { onSelect(value) }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 15.sp, fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal, color = if (sel) C.On else C.Sub)
            }
        }
    }
}

/** Full-width button. Primary is light on dark, secondary is a dark card. A car command shows blue/green like the icons. */
@Composable
fun BigButton(
    text: String, primary: Boolean = true, busy: Boolean = false, carCommand: Boolean = false,
    phase: CmdPhase = if (busy) CmdPhase.Sent else CmdPhase.Idle, onClick: () -> Unit,
) {
    val locked = carCommand && LocalCarBusy.current && phase == CmdPhase.Idle
    val idleBg = if (primary) C.On else C.Card
    Box(
        Modifier.fillMaxWidth().height(52.dp).lockedLook(locked).clip(RoundedCornerShape(14.dp)).background(cmdTint(phase, idleBg))
            .clickable(enabled = phase != CmdPhase.Sent && !locked, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = onCmd(phase, if (primary) C.Bg else C.On))
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text, fontSize = 13.sp, color = C.Sub, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
}

@Composable
fun RowScope.Spacer1() = Spacer(Modifier.weight(1f))

fun fmt1(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)

fun ago(millis: Long?): String {
    if (millis == null) return ""
    val min = (System.currentTimeMillis() - millis) / 60_000
    return when {
        min < 1 -> "nå"
        min < 60 -> "$min min siden"
        min < 60 * 24 -> "${min / 60} t siden"
        else -> "${min / (60 * 24)} d siden"
    }
}

fun hm(minutes: Int) = if (minutes >= 60) "${minutes / 60} t ${minutes % 60} m" else "$minutes min"

/** Centre lines of the three streaks of the wind icon (24-unit grid), each running into its curl. */
private val windStreaks: List<Path> = listOf(
    Path().apply { moveTo(2f, 9f); lineTo(15.5f, 9f); arcTo(Rect(13f, 4f, 18f, 9f), 90f, -270f, false) },
    Path().apply { moveTo(2f, 12f); lineTo(18.5f, 12f); arcTo(Rect(16f, 12f, 21f, 17f), -90f, 180f, false) },
    Path().apply { moveTo(2f, 15f); lineTo(11.5f, 15f); arcTo(Rect(9.5f, 15f, 13.5f, 19f), -90f, 270f, false) },
)

private val windLengths: List<Float> = windStreaks.map { PathMeasure().apply { setPath(it, false) }.length }

/**
 * The wind icon, blowing: gaps travel along each streak in the direction of the wind and roll
 * round the curls at the ends. Each streak's gap runs its whole length in one cycle, so shorter streaks move slower
 * and all three start and finish together. Blows five times, then rests.
 */
@Composable
fun BlowingWind(tint: Color, modifier: Modifier = Modifier) {
    // Five gusts of 1.2 s with 0.3 s rests, then the icon stays whole. Starts again each time it appears.
    val p = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        repeat(5) { round ->
            p.snapTo(0f)
            p.animateTo(1f, tween(1200, easing = LinearEasing))
            if (round < 4) delay(300)
        }
    }
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        scale(unit, unit, pivot = Offset.Zero) {
            windStreaks.forEachIndexed { i, path ->
                val len = windLengths[i]
                // The whole streak, then a gap: the gap enters at the start and leaves past the curl.
                val dash = PathEffect.dashPathEffect(floatArrayOf(len, len * 0.36f), len * 1.36f * (1f - p.value))
                drawPath(path, tint, style = Stroke(width = 2f, cap = StrokeCap.Round, pathEffect = dash))
            }
        }
    }
}

/** Square-ish control tile: icon on top, label and state below. Blue while sent, green when the car has answered. */
@Composable
fun Tile(
    icon: ImageVector, label: String, value: String?, active: Boolean = false, busy: Boolean = false, modifier: Modifier = Modifier,
    phase: CmdPhase = if (busy) CmdPhase.Sent else CmdPhase.Idle, onClick: () -> Unit,
) {
    val locked = LocalCarBusy.current && phase == CmdPhase.Idle
    val idle by animateColorAsState(if (active) C.Accent else C.On, label = "tileTint")
    Column(
        modifier.lockedLook(locked).clip(RoundedCornerShape(18.dp)).background(C.Card).background(cmdBackground(phase))
            .clickable(enabled = phase != CmdPhase.Sent && !locked, onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.CenterStart) {
            Icon(icon, contentDescription = null, tint = cmdTint(phase, idle), modifier = Modifier.size(28.dp))
        }
        Column {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = C.On, maxLines = 1)
            Text(value ?: " ", fontSize = 13.sp, color = cmdColor(phase, if (active) C.Accent else C.Sub), maxLines = 1)
        }
    }
}

/** Two tiles side by side. */
@Composable
fun TileRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

private val stampFormat = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss", java.util.Locale("nb", "NO"))

private val timeFormat = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale("nb", "NO"))

/** "15:27:05" for today, otherwise the full date and time. */
fun stampShort(millis: Long?): String {
    if (millis == null) return "–"
    val today = android.text.format.DateUtils.isToday(millis)
    return if (today) synchronized(timeFormat) { timeFormat.format(java.util.Date(millis)) } else stamp(millis)
}

/** Full date and time with seconds, e.g. 04.11.2026 21:03:51. */
fun stamp(millis: Long?): String = millis?.let { synchronized(stampFormat) { stampFormat.format(java.util.Date(it)) } } ?: "–"
