package com.madroid.clockwall.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.madroid.clockwall.setup.ScanPanel
import com.madroid.clockwall.setup.SetupPayload
import com.madroid.clockwall.ui.common.Button
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.DesignScreen
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.Note
import com.madroid.clockwall.ui.common.style
import kotlinx.coroutines.delay

/** Settings → Scan a QR code: reads a code from the setup page, saves what's in it, and goes back. */
@Composable
fun ScanScreen(
    onPayload: (SetupPayload) -> Unit,
    onBack: () -> Unit,
    scanner: @Composable (Modifier, (SetupPayload) -> Unit) -> Unit = { m, f -> ScanPanel(f, m) },
) {
    var got by remember { mutableStateOf<SetupPayload?>(null) }
    LaunchedEffect(got) { if (got != null) { delay(1_500); onBack() } }
    DesignScreen {
        val px = LocalPx.current
        Column(Modifier.fillMaxSize().padding(horizontal = px.dp(64), vertical = px.dp(48))) {
            BasicText("Scan the setup QR code", Modifier.padding(bottom = px.dp(32)), style(40, weight = FontWeight.Medium))
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(px.dp(48))) {
                scanner(Modifier.width(px.dp(520)).fillMaxHeight()) { p -> got = p; onPayload(p) }
                Column(Modifier.weight(1f)) {
                    val p = got
                    if (p == null) {
                        BasicText("On your laptop, open android/setup-qr/index.html from the ClockWall download, fill it in, and hold this tablet up to the code. A QR code of just the secret calendar address works too.", style = style(21))
                        BasicText("Whatever the code holds replaces what's saved: the calendar, the location, the people's calendars. People keep their colours.", Modifier.padding(top = px.dp(14)), style(18, C.muted))
                    } else {
                        BasicText("Saved" + listOfNotNull(
                            p.calendarUrl?.let { " the calendar" },
                            p.location?.let { " the location (${it.place.ifEmpty { "no name" }})" },
                            p.people.takeIf { it.isNotEmpty() }?.let { ppl -> " calendars for " + ppl.joinToString(", ") { it.name } },
                        ).joinToString(" and", prefix = ""), style = style(22))
                    }
                    Box(Modifier.padding(top = px.dp(20))) {
                        Note("The link is saved encrypted on this tablet only. It's never sent anywhere except to Google Calendar to fetch your events.")
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = px.dp(28))) { Button("Back", primary = false, onClick = onBack) }
        }
    }
}
