package com.madroid.clockwall.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.people.People
import com.madroid.clockwall.repo.Endpoints
import com.madroid.clockwall.setup.SetupPayload
import com.madroid.clockwall.ui.PersonUi
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.common.*
import com.madroid.clockwall.ui.personColor
import com.madroid.clockwall.ui.wall.tap

/*
 * Settings → Calendar → People: a colour and an optional calendar link per person (PeopleSettings and
 * PeopleEdit in docs/designs). Links are secrets, kept encrypted like the family one and never shown again.
 */

private const val NEW = "+"

/** What Settings says about one person's calendar, and whether it's a problem. */
internal fun personDetail(p: PersonUi, lastSync: List<String>?): Pair<String, Boolean> {
    val colour = People.COLORS.getOrNull(p.colorIndex)?.first?.replaceFirstChar { it.uppercase() } ?: ""
    val failed = lastSync?.any { it.startsWith("${p.name}'s calendar:") && ("failed" in it || "isn't" in it) } == true
    val events = "${p.eventsThisWeek} ${if (p.eventsThisWeek == 1) "event" else "events"} this week"
    return when {
        !p.hasLink -> "$colour · no calendar of their own · $events" to false
        failed -> "$colour · their calendar didn't download last time, showing the previous copy" to true
        p.updated == null -> "$colour · calendar linked, downloads within a few minutes" to false
        else -> "$colour · own calendar · $events" to false
    }
}

@Composable
internal fun Avatar(p: PersonUi, size: Int) {
    val px = LocalPx.current
    Box(Modifier.size(px.dp(size)).clip(CircleShape).background(p.color), contentAlignment = Alignment.Center) {
        BasicText(p.initial, style = style((size * 0.5f).toInt(), C.onMint, FontWeight.SemiBold))
    }
}

@Composable
internal fun PeopleBlock(s: WallState, cb: SettingsCallbacks) {
    val px = LocalPx.current
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    BasicText("People", Modifier.padding(top = px.dp(28)), style(22))
    BasicText(
        "Give each person a colour. Their events get their initial on the wall, and the week view can show just theirs.",
        Modifier.padding(top = px.dp(4), bottom = px.dp(10)), style(17, C.muted),
    )
    s.people.forEach { p ->
        key(p.id) {
            val (detail, bad) = personDetail(p, s.status.lastSync?.lines)
            Row(
                Modifier.fillMaxWidth().padding(vertical = px.dp(10)).testTag("person-${p.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(p, 44)
                Column(Modifier.weight(1f).padding(start = px.dp(16))) {
                    BasicText(p.name, style = style(20))
                    BasicText(detail, style = style(16, if (bad) C.error else C.muted), maxLines = 2)
                }
                if (editing != p.id) Button("Edit", primary = false, small = true) { editing = p.id }
            }
            if (editing == p.id) PersonEditor(s, p, cb) { editing = null }
            Divider()
        }
    }
    if (editing == NEW) PersonEditor(s, null, cb) { editing = null }
    else if (s.people.size < People.MAX) {
        Row(Modifier.padding(top = px.dp(14))) { Button("+ Add a person", primary = false) { editing = NEW } }
    }
    ToggleRow(
        "Match names in event titles",
        "In the family calendar, an event called \"Alex: haircut\" counts as Alex's. Turn off if titles start with names that aren't people here.",
        s.settings.matchNames,
    ) { v -> cb.update { it.copy(matchNames = v) } }
}

@Composable
private fun PersonEditor(s: WallState, p: PersonUi?, cb: SettingsCallbacks, close: () -> Unit) {
    val px = LocalPx.current
    val others = s.people.filter { it.id != p?.id }
    val taken = others.associateBy { it.colorIndex }
    val name = rememberTextFieldState(p?.name.orEmpty())
    val link = rememberTextFieldState()
    var color by remember { mutableIntStateOf(p?.colorIndex ?: (People.COLORS.indices.firstOrNull { it !in taken } ?: 0)) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { snapshotFlow { name.text.toString() + link.text }.collect { error = null } }

    Column(
        Modifier.padding(vertical = px.dp(12)).fillMaxWidth().clip(RoundedCornerShape(px.dp(16))).border(1.dp, C.ring, RoundedCornerShape(px.dp(16)))
            .padding(px.dp(20)).testTag("person-editor"),
    ) {
        BasicText(if (p == null) "Add a person" else "Edit ${p.name}", style = style(22))
        BasicText("Name", Modifier.padding(top = px.dp(16), bottom = px.dp(6)), style(17, C.muted))
        Field(name, "Alex")

        BasicText("Colour", Modifier.padding(top = px.dp(16), bottom = px.dp(8)), style(17, C.muted))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(14)), verticalArrangement = Arrangement.spacedBy(px.dp(8))) {
            People.COLORS.forEachIndexed { i, (cname, _) ->
                val owner = taken[i]
                Column(Modifier.width(px.dp(64)).alpha(if (owner != null && i != color) 0.4f else 1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(px.dp(44)).clip(CircleShape).background(personColor(i))
                            .then(if (i == color) Modifier.border(px.dp(4), C.text, CircleShape) else Modifier)
                            .tap { color = i },
                    )
                    BasicText(owner?.name ?: cname, Modifier.padding(top = px.dp(4)), style(14, if (i == color) C.text else C.muted), maxLines = 1)
                }
            }
        }

        BasicText("Their own calendar (optional)", Modifier.padding(top = px.dp(18), bottom = px.dp(6)), style(17, C.muted))
        BasicText(
            if (p?.hasLink == true) "A secret address is saved, encrypted on this tablet. Paste a new one to replace it."
            else "Their Google Calendar's secret iCal address: paste it, or use Scan QR code. Without one, their events come from the family calendar by name.",
            Modifier.padding(bottom = px.dp(8)), style(16, C.muted),
        )
        Field(link, "https://calendar.google.com/calendar/ical/…/basic.ics", secret = true, keyboard = KeyboardType.Uri)
        error?.let { BasicText(it, Modifier.padding(top = px.dp(8)), style(16, C.error)) }

        Row(Modifier.padding(top = px.dp(18)), horizontalArrangement = Arrangement.spacedBy(px.dp(12)), verticalAlignment = Alignment.CenterVertically) {
            fun check(n: String, u: String): String? = when {
                others.any { it.name.equals(n, ignoreCase = true) } -> "$n is already here. Give each person a different name."
                u.isNotEmpty() && !Endpoints.isCalendarUrl(u) ->
                    "That isn't a Google Calendar secret address. In Google Calendar, open their calendar's settings and copy \"Secret address in iCal format\"."
                else -> null
            }
            Button("Save", enabled = name.text.isNotBlank()) {
                val n = name.text.toString().trim().take(SetupPayload.MAX_NAME)
                val u = link.text.toString().trim()
                error = check(n, u)
                if (error == null) { cb.savePerson(p?.id, n, color, u.ifEmpty { null }); close() }
            }
            Button("Scan QR code", primary = false, enabled = name.text.isNotBlank()) {
                val n = name.text.toString().trim().take(SetupPayload.MAX_NAME)
                error = check(n, "")
                if (error == null) { close(); cb.scanPersonQr(p?.id, n, color) }
            }
            Button("Cancel", primary = false, onClick = close)
            if (p != null && p.hasLink) Button("Unlink calendar", primary = false) { cb.savePerson(p.id, p.name, color, ""); close() }
            if (p != null) Button("Remove", primary = false) { cb.removePerson(p.id); close() }
        }
        Note("Each link is a secret, like the family one: it stays encrypted on this tablet and is only used to download from calendar.google.com.")
    }
}
