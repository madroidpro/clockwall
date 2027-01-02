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
import com.madroid.clockwall.ui.common.Field
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.common.Button as KitButton
import com.madroid.clockwall.ui.wall.tap
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlin.random.Random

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

/** "Sam · Cough syrup 5 ml · 1 pm and 8 pm, after food · every day for 5 days, from today to Tuesday 10 March · 10 doses" */
internal fun summary(s: WallState, d: Draft, start: LocalDate): String {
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
    return listOf(d.who, if (d.dose.isEmpty()) d.name else "${d.name} ${d.dose}", times, span).filter { it.isNotBlank() }.joinToString(" · ")
}

private val STEPS = listOf("Who", "What", "When", "How long")
private val DOSES = listOf("1 tablet", "2 tablets", "½ tablet", "5 ml", "10 ml", "1 drop", "1 puff")
private val SLOTS = listOf("Morning", "Afternoon", "Evening", "Night")

private fun newId(): String {
    val a = "abcdefghijklmnopqrstuvwxyz0123456789"
    return (1..12).map { a[Random.nextInt(a.length)] }.joinToString("")
}

@Composable
private fun Pick(label: String, on: Boolean, color: Color = C.mint, big: Boolean = false, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(if (big) 18 else 50))
    Box(
        Modifier.clip(shape).then(if (on) Modifier.background(color.copy(alpha = 0.22f)) else Modifier.background(C.nav))
            .border(if (on) 2.dp else 1.dp, if (on) color else C.line, shape).tap(onClick)
            .padding(horizontal = px.dp(if (big) 28 else 20), vertical = px.dp(if (big) 22 else 12)),
    ) { BasicText(label, style = style(if (big) 22 else 18, if (on) C.text else C.navText, if (on) FontWeight.Medium else FontWeight.Normal)) }
}

/**
 * Adding or changing a medicine in four steps: who, what, when, how long. Big tiles to tap, one typed word at most
 * (the keyboard's mic works there too), and a plain-words summary before Save.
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
    var someone by remember { mutableStateOf(someoneField.text.isNotEmpty()) }
    // Typed answers are read from their fields each time round.
    val draft = d.copy(
        name = nameField.text.toString(), note = noteField.text.toString(),
        who = if (someone) someoneField.text.toString() else d.who,
        dose = if (other) otherField.text.toString() else d.dose,
    )
    val start = editing?.start ?: today

    DesignScreen(Modifier.testTag(WizardTags.ROOT)) {
        val px = LocalPx.current
        Column(Modifier.fillMaxSize().padding(horizontal = px.dp(56), vertical = px.dp(32))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText(if (editing == null) "Add a medicine" else "Change ${editing.name}", style = style(32, weight = FontWeight.Medium))
                    BasicText("Step ${step + 1} of 4 · ${STEPS[step]}", Modifier.padding(top = px.dp(4)), style(18, C.muted))
                }
                if (onDelete != null) { KitButton("Remove", primary = false, small = true, onClick = onDelete); Spacer(Modifier.width(px.dp(12))) }
                KitButton("Cancel", primary = false, small = true, onClick = onClose)
            }
            Row(Modifier.padding(top = px.dp(16)).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                STEPS.indices.forEach { i ->
                    Box(Modifier.weight(1f).height(px.dp(6)).clip(RoundedCornerShape(50)).background(if (i <= step) C.mint else C.line))
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = px.dp(28))) {
                when (step) {
                    0 -> {
                        Question("Who is it for?")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(14)), verticalArrangement = Arrangement.spacedBy(px.dp(14))) {
                            s.people.forEach { p ->
                                val c = com.madroid.clockwall.ui.personColor(p.colorIndex)
                                Pick(p.name, !someone && d.who == p.name, c, big = true) { someone = false; d = d.copy(who = p.name) }
                            }
                            Pick("Someone else", someone, big = true) { someone = true }
                        }
                        if (someone || s.people.isEmpty()) {
                            if (!someone) someone = true
                            Spacer(Modifier.height(px.dp(18)))
                            Box(Modifier.width(px.dp(480))) { Field(someoneField, "Their name") }
                        }
                    }
                    1 -> {
                        Question("Which medicine?")
                        Box(Modifier.width(px.dp(640))) { Field(nameField, "Name, e.g. Cough syrup  (the keyboard's 🎤 works too)") }
                        val before = s.health.medicines.map { it.name }.distinct().take(6)
                        if (before.isNotEmpty()) {
                            BasicText("Added before", Modifier.padding(top = px.dp(16), bottom = px.dp(8)), style(16, C.muted))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(10)), verticalArrangement = Arrangement.spacedBy(px.dp(10))) {
                                before.forEach { n -> Pick(n, nameField.text.toString() == n) { nameField.setTextAndPlaceCursorAtEnd(n) } }
                            }
                        }
                        Question("How much each time?", top = 28)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(10)), verticalArrangement = Arrangement.spacedBy(px.dp(10))) {
                            DOSES.forEach { x -> Pick(x, !other && d.dose == x) { other = false; d = d.copy(dose = if (d.dose == x) "" else x) } }
                            Pick("Other…", other) { other = !other }
                        }
                        if (other) { Spacer(Modifier.height(px.dp(12))); Box(Modifier.width(px.dp(360))) { Field(otherField, "e.g. 2.5 ml or 1 sachet") } }
                        BasicText("Note (optional)", Modifier.padding(top = px.dp(24), bottom = px.dp(8)), style(16, C.muted))
                        Box(Modifier.width(px.dp(640))) { Field(noteField, "e.g. Shake well") }
                    }
                    2 -> {
                        Question("When?")
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(14))) {
                            s.settings.healthSlots.forEachIndexed { i, base ->
                                // A slot's time is the quick pick, or the medicine's own time in that part of the day.
                                val mine = d.times.firstOrNull { Health.slot(it) == Health.slot(base) }
                                val on = mine != null
                                val t = mine ?: base
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(px.dp(18)))
                                        .background(if (on) C.mint.copy(alpha = 0.18f) else C.nav)
                                        .border(if (on) 2.dp else 1.dp, if (on) C.mint else C.line, RoundedCornerShape(px.dp(18)))
                                        .tap { d = d.copy(times = if (on) d.times - t else (d.times + t).sorted()) }
                                        .padding(px.dp(20)),
                                ) {
                                    BasicText(SLOTS[i], style = style(22, weight = FontWeight.Medium))
                                    BasicText(slotTime(s, t), Modifier.padding(top = px.dp(4)), style(20, if (on) C.mint else C.muted))
                                    if (on) Row(Modifier.padding(top = px.dp(10)), horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                                        fun move(by: Int) {
                                            val n = (t + by).coerceIn(0, 24 * 60 - 15)
                                            if (Health.slot(n) == Health.slot(t)) d = d.copy(times = (d.times - t + n).sorted())
                                        }
                                        KitButton("−15", primary = false, small = true) { move(-15) }
                                        KitButton("+15", primary = false, small = true) { move(15) }
                                    }
                                }
                            }
                        }
                        Question("With food?", top = 28)
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                            Food.entries.forEach { f -> Pick(f.label, d.food == f) { d = d.copy(food = f) } }
                        }
                    }
                    else -> {
                        Question("For how long?")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(10)), verticalArrangement = Arrangement.spacedBy(px.dp(10))) {
                            Pick("Ongoing", d.length == Length.Ongoing) { d = d.copy(length = Length.Ongoing) }
                            listOf(3, 5, 7, 14).forEach { n ->
                                Pick(if (n == 14) "2 weeks" else "$n days", d.length == Length.Days(n)) { d = d.copy(length = Length.Days(n)) }
                            }
                            Pick("Until…", d.length is Length.Until) {
                                d = d.copy(length = Length.Until((d.end(start) ?: start.plus(DatePeriod(days = 6)))))
                            }
                        }
                        (d.length as? Length.Until)?.let { u ->
                            Row(Modifier.padding(top = px.dp(14)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                                KitButton("−1 day", primary = false, small = true) { if (u.day > start) d = d.copy(length = Length.Until(u.day.plus(DatePeriod(days = -1)))) }
                                BasicText("Until ${Labels.DAYS[(u.day.dayOfWeek.ordinal + 1) % 7]} ${u.day.day} ${Labels.MONTHS[u.day.month.ordinal]}", style = style(20))
                                KitButton("+1 day", primary = false, small = true) { d = d.copy(length = Length.Until(u.day.plus(DatePeriod(days = 1)))) }
                            }
                        }
                        Question("Which days?", top = 28)
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                            Pick("Every day", d.rule == DayRule.EVERY) { d = d.copy(rule = DayRule.EVERY) }
                            Pick("Some days of the week", d.rule == DayRule.WEEKDAYS) { d = d.copy(rule = DayRule.WEEKDAYS) }
                            Pick("Every other day", d.rule == DayRule.OTHER) { d = d.copy(rule = DayRule.OTHER) }
                        }
                        if (d.rule == DayRule.WEEKDAYS) Row(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                            listOf(1, 2, 3, 4, 5, 6, 0).forEach { i ->
                                Pick(Labels.DAYS[i].take(3), i in d.weekdays) { d = d.copy(weekdays = if (i in d.weekdays) d.weekdays - i else d.weekdays + i) }
                            }
                        }
                        if (editing != null) {
                            Question("How much is left? (optional)", top = 28)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                                val step1 = Health.amount(draft.dose) ?: 1.0
                                KitButton("−", primary = false, small = true) { d = d.copy(supply = d.supply?.let { maxOf(0.0, it - step1 * 5) }) }
                                BasicText(d.supply?.let { "${fmt(it)} ${unitOf(draft.dose)} · about ${(it / (step1 * maxOf(0.01, draft.build("x", start).perDay))).toInt()} days" } ?: "Not counted",
                                    style = style(20))
                                KitButton("+", primary = false, small = true) { d = d.copy(supply = (d.supply ?: 0.0) + step1 * 5) }
                                if (d.supply != null) KitButton("Don't count", primary = false, small = true) { d = d.copy(supply = null) }
                            }
                            BasicText("Each dose ticked taken counts down; shown under Running low 3 days before it runs out.",
                                Modifier.padding(top = px.dp(6)), style(15, C.muted))
                        }
                        if (draft.ready(0) && draft.ready(1) && draft.ready(2)) {
                            Column(Modifier.padding(top = px.dp(28)).fillMaxWidth().clip(RoundedCornerShape(px.dp(16))).background(C.nav).padding(px.dp(20))) {
                                BasicText("Summary", style = style(16, C.muted))
                                BasicText(summary(s, draft, start), Modifier.padding(top = px.dp(6)), style(20))
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = px.dp(16)), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) KitButton("Back", primary = false) { step-- }
                Spacer(Modifier.weight(1f))
                val ok = draft.ready(step)
                if (step < 3) Box(Modifier.testTag(WizardTags.NEXT)) { KitButton("Next", enabled = ok) { step++ } }
                else Box(Modifier.testTag(WizardTags.SAVE)) {
                    KitButton("Save", enabled = ok && (0..2).all(draft::ready)) { onSave(draft.build(editing?.id ?: newId(), start, editing)) }
                }
            }
        }
    }
}

@Composable
private fun Question(text: String, top: Int = 0) {
    val px = LocalPx.current
    BasicText(text, Modifier.padding(top = px.dp(top), bottom = px.dp(14)), style(24, weight = FontWeight.Medium))
}

private fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else ((v * 10).toInt() / 10.0).toString()

private fun unitOf(dose: String): String = Regex("[A-Za-z]+").find(dose)?.value?.let {
    when (it.lowercase()) { "tablet" -> "tablets"; "drop" -> "drops"; "puff" -> "puffs"; else -> it }
} ?: "doses"
