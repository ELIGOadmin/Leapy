package no.leapy.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Norwegian mobile number (8 digits) that receives support. Empty hides the support card. */
private const val SUPPORT_PHONE = ""
private const val SUPPORT_AMOUNT_KR = 100
private val VippsOrange = Color(0xFFFF5B24)

/**
 * Vipps' own "pay this person" link. It opens Vipps with the recipient filled in.
 * Vipps does not accept a pre-filled amount in links to private persons, so the
 * suggested amount is copied to the clipboard and shown on the button instead.
 */
private fun vippsLink(phone: String) = "https://qr.vipps.no/28/2/01/031/47$phone?v=1"

@Composable
fun SupportCard() {
    if (SUPPORT_PHONE.length != 8) return
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxWidth().padding(top = 28.dp).clip(RoundedCornerShape(18.dp)).background(C.Card).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Liker du Leapy?", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = C.On)
        Text(
            "Appen er laget på fritiden av en Leapmotor-eier, og den er gratis og uten reklame. " +
                "Vil du spandere en kaffe eller to, setter jeg stor pris på en liten støtte på Vipps.",
            fontSize = 14.sp, color = C.Sub, lineHeight = 20.sp,
        )
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(VippsOrange)
                .clickable { openVipps(ctx) },
            contentAlignment = Alignment.Center,
        ) {
            Text("Støtt med $SUPPORT_AMOUNT_KR kr i Vipps", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        Text("Beløpet kan endres i Vipps.", fontSize = 12.sp, color = C.Faint,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

private fun openVipps(ctx: Context) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText("Beløp", SUPPORT_AMOUNT_KR.toString()))
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(vippsLink(SUPPORT_PHONE))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(intent)
        Toast.makeText(ctx, "Skriv inn $SUPPORT_AMOUNT_KR kr i Vipps", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        Toast.makeText(ctx, "Fant ikke Vipps på telefonen", Toast.LENGTH_LONG).show()
    }
}
