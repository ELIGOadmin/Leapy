package no.leapy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.leapy.app.CarViewModel
import no.leapy.app.PaintColor
import no.leapy.app.UiState

/** Bottom sheet opened by tapping the car: the car on top, colour dots below. Picking a colour applies it at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarColorSheet(state: UiState, vm: CarViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.Card,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Text("Bilfarge", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = C.On)
            CarPicture(state)
            CarColorPicker(state.carColor, vm::setCarColor)
        }
    }
}

/** A row of round colour dots with the name under each; the picked one has a ring and a tick. */
@Composable
fun CarColorPicker(selected: PaintColor?, onPick: (PaintColor?) -> Unit) {
    val options: List<PaintColor?> = listOf(null) + PaintColor.entries
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        options.forEach { c ->
            val sel = c == selected
            Column(
                Modifier.weight(1f).clip(CircleShape).clickable { onPick(c) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(44.dp).border(2.dp, if (sel) C.Accent else Color.Transparent, CircleShape).padding(5.dp)
                        .clip(CircleShape)
                        .then(
                            if (c == null) Modifier.background(Brush.linearGradient(listOf(Color(0xFF3A3D44), Color(0xFF0B0D11))))
                            else Modifier.background(Color(c.swatch)),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (sel) Icon(Icons.Filled.Check, null, tint = if (c != null && c.isLight) Color.Black else Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    c?.label?.replace(' ', '\n') ?: "Original", fontSize = 11.sp, lineHeight = 13.sp,
                    color = if (sel) C.On else C.Sub, textAlign = TextAlign.Center, maxLines = 2,
                )
            }
        }
    }
}

private val PaintColor.isLight: Boolean get() = this == PaintColor.LIGHT_WHITE || this == PaintColor.TUNDRA_GREY
