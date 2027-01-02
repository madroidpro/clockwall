package com.madroid.clockwall.ui.health

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.health.Dose
import com.madroid.clockwall.health.DoseStatus
import com.madroid.clockwall.health.Food
import com.madroid.clockwall.health.Health
import com.madroid.clockwall.health.Mark
import com.madroid.clockwall.health.Medicine
import com.madroid.clockwall.ui.DoseUi
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.DesignScreen
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.common.Button as KitButton
import com.madroid.clockwall.ui.overlays.OverlaySheet
import com.madroid.clockwall.ui.personColor
import com.madroid.clockwall.ui.theme.LocalWall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.ui.wall.Line
import com.madroid.clockwall.ui.wall.tap
import kotlinx.coroutines.delay

/** What the Healthcare screens can do. */
interface HealthActions {
    /** Ticks a dose taken or skipped; null clears the tick. */
    fun tick(key: String, mark: Mark?)
    fun save(m: Medicine)
    fun remove(id: String)
    /** Runs [then] once changing the medicine list is allowed: at once, or after the PIN in kiosk. */
    fun guardEdit(then: () -> Unit) = then()
}

object HealthTags {
    const val CHIP = "health-chip"
    const val PAGE = "health-page"
    const val REMINDER = "health-reminder"
    const val BUTTON = "health-button"
}

/** Amber and coral: as in force here (the wall's, or the page's, darker in light). */
internal val Amber: Color @Composable @ReadOnlyComposable get() = C.x.amber
internal val Coral: Color @Composable @ReadOnlyComposable get() = C.x.coral
private val ChipBg = Color(0xDB0B141B)

/** The page closes by itself after 2 minutes without a touch; the add wizard waits longer, for typing. */
const val HEALTH_CLOSE_MS = 120_000L

// ---------- Pieces ----------

/** A capsule, half amber, drawn in code. */
internal fun DrawScope.pill(color: Color = com.madroid.clockwall.ui.theme.Palettes.Dark.amber) {
    rotate(-40f) {
        val w = size.width * 0.92f
        val h = size.height * 0.40f
        val tl = Offset((size.width - w) / 2, (size.height - h) / 2)
        val r = CornerRadius(h / 2, h / 2)
        clipRect(tl.x, tl.y, tl.x + w / 2, tl.y + h) { drawRoundRect(color, tl, Size(w, h), r) }
        clipRect(tl.x + w / 2, tl.y, tl.x + w, tl.y + h) { drawRoundRect(Color(0xFFEEF2F3), tl, Size(w, h), r) }
    }
}

@Composable
internal fun PillIcon(size: Dp, color: Color = Amber, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) { pill(color) }

/** Whose medicine: the colour of their place in People, or grey for anyone else. */
internal fun whoColor(s: WallState, who: String): Color {
    val p = s.people.firstOrNull { it.name.equals(who, ignoreCase = true) } ?: return com.madroid.clockwall.ui.theme.Palettes.Dark.grey
    return personColor(p.colorIndex)
}

internal fun doseLine(d: Dose): String = if (d.dose.isEmpty()) d.name else "${d.name} ${d.dose}"

internal fun foodLine(f: Food): String? = when (f) {
    Food.ANY -> null
    else -> f.label.lowercase().replaceFirstChar { it.uppercase() }
}

/** "8 am" for minutes after midnight, using the wall's time format. */
internal fun slotTime(s: WallState, minute: Int): String = s.labels.time(s.today + minute * 60_000L)

/** Whole days from today to the day of [t]: 0 today, 1 tomorrow. */
internal fun daysAway(s: WallState, t: Long): Int = ((s.clock.midnight(t) - s.today + 12 * 3_600_000L) / 86_400_000L).toInt()

/** "today, 2 pm", "tomorrow, 8 am" or "Tue 5 Jan, 2 pm". */
internal fun whenLine(s: WallState, t: Long): String {
    val p = s.clock.parts(t)
    val d = when (daysAway(s, t)) { 0 -> "today"; 1 -> "tomorrow"; else -> "${Labels.DAYS[s.clock.weekday(t)].take(3)} ${p.day} ${Labels.MONTHS[p.month.ordinal].take(3)}" }
    return "$d, ${s.labels.time(t)}"
}

// ---------- On the wall ----------

/** The Healthcare button in the tap bar (the wall says Healthcare; Settings keeps "Medicines"). */
@Composable
fun HealthButton(onClick: () -> Unit) {
    val w = LocalWall.current
    Row(
        Modifier.testTag(HealthTags.BUTTON).clip(RoundedCornerShape(w.vw(0.6f))).background(Color(0xE62A3D4B)).tap(onClick)
            .padding(horizontal = w.vw(1.4f), vertical = w.vw(0.8f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillIcon(w.vw(1.6f))
        Spacer(Modifier.width(w.vw(0.7f)))
        Line("Healthcare", w.text(1.3f, weight = FontWeight.Medium))
    }
}

/** What the wall's chip says, or null when there's nothing to show. */
internal data class ChipText(val head: String, val sub: String, val color: Color)

internal fun chipText(s: WallState): ChipText? {
    val h = s.health
    val hide = s.settings.healthHideNames
    fun sub(list: List<Dose>): String {
        val names = list.map { it.who }.filter { it.isNotEmpty() }.distinct()
        if (hide) return names.joinToString(", ").ifEmpty { if (list.size == 1) "1 medicine" else "${list.size} medicines" }
        if (list.size == 1) return listOf(list[0].who, list[0].name).filter { it.isNotEmpty() }.joinToString(" · ")
        return (if (names.isEmpty()) "" else names.joinToString(", ") + " · ") + "${list.size} medicines"
    }
    h.due.takeIf { it.isNotEmpty() }?.let { due ->
        return ChipText("Due now · ${s.labels.time(due.first().dose.time)}", sub(due.map { it.dose }), com.madroid.clockwall.ui.theme.Palettes.Dark.amber)
    }
    h.missed.takeIf { it.isNotEmpty() }?.let { m ->
        return ChipText("Missed · ${s.labels.time(m.first().dose.time)}", sub(m.map { it.dose }), com.madroid.clockwall.ui.theme.Palettes.Dark.coral)
    }
    h.next.takeIf { it.isNotEmpty() }?.let { n ->
        return ChipText("Next dose · ${s.labels.time(n.first().dose.time)}", sub(n.map { it.dose }), com.madroid.clockwall.ui.theme.Palettes.Dark.mint)
    }
    h.later?.let { t ->
        val head = if (daysAway(s, t.time) == 1) "Tomorrow · ${s.labels.time(t.time)}" else "Next dose · ${Labels.DAYS[s.clock.weekday(t.time)].take(3)} ${s.labels.time(t.time)}"
        return ChipText(head, sub(listOf(t)), com.madroid.clockwall.ui.theme.Palettes.Dark.mint)
    }
    return null
}

/** The next or due dose, in the spot each layout keeps free for a chip. */
@Composable
fun HealthChip(s: WallState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val t = chipText(s) ?: return
    val w = LocalWall.current
    Row(
        modifier.testTag(HealthTags.CHIP).alpha(if (s.night) 0.8f else 1f).width(w.vw(18f)).height(w.vw(7.8f))
            .clip(RoundedCornerShape(w.vw(1.4f))).background(ChipBg)
            .border(w.vw(0.12f), t.color.copy(alpha = 0.55f), RoundedCornerShape(w.vw(1.4f)))
            .tap(onOpen).padding(horizontal = w.vw(1.3f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(w.vw(3.8f)).clip(CircleShape).background(t.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            PillIcon(w.vw(2.3f), t.color)
        }
        Spacer(Modifier.width(w.vw(0.9f)))
        // Long names and "Next dose · 10:30 pm" shrink to fit the chip's fixed width before they're cut off.
        Column(Modifier.weight(1f)) {
            com.madroid.clockwall.ui.wall.FitText(t.head, 1.35f, 0.9f, { v -> w.text(v, t.color, FontWeight.Medium) }, Modifier.fillMaxWidth())
            com.madroid.clockwall.ui.wall.FitText(t.sub, 1.15f, 0.9f, { v -> w.text(v, w.colors.text) }, Modifier.fillMaxWidth().padding(top = w.vw(0.35f)))
        }
    }
}

// ---------- The reminder ----------

/**
 * At dose time: who takes what, with a Taken button each. It goes by itself after 2 minutes; the chip on the
 * wall stays until the dose is ticked.
 */
@Composable
fun HealthReminder(s: WallState, actions: HealthActions, onClose: (snooze: Boolean) -> Unit, onOpenPage: () -> Unit) {
    val due = s.health.due
    LaunchedEffect(Unit) { delay(HEALTH_CLOSE_MS); onClose(false) }
    DesignScreen(Modifier.testTag(HealthTags.REMINDER).tap { onClose(false) }, background = C.x.dim) {
        val px = LocalPx.current
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(px.dp(720)).clip(RoundedCornerShape(px.dp(24))).background(C.bg)
                    .border(1.dp, Amber.copy(alpha = 0.5f), RoundedCornerShape(px.dp(24))).tap {}.padding(px.dp(36)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(px.dp(64)).clip(CircleShape).background(Amber.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        PillIcon(px.dp(38))
                    }
                    Column(Modifier.padding(start = px.dp(20))) {
                        BasicText("Time for medicines", style = style(30, weight = FontWeight.Medium))
                        BasicText(s.labels.time(due.firstOrNull()?.dose?.time ?: s.now), Modifier.padding(top = px.dp(2)), style(18, Amber))
                    }
                }
                Spacer(Modifier.height(px.dp(18)))
                due.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = px.dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        Who(s, d.dose.who)
                        Column(Modifier.weight(1f).padding(horizontal = px.dp(14))) {
                            BasicText(doseLine(d.dose), style = style(22), maxLines = 1)
                            details(d.dose, s)?.let { BasicText(it, Modifier.padding(top = px.dp(2)), style(16, C.muted), maxLines = 1) }
                        }
                        KitButton("Taken", small = true) { actions.tick(d.dose.key, Mark.TAKEN) }
                    }
                }
                Row(Modifier.padding(top = px.dp(22)), horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
                    KitButton("Remind me in 10 minutes", primary = false, small = true) { onClose(true) }
                    KitButton("Skip this time", primary = false, small = true) {
                        due.forEach { actions.tick(it.dose.key, Mark.SKIPPED) }; onClose(false)
                    }
                    KitButton("Open Healthcare", primary = false, small = true) { onClose(false); onOpenPage() }
                }
                BasicText("Chimes once · closes by itself after 2 minutes", Modifier.padding(top = px.dp(16)), style(15, C.muted))
            }
        }
    }
}

// ---------- The page ----------

private enum class Tab(val label: String) { TODAY("Today"), WEEK("Week"), ALL("All medicines") }

@Composable
internal fun Who(s: WallState, who: String) {
    val px = LocalPx.current
    val c = whoColor(s, who)
    Row(Modifier.width(px.dp(120)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(px.dp(12)).clip(CircleShape).background(c))
        BasicText(who.ifEmpty { "Anyone" }, Modifier.padding(start = px.dp(8)), style(18, c), maxLines = 1)
    }
}

private fun details(d: Dose, s: WallState): String? = listOfNotNull(
    foodLine(d.food),
    d.note.takeIf { it.isNotEmpty() },
    d.courseDay?.let { (a, b) -> "day $a of $b" },
    if (d.fromCalendar) "from Calendar" else null,
).joinToString(" · ").ifEmpty { null }

@Composable
private fun Chip(label: String, on: Boolean, color: Color = C.mint, tag: String = "health-tab-$label", onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(50)
    BasicText(
        label,
        Modifier.testTag(tag).clip(shape).then(if (on) Modifier.background(color.copy(alpha = 0.22f)) else Modifier)
            .border(1.dp, if (on) color else C.ring, shape).tap(onClick)
            .padding(horizontal = px.dp(18), vertical = px.dp(8)),
        style(17, if (on) C.text else C.navText),
    )
}

/**
 * Healthcare: today's doses to tick, the last 7 days, and the medicine list. Closes after 2 minutes without a touch.
 */
@Composable
fun HealthPage(s: WallState, actions: HealthActions, onClose: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.TODAY) }
    var who by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Medicine?>(null) }
    var adding by remember { mutableIntStateOf(0) }
    // The wizard is a card over the dimmed wall (docs/designs/MedStep*), in place of the page; it keeps its own idle time.
    if (editing != null || adding > 0) {
        MedicineWizard(
            s, editing,
            onSave = { actions.save(it); editing = null; adding = 0; tab = Tab.ALL },
            onDelete = editing?.let { m -> { actions.remove(m.id); editing = null } },
            onClose = { editing = null; adding = 0 },
        )
        return
    }
    OverlaySheet(onClose, closeAfterMs = HEALTH_CLOSE_MS) {
        DesignScreen(Modifier.testTag(HealthTags.PAGE)) {
            val px = LocalPx.current
            Column(Modifier.fillMaxSize().padding(horizontal = px.dp(48), vertical = px.dp(32))) {
                val today = s.health.today
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText("Healthcare", style = style(34, weight = FontWeight.Medium))
                        val p = s.clock.parts(s.today)
                        val taken = today.count { it.status == DoseStatus.TAKEN }
                        val sub = "${Labels.DAYS[s.clock.weekday(s.today)]} ${p.day} ${Labels.MONTHS[p.month.ordinal]}" +
                            if (today.isEmpty()) " · nothing to take today" else " · $taken of ${today.size} doses taken"
                        BasicText(sub, Modifier.padding(top = px.dp(4)), style(18, C.muted))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                        Tab.entries.forEach { t -> Chip(t.label, t == tab) { tab = t } }
                    }
                    Spacer(Modifier.width(px.dp(20)))
                    KitButton("Close", primary = false, small = true, onClick = onClose)
                }
                // Person chips: only people who have medicines
                val names = (today.map { it.dose.who } + s.health.medicines.map { it.who }).filter { it.isNotEmpty() }.distinct()
                if (who != null && who !in names) who = null
                if (names.size > 1) Row(Modifier.padding(top = px.dp(18)), horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                    Chip("Everyone", who == null) { who = null }
                    names.forEach { n -> Chip(n, who == n, whoColor(s, n), tag = "health-who-$n") { who = if (who == n) null else n } }
                }
                Spacer(Modifier.height(px.dp(18)))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (tab) {
                        Tab.TODAY -> TodayTab(s, today.filter { who == null || it.dose.who == who }, actions) { tab = Tab.ALL; adding++ }
                        Tab.WEEK -> WeekTab(s, who, actions)
                        Tab.ALL -> AllTab(s, who, onAdd = { actions.guardEdit { adding++ } }, onEdit = { m -> actions.guardEdit { editing = m } })
                    }
                }
                BasicText(
                    "Stays open for 2 minutes without a touch · kept on this tablet only · a reminder, not medical advice",
                    Modifier.padding(top = px.dp(12)), style(15, C.muted),
                )
            }
        }
    }
}

@Composable
private fun TodayTab(s: WallState, doses: List<DoseUi>, actions: HealthActions, onAdd: () -> Unit) {
    val px = LocalPx.current
    if (s.health.isEmpty) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            PillIcon(px.dp(64))
            BasicText("No medicines yet", Modifier.padding(top = px.dp(16)), style(26))
            BasicText("Add one here in four steps, or add an event to Google Calendar whose title starts with 💊, like “💊 Sam: Cough syrup 5 ml”.",
                Modifier.widthIn(max = px.dp(640)).padding(top = px.dp(8)), style(18, C.muted).copy(textAlign = TextAlign.Center))
            Box(Modifier.padding(top = px.dp(20))) { KitButton("Add a medicine", onClick = { actions.guardEdit(onAdd) }) }
        }
        return
    }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
            if (doses.isEmpty()) {
                BasicText("Nothing to take today.", style = style(20, C.muted))
                s.health.later?.let { n ->
                    BasicText("Next: ${listOf(n.who, doseLine(n)).filter { it.isNotEmpty() }.joinToString(" · ")}, ${whenLine(s, n.time)}",
                        Modifier.padding(top = px.dp(8)), style(18, C.navText))
                }
            }
            doses.groupBy { Health.slot(s.clock.parts(it.dose.time).let { p -> p.hour * 60 + p.minute }) }.forEach { (slot, list) ->
                BasicText(slot.uppercase(), Modifier.padding(top = px.dp(12), bottom = px.dp(4)), style(15, C.muted, FontWeight.Medium))
                list.forEach { DoseRow(s, it, actions) }
            }
        }
        Spacer(Modifier.width(px.dp(28)))
        Column(Modifier.width(px.dp(320)).fillMaxHeight().verticalScroll(rememberScrollState())) {
            val low = s.health.low
            val missed = s.health.missed
            SidePanel("Running low", if (low.isEmpty()) listOf("Nothing running low" to null) else low.map { m ->
                val d = Health.daysLeft(m)?.toInt() ?: 0
                "${m.who.ifEmpty { "Anyone" }} · ${m.name}" to (if (d <= 0) "runs out today" else "about $d ${if (d == 1) "day" else "days"} left")
            }, if (low.isEmpty()) C.muted else Amber)
            Spacer(Modifier.height(px.dp(16)))
            SidePanel("Missed today", if (missed.isEmpty()) listOf("None missed" to null) else missed.map { d ->
                "${d.dose.who.ifEmpty { "Anyone" }} · ${d.dose.name}" to s.labels.time(d.dose.time)
            }, if (missed.isEmpty()) C.muted else Coral)
        }
    }
}

@Composable
private fun SidePanel(title: String, rows: List<Pair<String, String?>>, color: Color) {
    val px = LocalPx.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(px.dp(16))).background(C.nav).padding(px.dp(20))) {
        BasicText(title, style = style(18, color, FontWeight.Medium))
        rows.forEach { (a, b) ->
            BasicText(a, Modifier.padding(top = px.dp(10)), style(17), maxLines = 1)
            if (b != null) BasicText(b, style = style(15, C.muted))
        }
    }
}

@Composable
private fun DoseRow(s: WallState, d: DoseUi, actions: HealthActions) {
    val px = LocalPx.current
    val done = d.status == DoseStatus.TAKEN || d.status == DoseStatus.SKIPPED
    val accent = when (d.status) { DoseStatus.DUE -> Amber; DoseStatus.MISSED -> Coral; else -> Color.Transparent }
    Row(
        Modifier.fillMaxWidth().padding(vertical = px.dp(4)).clip(RoundedCornerShape(px.dp(14)))
            .background(if (accent == Color.Transparent) C.nav else accent.copy(alpha = 0.10f))
            .then(if (accent == Color.Transparent) Modifier else Modifier.border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(px.dp(14))))
            .padding(horizontal = px.dp(20), vertical = px.dp(14)).alpha(if (done) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(s.labels.time(d.dose.time), Modifier.width(px.dp(110)), style(20, C.navText))
        Who(s, d.dose.who)
        Column(Modifier.weight(1f).padding(horizontal = px.dp(12))) {
            BasicText(doseLine(d.dose), style = style(21).copy(textDecoration = if (d.status == DoseStatus.SKIPPED) TextDecoration.LineThrough else null), maxLines = 1)
            details(d.dose, s)?.let { BasicText(it, Modifier.padding(top = px.dp(2)), style(15, C.muted), maxLines = 1) }
        }
        when (d.status) {
            DoseStatus.TAKEN -> {
                BasicText("Taken ${d.tick?.let { s.labels.time(it.at) } ?: ""}", Modifier.padding(end = px.dp(12)), style(17, C.mint))
                KitButton("Undo", primary = false, small = true) { actions.tick(d.dose.key, null) }
            }
            DoseStatus.SKIPPED -> {
                BasicText("Skipped", Modifier.padding(end = px.dp(12)), style(17, C.muted))
                KitButton("Undo", primary = false, small = true) { actions.tick(d.dose.key, null) }
            }
            DoseStatus.DUE -> Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                KitButton("Skip", primary = false, small = true) { actions.tick(d.dose.key, Mark.SKIPPED) }
                KitButton("Mark taken", small = true) { actions.tick(d.dose.key, Mark.TAKEN) }
            }
            DoseStatus.MISSED -> Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10)), verticalAlignment = Alignment.CenterVertically) {
                BasicText("Missed", style = style(17, Coral))
                KitButton("Skip", primary = false, small = true) { actions.tick(d.dose.key, Mark.SKIPPED) }
                KitButton("Taken late", primary = false, small = true) { actions.tick(d.dose.key, Mark.TAKEN) }
            }
            DoseStatus.LATER -> BasicText("Later", style = style(17, C.muted))
        }
    }
}

// ---------- Week ----------

/** Every dose of the 7 days to today, for the week grid; 💊 events come from the calendar files. */
internal fun weekDoses(s: WallState): List<Pair<Long, List<DoseUi>>> {
    val names = s.people.map { it.name }
    val first = s.clock.ms(s.clock.parts(s.today).date.let { it.year }, s.clock.parts(s.today).date.month.ordinal, s.clock.parts(s.today).date.day - 6)
    val end = s.clock.ms(s.clock.parts(s.today).date.year, s.clock.parts(s.today).date.month.ordinal, s.clock.parts(s.today).date.day + 1)
    val pills = if (!s.settings.healthFromCalendar) emptyList() else
        (s.source?.expand(first, end, s.clock) ?: emptyList()).filter { Health.isMedicineTitle(it.title) }
    return (0 until 7).map { i ->
        val p = s.clock.parts(first).date
        val day = s.clock.ms(p.year, p.month.ordinal, p.day + i)
        val list = if (day == s.today) s.health.today else
            Health.dosesOn(day, s.health.medicines, pills, names, s.clock).map { DoseUi(it, Health.status(it, s.health.ticks, s.now), s.health.ticks[it.key]) }
        day to list
    }
}

@Composable
private fun WeekTab(s: WallState, who: String?, actions: HealthActions) {
    val px = LocalPx.current
    val days = remember(s.now / 60_000, s.health, s.source) { weekDoses(s) }
    var picked by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val series = days.flatMap { it.second }.map { it.dose.who to it.dose.name }.distinct()
        .filter { who == null || it.first == who }.sortedWith(compareBy({ it.first.lowercase() }, { it.second.lowercase() }))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (series.isEmpty()) { BasicText("No doses in the last 7 days.", style = style(20, C.muted)); return@Column }
        Row(Modifier.padding(bottom = px.dp(8))) {
            Spacer(Modifier.width(px.dp(360)))
            days.forEach { (day, _) ->
                val p = s.clock.parts(day)
                BasicText((if (day == s.today) "Today" else Labels.DAYS[s.clock.weekday(day)].take(3)) + "\n${p.day}",
                    Modifier.weight(1f), style(15, if (day == s.today) C.mint else C.muted).copy(textAlign = TextAlign.Center))
            }
        }
        series.forEach { (w, name) ->
            val key = "$w|$name"
            Row(Modifier.fillMaxWidth().padding(vertical = px.dp(3)), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.width(px.dp(360)), verticalAlignment = Alignment.CenterVertically) {
                    Who(s, w)
                    BasicText(name, Modifier.padding(start = px.dp(8)), style(18), maxLines = 1)
                }
                days.forEach { (day, list) ->
                    val mine = list.filter { it.dose.who == w && it.dose.name == name }
                    val (label, color) = cell(mine, C.x)
                    val on = picked == key to day
                    BasicText(
                        label,
                        Modifier.weight(1f).padding(horizontal = px.dp(3)).clip(RoundedCornerShape(px.dp(10)))
                            .background(if (on) C.navOn else if (mine.isEmpty()) Color.Transparent else C.nav)
                            .tap { if (mine.isNotEmpty()) picked = if (on) null else key to day }.padding(vertical = px.dp(12)),
                        style(16, color).copy(textAlign = TextAlign.Center),
                    )
                }
            }
            picked?.takeIf { it.first == key }?.let { (_, day) ->
                val mine = days.first { it.first == day }.second.filter { it.dose.who == w && it.dose.name == name }
                Column(Modifier.fillMaxWidth().padding(start = px.dp(360), top = px.dp(4), bottom = px.dp(8))) {
                    mine.forEach { d ->
                        Row(Modifier.padding(vertical = px.dp(4)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                            BasicText("${s.labels.time(d.dose.time)} · ${cell(listOf(d)).first}", Modifier.width(px.dp(200)), style(16, C.navText))
                            KitButton("Taken", primary = d.status == DoseStatus.TAKEN, small = true) { actions.tick(d.dose.key, Mark.TAKEN) }
                            KitButton("Skipped", primary = d.status == DoseStatus.SKIPPED, small = true) { actions.tick(d.dose.key, Mark.SKIPPED) }
                            KitButton("Not ticked", primary = false, small = true) { actions.tick(d.dose.key, null) }
                        }
                    }
                }
            }
        }
        BasicText("Tap a day to correct it · ticks are kept for 30 days", Modifier.padding(top = px.dp(14)), style(15, C.muted))
    }
}

/** One cell of the week grid: ✓, 1/2, Missed, Skipped, Due or Later. */
internal fun cell(list: List<DoseUi>, p: com.madroid.clockwall.ui.theme.Palette = com.madroid.clockwall.ui.theme.Palettes.Dark): Pair<String, Color> {
    if (list.isEmpty()) return "" to p.pageMuted
    val taken = list.count { it.status == DoseStatus.TAKEN }
    return when {
        taken == list.size -> "✓" to p.accent
        list.any { it.status == DoseStatus.DUE } -> "Due" to p.amber
        list.all { it.status == DoseStatus.LATER } -> "Later" to p.pageMuted
        list.all { it.status == DoseStatus.SKIPPED } -> "Skipped" to p.pageMuted
        taken == 0 && list.any { it.status == DoseStatus.MISSED } -> "Missed" to p.coral
        else -> "$taken/${list.size}" to (if (list.any { it.status == DoseStatus.MISSED }) p.coral else p.navText)
    }
}

// ---------- All medicines ----------

internal fun scheduleLine(s: WallState, m: Medicine): String {
    val times = m.times.joinToString(" and ") { slotTime(s, it) }
    val days = when (m.rule) {
        com.madroid.clockwall.health.DayRule.EVERY -> "every day"
        com.madroid.clockwall.health.DayRule.OTHER -> "every other day"
        com.madroid.clockwall.health.DayRule.WEEKDAYS -> m.weekdays.sorted().joinToString(", ") { Labels.DAYS[it].take(3) }
    }
    val until = m.end?.let { "until ${Labels.DAYS[(it.dayOfWeek.ordinal + 1) % 7].take(3)} ${it.day} ${Labels.MONTHS[it.month.ordinal].take(3)}" } ?: "ongoing"
    return listOfNotNull(times, foodLine(m.food)?.lowercase(), days, until).joinToString(" · ")
}

@Composable
private fun AllTab(s: WallState, who: String?, onAdd: () -> Unit, onEdit: (Medicine) -> Unit) {
    val px = LocalPx.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("Added on this tablet", Modifier.weight(1f), style(18, C.muted, FontWeight.Medium))
            KitButton("Add a medicine", small = true, onClick = onAdd)
        }
        val list = s.health.medicines.filter { who == null || it.who == who }
        if (list.isEmpty()) BasicText("None yet.", Modifier.padding(top = px.dp(10)), style(18, C.muted))
        list.forEach { m ->
            Row(
                Modifier.fillMaxWidth().padding(top = px.dp(8)).clip(RoundedCornerShape(px.dp(14))).background(C.nav)
                    .padding(horizontal = px.dp(20), vertical = px.dp(14)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Who(s, m.who)
                Column(Modifier.weight(1f).padding(horizontal = px.dp(12))) {
                    BasicText(if (m.dose.isEmpty()) m.name else "${m.name} ${m.dose}", style = style(21), maxLines = 1)
                    BasicText(scheduleLine(s, m), Modifier.padding(top = px.dp(2)), style(15, C.muted), maxLines = 1)
                }
                Health.daysLeft(m)?.let { d ->
                    BasicText(if (Health.runningLow(m)) "Running low" else "${d.toInt()} days left", Modifier.padding(end = px.dp(14)),
                        style(16, if (Health.runningLow(m)) Amber else C.muted))
                }
                KitButton("Edit", primary = false, small = true) { onEdit(m) }
            }
        }
        val cal = s.health.calendar.filter { who == null || it.who == who }
        if (cal.isNotEmpty()) {
            BasicText("From Google Calendar (change them on your phone)", Modifier.padding(top = px.dp(24)), style(18, C.muted, FontWeight.Medium))
            cal.forEach { d ->
                Row(Modifier.fillMaxWidth().padding(top = px.dp(8)).clip(RoundedCornerShape(px.dp(14))).background(C.nav)
                    .padding(horizontal = px.dp(20), vertical = px.dp(14)), verticalAlignment = Alignment.CenterVertically) {
                    Who(s, d.who)
                    Column(Modifier.weight(1f).padding(horizontal = px.dp(12))) {
                        BasicText(doseLine(d), style = style(21), maxLines = 1)
                        BasicText(listOfNotNull("next: " + whenLine(s, d.time), foodLine(d.food)?.lowercase()).joinToString(" · "),
                            Modifier.padding(top = px.dp(2)), style(15, C.muted), maxLines = 1)
                    }
                    BasicText("💊 event", style = style(16, C.muted))
                }
            }
        }
    }
}
