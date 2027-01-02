package com.madroid.clockwall.ui.health

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.health.DayRule
import com.madroid.clockwall.health.Food
import com.madroid.clockwall.health.Health
import com.madroid.clockwall.health.Medicine
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.DesignScreen
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.wall.tap
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlin.random.Random
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay

object WizardTags {
    const val ROOT = "med-wizard"
    const val NEXT = "med-next"
    const val SAVE = "med-save"
}

/** How long a course lasts: ongoing, a number of days, or until a day. */
internal sealed interface Length {
    data object Ongoing : Length
    data class Days(val n: Int) : Length
    data class Until(val day: LocalDate) : Length
}

/** The wizard's answers so far; [build] turns them into a medicine. Pure, so tests can check it. */
internal data class Draft(
    val who: String = "",
    val name: String = "",
    val dose: String = "",
    val note: String = "",
    val times: List<Int> = emptyList(),
    val food: Food = Food.ANY,
    val length: Length = Length.Ongoing,
    val rule: DayRule = DayRule.EVERY,
    val weekdays: Set<Int> = emptySet(),
    val supply: Double? = null,
) {
    override fun toString() = "Draft"

    fun ready(step: Int): Boolean = when (step) {
        0 -> who.isNotBlank()
        1 -> name.isNotBlank()
        2 -> times.isNotEmpty()
        else -> rule != DayRule.WEEKDAYS || weekdays.isNotEmpty()
    }

    fun end(start: LocalDate): LocalDate? = when (val l = length) {
        Length.Ongoing -> null
        is Length.Days -> Health.courseEnd(start, l.n)
        is Length.Until -> maxOf(l.day, start)
    }

    fun build(id: String, start: LocalDate, keep: Medicine? = null): Medicine = Medicine(
        id, name.trim().take(60), dose.trim().take(30), who.trim().take(30), times.distinct().sorted(), food, rule,
        if (rule == DayRule.WEEKDAYS) weekdays else emptySet(), start, end(start), note.trim().take(80), supply, keep?.warnDays ?: 3,
    )

    companion object {
        fun of(m: Medicine, today: LocalDate): Draft = Draft(
            m.who, m.name, m.dose, m.note, m.times, m.food,
            m.end?.let { e -> if (e >= today) Length.Until(e) else Length.Days(m.start.daysUntil(e) + 1) } ?: Length.Ongoing,
            m.rule, m.weekdays, m.supply,
        )
    }
}

/** The summary's two parts: "Sam · Cough syrup 5 ml", then when and for how long. */
internal fun summaryParts(s: WallState, d: Draft, start: LocalDate): Pair<String, String> {
    val today = s.clock.parts(s.today).date
    fun day(x: LocalDate) = (if (x == today) "today" else "${Labels.DAYS[(x.dayOfWeek.ordinal + 1) % 7]} ${x.day} ${Labels.MONTHS[x.month.ordinal]}")
    val times = d.times.sorted().joinToString(" and ") { slotTime(s, it) } + (foodLine(d.food)?.let { ", " + it.lowercase() } ?: "")
    val days = when (d.rule) {
        DayRule.EVERY -> "every day"
        DayRule.OTHER -> "every other day"
        DayRule.WEEKDAYS -> "on " + d.weekdays.sorted().joinToString(", ") { Labels.DAYS[it].take(3) }
    }
    val end = d.end(start)
    val span = if (end == null) "$days, from ${day(start)}, ongoing" else {
        val n = start.daysUntil(end) + 1
        val m = d.build("x", start)
        val doses = (0 until n).count { m.takenOn(start.plus(DatePeriod(days = it))) } * d.times.size
        "$days${if (d.rule == DayRule.EVERY) " for $n ${if (n == 1) "day" else "days"}" else ""}, from ${day(start)} to ${day(end)} · $doses ${if (doses == 1) "dose" else "doses"}"
    }
    return listOf(d.who, whatLine(d)).filter { it.isNotBlank() }.joinToString(" · ") to "$times · $span"
}

/** "Sam · Cough syrup 5 ml · 1 pm and 8 pm, after food · every day for 5 days, from today to Tuesday 10 March · 10 doses" */
internal fun summary(s: WallState, d: Draft, start: LocalDate): String = summaryParts(s, d, start).let { "${it.first} · ${it.second}" }

private fun whatLine(d: Draft) = if (d.dose.isBlank()) d.name.trim() else "${d.name.trim()} ${d.dose.trim()}"

private val STEPS = listOf("Who", "What", "When", "How long")
private val DOSES = listOf("1 tablet", "2 tablets", "½ tablet", "5 ml", "10 ml", "1 drop", "1 puff")
private val SLOTS = listOf("Morning", "Afternoon", "Evening", "Night")

// Colours from docs/designs/MedStep*.dc.html
private val Dim: Color @Composable @ReadOnlyComposable get() = C.x.dim
private val TileOff: Color @Composable @ReadOnlyComposable get() = C.x.tile
private val TileLine: Color @Composable @ReadOnlyComposable get() = C.x.tileLine
private val Ring: Color @Composable @ReadOnlyComposable get() = C.x.ring
private val Step: Color @Composable @ReadOnlyComposable get() = C.x.step
private val HintOff: Color @Composable @ReadOnlyComposable get() = C.x.hint
private val HintOn: Color @Composable @ReadOnlyComposable get() = C.x.accentLine
private val Dashed: Color @Composable @ReadOnlyComposable get() = C.x.ring
private val Grey: Color @Composable @ReadOnlyComposable get() = C.x.grey

private fun newId(): String {
    val a = "abcdefghijklmnopqrstuvwxyz0123456789"
    return (1..12).map { a[Random.nextInt(a.length)] }.joinToString("")
}

private fun shortDay(x: LocalDate) = "${Labels.DAYS[(x.dayOfWeek.ordinal + 1) % 7].take(3)} ${x.day}"

/** A round initial in the person's colour, as in the People designs. */
@Composable
private fun Av(name: String, color: Color, size: Int, font: Int) {
    val px = LocalPx.current
    Box(Modifier.size(px.dp(size)).clip(CircleShape).background(color).border(2.dp, C.bg, CircleShape), contentAlignment = Alignment.Center) {
        BasicText(name.trim().take(1).uppercase().ifEmpty { "?" }, style = style(font, C.onMint, FontWeight.SemiBold))
    }
}

/** The design's buttons: Next and Save filled, Back and Cancel outlined. */
@Composable
private fun DButton(label: String, primary: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(12))
    BasicText(
        label,
        Modifier.clip(shape).alpha(if (enabled) 1f else 0.45f)
            .then(if (primary) Modifier.background(C.mint) else Modifier.border(1.dp, Ring, shape))
            .tap { if (enabled) onClick() }
            .padding(horizontal = px.dp(if (primary) 30 else 18), vertical = px.dp(if (primary) 12 else 10)),
        style(if (primary) 17 else 16, if (primary) C.onMint else C.text, if (primary) FontWeight.Medium else FontWeight.Normal),
    )
}

/** A choice chip: 46 tall, filled mint when picked. */
@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(19))
    Box(
        Modifier.height(px.dp(46)).clip(shape).then(if (on) Modifier.background(C.mint) else Modifier.border(1.dp, Ring, shape))
            .tap(onClick).padding(horizontal = px.dp(15)),
        contentAlignment = Alignment.Center,
    ) { BasicText(label, style = style(17, if (on) C.onMint else C.text, if (on) FontWeight.Medium else FontWeight.Normal)) }
}

@Composable
private fun Label(text: String, top: Int = 0, bottom: Int = 10) {
    val px = LocalPx.current
    BasicText(text, Modifier.padding(top = px.dp(top), bottom = px.dp(bottom)), style(15, C.muted))
}

/** A text box as in the design: [big] is the medicine's name, 60 tall with a mint border. */
@Composable
private fun TextBox(state: TextFieldState, hint: String, big: Boolean = false, trailing: String? = null) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(12))
    val size = if (big) 24 else 18
    Row(
        Modifier.fillMaxWidth().height(px.dp(if (big) 60 else 52)).clip(shape)
            .border(if (big) 2.dp else 1.dp, if (big) C.mint else Ring, shape).padding(horizontal = px.dp(18)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (state.text.isEmpty()) BasicText(hint, style = style(size, C.muted), maxLines = 1)
            BasicTextField(
                state, Modifier.fillMaxWidth(), textStyle = style(size), lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(C.mint), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        if (trailing != null) BasicText(trailing, Modifier.padding(start = px.dp(12)), style(15, C.muted))
    }
}

private fun DrawScope.tick(color: Color) {
    val w = size.width
    val p = androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.21f, w * 0.52f); lineTo(w * 0.38f, w * 0.70f); lineTo(w * 0.79f, w * 0.29f) }
    drawPath(p, color, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** ✓ Who —— ② What —— ③ When —— ④ How long. A finished step can be tapped to go back to it. */
@Composable
private fun Steps(step: Int, onPick: (Int) -> Unit) {
    val px = LocalPx.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(26))) {
        STEPS.forEachIndexed { i, name ->
            if (i > 0) Box(Modifier.width(px.dp(34)).height(1.dp).background(Ring))
            Row(Modifier.tap { if (i < step) onPick(i) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(px.dp(30)).clip(CircleShape).background(if (i <= step) C.mint else Step), contentAlignment = Alignment.Center) {
                    val on = C.onMint
                    if (i < step) Canvas(Modifier.size(px.dp(18))) { tick(on) }
                    else BasicText("${i + 1}", style = style(15, if (i == step) C.onMint else C.muted, FontWeight.SemiBold))
                }
                BasicText(name, Modifier.padding(start = px.dp(10)),
                    style(16, if (i == step) C.text else if (i < step) C.navText else C.muted, if (i == step) FontWeight.SemiBold else FontWeight.Normal))
            }
        }
    }
}

/**
 * Adding or changing a medicine in four steps: who, what, when, how long. A card over the dimmed screen behind it,
 * with big tiles to tap standing up, one typed word at most (the keyboard's mic works there too), and a plain-words
 * summary before Save. Drawn to docs/designs/MedStep1–4. It closes by itself after 10 minutes without a touch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicineWizard(s: WallState, editing: Medicine?, onSave: (Medicine) -> Unit, onDelete: (() -> Unit)?, onClose: () -> Unit) {
    val today = s.clock.parts(s.today).date
    var d by remember { mutableStateOf(editing?.let { Draft.of(it, today) } ?: Draft()) }
    var step by remember { mutableIntStateOf(0) }
    val nameField = rememberTextFieldState(editing?.name ?: "")
    val noteField = rememberTextFieldState(editing?.note ?: "")
    val otherField = rememberTextFieldState(editing?.dose?.takeIf { it.isNotEmpty() && it !in DOSES } ?: "")
    val someoneField = rememberTextFieldState(editing?.who?.takeIf { w -> s.people.none { it.name == w } } ?: "")
    var other by remember { mutableStateOf(otherField.text.isNotEmpty()) }
    var someone by remember { mutableStateOf(someoneField.text.isNotEmpty() || s.people.isEmpty()) }
    var timeEditing by remember { mutableStateOf<Int?>(null) }       // which slot's time is being changed
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(touched) { delay(WIZARD_IDLE_MS); onClose() }
    // Typed answers are read from their fields each time round.
    val draft = d.copy(
        name = nameField.text.toString(), note = noteField.text.toString(),
        who = if (someone) someoneField.text.toString() else d.who,
        dose = if (other) otherField.text.toString() else d.dose,
    )
    val start = editing?.start ?: today
    val grey = Grey
    fun colorOf(who: String) = s.people.firstOrNull { it.name == who }?.let { com.madroid.clockwall.ui.personColor(it.colorIndex) } ?: grey

    DesignScreen(
        Modifier.testTag(WizardTags.ROOT)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); touched++ } } }
            .tap {},
        background = Dim,
    ) {
        val px = LocalPx.current
        Column(
            Modifier.fillMaxSize().padding(horizontal = px.dp(64), vertical = px.dp(41)).clip(RoundedCornerShape(px.dp(15))).background(C.bg)
                .padding(start = px.dp(30), end = px.dp(30), top = px.dp(26), bottom = px.dp(20)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(if (editing == null) "Add a medicine" else "Change a medicine", Modifier.weight(1f), style(30, weight = FontWeight.Light), maxLines = 1)
                Steps(step) { step = it; timeEditing = null }
                Spacer(Modifier.width(px.dp(26)))
                DButton("Cancel", primary = false, onClick = onClose)
            }
            val question = when (step) {
                0 -> "Who is it for?"
                1 -> "What is it, and how much?"
                2 -> if (draft.who.isNotBlank()) "When should ${draft.who.trim()} take it?" else "When should they take it?"
                else -> "For how long?"
            }
            BasicText(question, Modifier.padding(top = px.dp(30), bottom = px.dp(20)), style(26))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                when (step) {
                    0 -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(16)), verticalArrangement = Arrangement.spacedBy(px.dp(16))) {
                            s.people.forEach { p ->
                                val c = com.madroid.clockwall.ui.personColor(p.colorIndex)
                                val on = !someone && d.who == p.name
                                Column(
                                    Modifier.width(px.dp(200)).height(px.dp(170)).clip(RoundedCornerShape(px.dp(18)))
                                        .then(if (on) Modifier.background(c) else Modifier.background(TileOff).border(1.dp, TileLine, RoundedCornerShape(px.dp(18))))
                                        // A tap on a person goes straight on to the next step.
                                        .tap { someone = false; d = d.copy(who = p.name); step = 1 },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                                ) {
                                    Box(Modifier.size(px.dp(74)).clip(CircleShape).background(c).border(2.dp, if (on) c else C.bg, CircleShape), contentAlignment = Alignment.Center) {
                                        BasicText(p.name.take(1).uppercase(), style = style(38, C.onMint, FontWeight.SemiBold))
                                    }
                                    BasicText(p.name, Modifier.padding(top = px.dp(14)), style(22, if (on) C.onMint else C.text, if (on) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1)
                                }
                            }
                            Column(
                                Modifier.width(px.dp(200)).height(px.dp(170)).clip(RoundedCornerShape(px.dp(18)))
                                    .then(if (someone) Modifier.background(C.mint.copy(alpha = 0.12f)) else Modifier)
                                    .dashed(if (someone) C.mint else Dashed, px.dp(18))
                                    .tap { someone = true },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                BasicText("+", style = style(40, C.mint, FontWeight.Light))
                                BasicText("Someone else", Modifier.padding(top = px.dp(4)), style(19))
                                BasicText("A name just for this", Modifier.padding(top = px.dp(6)), style(14, C.muted))
                            }
                        }
                        if (someone) {
                            Label("Their name", top = 24, bottom = 8)
                            Box(Modifier.width(px.dp(520))) { TextBox(someoneField, "e.g. Grandma") }
                        }
                    }
                    1 -> Row(horizontalArrangement = Arrangement.spacedBy(px.dp(40))) {
                        Column(Modifier.weight(1f)) {
                            Label("Medicine", bottom = 8)
                            TextBox(nameField, "e.g. Cough syrup", big = true, trailing = "🎤 the keyboard's mic works too")
                            val before = s.health.medicines.map { it.name }.distinct().take(6)
                            if (before.isNotEmpty()) {
                                Label("Added before (tap to use again)", top = 22)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(10)), verticalArrangement = Arrangement.spacedBy(px.dp(10))) {
                                    before.forEach { n ->
                                        val on = nameField.text.toString() == n
                                        Row(
                                            Modifier.height(px.dp(44)).clip(RoundedCornerShape(px.dp(22)))
                                                .then(if (on) Modifier.background(C.mint.copy(alpha = 0.2f)) else Modifier)
                                                .border(1.dp, if (on) C.mint else Ring, RoundedCornerShape(px.dp(22)))
                                                .tap { nameField.setTextAndPlaceCursorAtEnd(n) }.padding(horizontal = px.dp(16)),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            PillIcon(px.dp(18), C.mint)
                                            BasicText(n, Modifier.padding(start = px.dp(8)), style(17))
                                        }
                                    }
                                }
                            }
                        }
                        Column(Modifier.width(px.dp(430))) {
                            Label("How much each time")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(10)), verticalArrangement = Arrangement.spacedBy(px.dp(10))) {
                                DOSES.forEach { x -> Chip(x, !other && d.dose == x) { other = false; d = d.copy(dose = if (d.dose == x) "" else x) } }
                                Chip("Other…", other) { other = !other }
                            }
                            if (other) { Spacer(Modifier.height(px.dp(12))); TextBox(otherField, "e.g. 2.5 ml or 1 sachet") }
                            Label("Note (optional)", top = 24)
                            TextBox(noteField, "e.g. shake well")
                        }
                    }
                    2 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(16))) {
                            s.settings.healthSlots.forEachIndexed { i, base ->
                                // A slot's time is the quick pick, or the medicine's own time in that part of the day.
                                val mine = d.times.firstOrNull { Health.slot(it) == Health.slot(base) }
                                val on = mine != null
                                val t = mine ?: base
                                val shape = RoundedCornerShape(px.dp(18))
                                Column(
                                    Modifier.width(px.dp(230)).height(px.dp(150)).clip(shape)
                                        .then(if (on) Modifier.background(C.mint) else Modifier.background(TileOff).border(1.dp, TileLine, shape))
                                        .then(if (timeEditing == i) Modifier.border(3.dp, C.text, shape) else Modifier)
                                        .tap { d = d.copy(times = if (on) d.times - t else (d.times + t).sorted()); if (on && timeEditing == i) timeEditing = null }
                                        .padding(px.dp(20)),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        BasicText(SLOTS[i], Modifier.weight(1f), style(23, if (on) C.onMint else C.text, if (on) FontWeight.SemiBold else FontWeight.Normal))
                                        val mint = C.mint
                                        if (on) Box(Modifier.size(px.dp(30)).clip(CircleShape).background(C.onMint), contentAlignment = Alignment.Center) {
                                            Canvas(Modifier.size(px.dp(18))) { tick(mint) }
                                        } else Box(Modifier.size(px.dp(28)).border(2.dp, Ring, CircleShape))
                                    }
                                    // The time is its own target: tapping it changes the time (and picks the slot).
                                    Column(Modifier.tap {
                                        if (!on) d = d.copy(times = (d.times + t).sorted())
                                        timeEditing = if (timeEditing == i) null else i
                                    }) {
                                        BasicText(s.labels.time(s.today + t * 60_000L, full = true), style = style(30, if (on) C.onMint else C.text, FontWeight.Light))
                                        BasicText("tap the time to change it", style = style(14, if (on) HintOn else HintOff))
                                    }
                                }
                            }
                        }
                        timeEditing?.let { i ->
                            val base = s.settings.healthSlots[i]
                            val t = d.times.firstOrNull { Health.slot(it) == Health.slot(base) }
                            if (t == null) { timeEditing = null; return@let }
                            fun move(by: Int) {
                                val n = (t + by).coerceIn(0, 24 * 60 - 5)
                                if (Health.slot(n) == Health.slot(t)) d = d.copy(times = (d.times - t + n).sorted())
                            }
                            Row(Modifier.padding(top = px.dp(16)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                                BasicText("${SLOTS[i]} at", style = style(18, C.muted))
                                Chip("− 15 min", false) { move(-15) }
                                Chip("− 5", false) { move(-5) }
                                BasicText(s.labels.time(s.today + t * 60_000L, full = true), Modifier.width(px.dp(130)), style(26).copy(textAlign = TextAlign.Center))
                                Chip("+ 5", false) { move(5) }
                                Chip("+ 15 min", false) { move(15) }
                                DButton("Done", primary = false) { timeEditing = null }
                            }
                        }
                        Label("With food?", top = 26)
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                            Food.entries.forEach { f -> Chip(f.label, d.food == f) { d = d.copy(food = f) } }
                        }
                    }
                    else -> {
                        val lengths = listOf<Pair<Length, String>>(Length.Ongoing to "Ongoing") +
                            listOf(3, 5, 7, 14).map { Length.Days(it) to (if (it == 14) "2 weeks" else "$it days") }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(14)), verticalArrangement = Arrangement.spacedBy(px.dp(14))) {
                            lengths.forEach { (l, label) ->
                                val sub = when (l) { Length.Ongoing -> "No end date"; else -> "until " + shortDay(d.copy(length = l).end(start)!!) }
                                LengthTile(label, sub, d.length == l) { d = d.copy(length = l) }
                            }
                            val until = d.length as? Length.Until
                            LengthTile("Until…", until?.let { "until " + shortDay(it.day) } ?: "pick a date", until != null) {
                                if (until == null) d = d.copy(length = Length.Until(d.end(start) ?: start.plus(DatePeriod(days = 9))))
                            }
                        }
                        (d.length as? Length.Until)?.let { u ->
                            Row(Modifier.padding(top = px.dp(14)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                                BasicText("Last day", style = style(18, C.muted))
                                Chip("− 1 day", false) { if (u.day > start) d = d.copy(length = Length.Until(u.day.plus(DatePeriod(days = -1)))) }
                                BasicText("${Labels.DAYS[(u.day.dayOfWeek.ordinal + 1) % 7]} ${u.day.day} ${Labels.MONTHS[u.day.month.ordinal]}", style = style(20))
                                Chip("+ 1 day", false) { d = d.copy(length = Length.Until(u.day.plus(DatePeriod(days = 1)))) }
                                Chip("+ 1 week", false) { d = d.copy(length = Length.Until(u.day.plus(DatePeriod(days = 7)))) }
                            }
                        }
                        Label("Which days", top = 24)
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                            Chip("Every day", d.rule == DayRule.EVERY) { d = d.copy(rule = DayRule.EVERY) }
                            Chip("Some days of the week", d.rule == DayRule.WEEKDAYS) { d = d.copy(rule = DayRule.WEEKDAYS) }
                            Chip("Every other day", d.rule == DayRule.OTHER) { d = d.copy(rule = DayRule.OTHER) }
                        }
                        if (d.rule == DayRule.WEEKDAYS) Row(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                            listOf(1, 2, 3, 4, 5, 6, 0).forEach { i ->
                                Chip(Labels.DAYS[i].take(3), i in d.weekdays) { d = d.copy(weekdays = if (i in d.weekdays) d.weekdays - i else d.weekdays + i) }
                            }
                        }
                        if (draft.ready(0) && draft.ready(1) && draft.ready(2) && draft.ready(3)) {
                            val (title, rest) = summaryParts(s, draft, start)
                            Row(
                                Modifier.padding(top = px.dp(24)).fillMaxWidth().clip(RoundedCornerShape(px.dp(14))).background(C.mint.copy(alpha = 0.1f))
                                    .border(1.dp, HintOn, RoundedCornerShape(px.dp(14))).padding(horizontal = px.dp(20), vertical = px.dp(16)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Av(draft.who, colorOf(draft.who.trim()), 48, 24)
                                Column(Modifier.padding(start = px.dp(16))) {
                                    BasicText(title, style = style(21))
                                    BasicText(rest, Modifier.padding(top = px.dp(2)), style(16, C.mint))
                                }
                            }
                        }
                        if (editing != null) {
                            Label("How much is left (optional)", top = 24)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                                val step1 = Health.amount(draft.dose) ?: 1.0
                                Chip("−", false) { d = d.copy(supply = d.supply?.let { maxOf(0.0, it - step1 * 5) }) }
                                BasicText(d.supply?.let { "${fmt(it)} ${unitOf(draft.dose)} · about ${(it / (step1 * maxOf(0.01, draft.build("x", start).perDay))).toInt()} days" } ?: "Not counted",
                                    style = style(20))
                                Chip("+", false) { d = d.copy(supply = (d.supply ?: 0.0) + step1 * 5) }
                                if (d.supply != null) Chip("Don't count", false) { d = d.copy(supply = null) }
                            }
                            BasicText("Each dose ticked taken counts down; it shows under Running low 3 days before it runs out.",
                                Modifier.padding(top = px.dp(6)), style(15, C.muted))
                        }
                    }
                }
            }
            // Footer: what's been chosen so far, then Back and Next (or Save).
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
            Row(Modifier.fillMaxWidth().padding(top = px.dp(16)), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (step == 3) BasicText("Check it, then save. It can be changed later in Settings → Medicines.", style = style(17, C.muted))
                    else if (draft.who.isNotBlank()) {
                        BasicText("So far:", style = style(17, C.muted))
                        Spacer(Modifier.width(px.dp(8)))
                        Av(draft.who, colorOf(draft.who.trim()), 24, 12)
                        val parts = listOfNotNull(
                            draft.who.trim(),
                            whatLine(draft).takeIf { step >= 1 && it.isNotBlank() },
                            if (step >= 2 && draft.times.isNotEmpty()) draft.times.sorted().joinToString(" and ") { slotTime(s, it) } + (foodLine(draft.food)?.let { ", " + it.lowercase() } ?: "") else null,
                        )
                        BasicText(parts.joinToString(" · "), Modifier.padding(start = px.dp(8)), style(17), maxLines = 1)
                    }
                }
                // Changing one: Remove sits down here, away from Next, so the title keeps its room.
                if (onDelete != null) { DButton("Remove", primary = false, onClick = onDelete); Spacer(Modifier.width(px.dp(14))) }
                if (step > 0) { DButton("Back", primary = false) { step--; timeEditing = null }; Spacer(Modifier.width(px.dp(14))) }
                val ok = draft.ready(step)
                if (step < 3) Box(Modifier.testTag(WizardTags.NEXT)) { DButton("Next", primary = true, enabled = ok) { step++; timeEditing = null } }
                else Box(Modifier.testTag(WizardTags.SAVE)) {
                    DButton("Save", primary = true, enabled = ok && (0..2).all(draft::ready)) { onSave(draft.build(editing?.id ?: newId(), start, editing)) }
                }
            }
        }
    }
}

@Composable
private fun LengthTile(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(16))
    Column(
        Modifier.width(px.dp(170)).height(px.dp(110)).clip(shape)
            .then(if (on) Modifier.background(C.mint) else Modifier.background(TileOff).border(1.dp, TileLine, shape))
            .tap(onClick).padding(px.dp(18)),
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(title, style = style(22, if (on) C.onMint else C.text, if (on) FontWeight.SemiBold else FontWeight.Normal))
        BasicText(sub, Modifier.padding(top = px.dp(4)), style(15, if (on) C.onMint else C.muted))
    }
}

/** A dashed rounded border, for the "Someone else" tile. */
private fun Modifier.dashed(color: Color, radius: androidx.compose.ui.unit.Dp) = drawBehind {
    val r = radius.toPx()
    drawRoundRect(color, style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
}

/** The wizard waits longer than the page, for typing. */
private const val WIZARD_IDLE_MS = 600_000L

private fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else ((v * 10).toInt() / 10.0).toString()

private fun unitOf(dose: String): String = Regex("[A-Za-z]+").find(dose)?.value?.let {
    when (it.lowercase()) { "tablet" -> "tablets"; "drop" -> "drops"; "puff" -> "puffs"; else -> it }
} ?: "doses"
