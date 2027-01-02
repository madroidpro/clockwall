package com.madroid.clockwall.ui.meals

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.events.Labels
import com.madroid.clockwall.meals.Dish
import com.madroid.clockwall.meals.Entry
import com.madroid.clockwall.meals.Kind
import com.madroid.clockwall.meals.Meal
import com.madroid.clockwall.meals.Meals
import com.madroid.clockwall.meals.Slot
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.DesignScreen
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.overlays.OverlaySheet
import com.madroid.clockwall.ui.personColor
import com.madroid.clockwall.ui.theme.LocalWall
import com.madroid.clockwall.ui.theme.WallColors
import com.madroid.clockwall.ui.theme.text
import com.madroid.clockwall.ui.wall.Line
import com.madroid.clockwall.ui.wall.tap
import kotlinx.coroutines.delay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import com.madroid.clockwall.ui.common.Button as KitButton

/*
 * Meal plan (Android only; docs/designs/Meal*.dc.html): the week's breakfast, lunch and dinner. The wall shows the next
 * meal; the page shows the week; tapping a meal opens the picker, favourites first. Kept on this tablet only.
 */

const val MEAL_CLOSE_MS = 120_000L

object MealTags {
    const val BUTTON = "meal-button"
    const val CARD = "meal-card"
    const val PAGE = "meal-page"
    const val PICKER = "meal-picker"
    const val COPY = "meal-copy"
    const val FILL = "meal-fill"
    const val USE = "meal-use"
    const val SHUFFLE = "meal-shuffle"
    const val SAVE = "meal-save"
    const val CLEAR = "meal-clear"
    const val PREV = "meal-prev"
    const val NEXT = "meal-next"
    const val REPEAT = "meal-repeat"
    const val FIELD = "meal-field"
    /** A grid cell: "meal-cell-<day index>-<slot key>". */
    fun cell(day: Int, slot: Slot) = "meal-cell-$day-${slot.key}"
    fun fav(name: String) = "meal-fav-$name"
    fun quick(kind: Kind) = "meal-quick-${kind.key}"
    fun eater(name: String) = "meal-eater-$name"
}

interface MealActions {
    fun set(slot: Slot, meal: Meal?, date: LocalDate?, weekday: Int?)
    fun addAll(entries: List<Entry>)
    /** Runs [then] once changing the plan is allowed: at once, or after the PIN in kiosk when Settings asks for it. */
    fun guardEdit(then: () -> Unit) { then() }
}

private val Dash = Color(0xFF36505F)
private val Tile = Color(0x0DFFFFFF)
private val TileLine = Color(0xFF2C4150)
private val TodayTile = Color(0x21A8D8CC)
private val Ghost = Color(0x12A8D8CC)
private val HintOff = Color(0xFF6F8793)
private val CardBg = Color(0xFF183029)
private val CardLine = Color(0xFF2C5A4E)
private val Dim = Color(0xB8060A0E)

/** A fork and knife, drawn (the 🍽 emoji differs by tablet). */
@Composable
fun ForkIcon(size: Dp, color: Color = WallColors.mint) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val st = w * 0.075f
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(w * x1, w * y1), Offset(w * x2, w * y2), st, StrokeCap.Round)
        line(0.29f, 0.12f, 0.29f, 0.40f); line(0.46f, 0.12f, 0.46f, 0.40f); line(0.375f, 0.42f, 0.375f, 0.88f)
        drawArc(color, 0f, 180f, false, Offset(w * 0.29f, w * 0.32f), androidx.compose.ui.geometry.Size(w * 0.17f, w * 0.17f), style = Stroke(st))
        val knife = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.71f, w * 0.88f); lineTo(w * 0.71f, w * 0.12f)
            cubicTo(w * 0.62f, w * 0.18f, w * 0.58f, w * 0.32f, w * 0.58f, w * 0.44f); lineTo(w * 0.71f, w * 0.54f)
        }
        drawPath(knife, color, style = Stroke(st, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** The tap bar's Meals button. */
@Composable
fun MealButton(onClick: () -> Unit) {
    val w = LocalWall.current
    Row(
        Modifier.testTag(MealTags.BUTTON).clip(RoundedCornerShape(w.vw(0.6f))).background(Color(0xE62A3D4B)).tap(onClick)
            .padding(horizontal = w.vw(1.4f), vertical = w.vw(0.8f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ForkIcon(w.vw(1.6f), WallColors.text)
        Spacer(Modifier.width(w.vw(0.7f)))
        Line("Meals", w.text(1.3f, weight = FontWeight.Medium))
    }
}

/** "Dinner tonight", "Lunch today", "Breakfast tomorrow": what the wall card's first line says. */
internal fun mealHead(s: WallState): String? {
    val (slot, _) = s.meals.next ?: return null
    val day = when {
        s.meals.nextIsTomorrow -> "tomorrow"
        slot == Slot.DINNER -> "tonight"
        else -> "today"
    }
    return "${slot.label} $day"
}

internal fun mealLine(m: Meal): String = listOf(m.icon, m.title).filter { it.isNotEmpty() }.joinToString(" ")

/** The event strip's meal card (layout A), in the shape of the strip's other cards. */
@Composable
fun MealCard(s: WallState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val head = mealHead(s) ?: return
    val meal = s.meals.next!!.second
    val w = LocalWall.current
    Column(
        modifier.testTag(MealTags.CARD).clip(RoundedCornerShape(w.vw(0.75f))).background(CardBg)
            .border(1.dp, CardLine, RoundedCornerShape(w.vw(0.75f))).tap(onOpen).padding(horizontal = w.vw(1.3f), vertical = w.vw(1f)),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ForkIcon(w.vw(1.3f)); Spacer(Modifier.width(w.vw(0.5f))); Line(head, w.text(1.1f, WallColors.mint))
        }
        com.madroid.clockwall.ui.wall.FitText(mealLine(meal), 1.7f, 1.1f, { v -> w.text(v) }, Modifier.fillMaxWidth().padding(top = w.vw(0.3f)))
    }
}

/** The meal in the free chip spot (layouts without an event strip), when no timer or dose needs it. */
@Composable
fun MealChip(s: WallState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val head = mealHead(s) ?: return
    val meal = s.meals.next!!.second
    val w = LocalWall.current
    Row(
        modifier.testTag(MealTags.CARD).alpha(if (s.night) 0.8f else 1f).width(w.vw(18f)).height(w.vw(7.8f))
            .clip(RoundedCornerShape(w.vw(1.4f))).background(Color(0xE6121D25))
            .border(w.vw(0.12f), WallColors.mint.copy(alpha = 0.55f), RoundedCornerShape(w.vw(1.4f)))
            .tap(onOpen).padding(horizontal = w.vw(1.3f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(w.vw(3.8f)).clip(CircleShape).background(WallColors.mint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            ForkIcon(w.vw(2.3f))
        }
        Spacer(Modifier.width(w.vw(0.9f)))
        Column(Modifier.weight(1f)) {
            com.madroid.clockwall.ui.wall.FitText(head, 1.35f, 0.9f, { v -> w.text(v, WallColors.mint, FontWeight.Medium) }, Modifier.fillMaxWidth())
            com.madroid.clockwall.ui.wall.FitText(mealLine(meal), 1.15f, 0.9f, { v -> w.text(v) }, Modifier.fillMaxWidth().padding(top = w.vw(0.35f)))
        }
    }
}

// ---------- The week ----------

internal fun slotsOf(s: WallState) = Slot.entries.filter { it in s.settings.mealSlots }

internal fun dateMs(s: WallState, d: LocalDate) = s.clock.ms(d.year, d.month.ordinal, d.day, 0, 0)

/** 🍽 events for the 7 days from [start]: from the whole calendar when there is one, else the ones the wall has. */
internal fun plateEvents(s: WallState, start: LocalDate): List<com.madroid.clockwall.model.Event> {
    if (!s.settings.mealsFromCalendar) return emptyList()
    val from = dateMs(s, start)
    val to = dateMs(s, start.plus(DatePeriod(days = 7)))
    // The whole calendar covers any week; the wall's own events are added so nothing it shows goes missing.
    val all = s.source?.expand(from, to, s.clock).orEmpty().filter { Meals.isMealTitle(it.title) } + s.meals.events.filter { it.start < to && it.end > from }
    return all.distinctBy { Triple(it.title, it.start, it.who) }
}

internal fun weekOf(s: WallState, start: LocalDate) =
    Meals.week(start, s.meals.data.entries, plateEvents(s, start), s.settings.people.map { it.name }, s.clock)

private fun dayLabel(d: LocalDate) = "${Labels.DAYS[Meals.weekday(d)].take(3)} ${d.day}"

/** What's being picked: a slot on a day, with its meal so far. */
internal data class Picking(val date: LocalDate, val slot: Slot, val meal: Meal?)

/**
 * The week's meals: a column per day, a row per meal. ‹ › change the week; Copy last week and Fill the gaps fill the
 * empty meals. Closes after 2 minutes without a touch.
 */
@Composable
fun MealPage(s: WallState, actions: MealActions, onClose: () -> Unit) {
    val today = s.clock.parts(s.now).date
    var offset by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    var suggest by remember { mutableStateOf<Map<Pair<Int, Slot>, Dish>?>(null) }
    var seed by remember { mutableIntStateOf(0) }
    val start = Meals.weekStart(today, s.settings.mealsMondayFirst).plus(DatePeriod(days = 7 * offset))
    val week = weekOf(s, start)
    val slots = slotsOf(s)
    val favs = Meals.favourites(s.meals.data.entries, s.meals.data.dishes)

    picking?.let { p ->
        val before = p.date.plus(DatePeriod(days = -1))
        val yesterday = weekOf(s, Meals.weekStart(before, s.settings.mealsMondayFirst)).let { w ->
            val i = Meals.weekStart(before, s.settings.mealsMondayFirst).daysUntil(before)
            (listOf(Slot.DINNER, Slot.LUNCH).firstNotNullOfOrNull { w[i][it]?.takeIf { m -> m.kind == Kind.DISH } })
        } ?: p.date.takeIf { p.slot == Slot.DINNER }?.let { week.getOrNull(start.daysUntil(it))?.get(Slot.LUNCH)?.takeIf { m -> m.kind == Kind.DISH } }
        MealPicker(
            s, p, Meals.favourites(s.meals.data.entries, s.meals.data.dishes, p.slot), yesterday?.dish,
            onSave = { meal, every -> actions.set(p.slot, meal, p.date, if (every) Meals.weekday(p.date) else null); picking = null },
            onClear = {
                actions.set(p.slot, null, p.date, null)
                if (p.meal?.repeats == true) actions.set(p.slot, null, null, Meals.weekday(p.date))
                picking = null
            },
            onClose = { picking = null },
        )
        return
    }

    OverlaySheet(onClose, closeAfterMs = MEAL_CLOSE_MS) {
        DesignScreen(Modifier.testTag(MealTags.PAGE)) {
            val px = LocalPx.current
            Column(Modifier.fillMaxSize().padding(horizontal = px.dp(48), vertical = px.dp(32))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Meal plan", style = style(34, weight = FontWeight.Medium))
                    Spacer(Modifier.width(px.dp(20)))
                    Arrow("‹", MealTags.PREV) { offset--; suggest = null }
                    val end = start.plus(DatePeriod(days = 6))
                    BasicText(
                        "${start.day}${if (start.month != end.month) " " + Labels.MONTHS[start.month.ordinal].take(3) else ""} – ${end.day} ${Labels.MONTHS[end.month.ordinal]}",
                        Modifier.padding(horizontal = px.dp(12)), style(19),
                    )
                    Arrow("›", MealTags.NEXT) { offset++; suggest = null }
                    if (offset != 0) Box(Modifier.padding(start = px.dp(10))) { SmallChip("This week") { offset = 0; suggest = null } }
                    Spacer(Modifier.weight(1f))
                    if (suggest == null) {
                        val gaps = (0 until 7).any { i -> start.plus(DatePeriod(days = i)) >= today && slots.any { week[i][it] == null } }
                        val copy = Meals.copyLastWeek(start, s.meals.data.entries, slots.toSet())
                        if (copy.isNotEmpty()) Box(Modifier.padding(end = px.dp(10))) {
                            KitButton("Copy last week", primary = false, small = true) { actions.guardEdit { actions.addAll(copy) } }
                        }
                        if (gaps && favs.isNotEmpty()) Box(Modifier.padding(end = px.dp(10)).testTag(MealTags.FILL)) {
                            KitButton("Fill the gaps", primary = false, small = true) {
                                actions.guardEdit {
                                    suggest = fill(s, start, today, week, favs, slots, seed).takeIf { it.isNotEmpty() }
                                }
                            }
                        }
                    }
                    KitButton("Close", primary = true, small = true, onClick = onClose)
                }
                val sg = suggest
                if (sg != null) {
                    Row(
                        Modifier.padding(top = px.dp(14)).fillMaxWidth().clip(RoundedCornerShape(px.dp(12))).background(Color(0x1AA8D8CC))
                            .border(1.dp, CardLine, RoundedCornerShape(px.dp(12))).padding(horizontal = px.dp(18), vertical = px.dp(12)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicText("${sg.size} empty ${if (sg.size == 1) "meal" else "meals"} filled from your favourites", style = style(19))
                            BasicText("No dish twice within 4 days · not the same as last week · tap one to swap it", Modifier.padding(top = px.dp(3)), style(15, C.mint))
                        }
                        Box(Modifier.testTag(MealTags.SHUFFLE)) {
                            KitButton("Shuffle", primary = false, small = true) { seed++; suggest = fill(s, start, today, week, favs, slots, seed) }
                        }
                        Spacer(Modifier.width(px.dp(10)))
                        KitButton("Cancel", primary = false, small = true) { suggest = null }
                        Spacer(Modifier.width(px.dp(10)))
                        Box(Modifier.testTag(MealTags.USE)) {
                            KitButton("Use these", small = true) {
                                actions.addAll(sg.map { (k, d) -> Entry(k.second, Meal(d.name, d.emoji), date = start.plus(DatePeriod(days = k.first))) })
                                suggest = null
                            }
                        }
                    }
                }
                Spacer(Modifier.height(px.dp(16)))
                Grid(s, start, today, week, slots, sg, Modifier.weight(1f)) { i, slot ->
                    val g = sg?.get(i to slot)
                    if (g != null) {
                        // Swap: the next favourite that keeps the rules, the others stay.
                        val others = sg - (i to slot)
                        val alt = (1..12).asSequence().mapNotNull { k -> fill(s, start, today, week, favs, slots, seed + k)[i to slot] }
                            .firstOrNull { it.name != g.name && others.values.none { o -> o.name == it.name } }
                        if (alt != null) suggest = others + ((i to slot) to alt)
                    } else if (sg == null) {
                        actions.guardEdit { picking = Picking(start.plus(DatePeriod(days = i)), slot, week[i][slot]) }
                    }
                }
                Row(Modifier.padding(top = px.dp(12)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(18))) {
                    BasicText("Tap a meal to change it, or an empty one to add.", style = style(14, C.muted))
                    BasicText("↺ leftovers", style = style(14, C.muted))
                    BasicText("⟳ every week", style = style(14, C.muted))
                    if (s.settings.mealsFromCalendar) BasicText("🗓 from Calendar", style = style(14, C.mint))
                    Spacer(Modifier.weight(1f))
                    BasicText("Closes after 2 minutes · kept on this tablet only", style = style(14, C.muted))
                }
            }
        }
    }
}

private fun fill(s: WallState, start: LocalDate, today: LocalDate, week: List<Map<Slot, Meal>>, favs: List<Dish>, slots: List<Slot>, seed: Int) =
    Meals.fillGaps(start, today, week, weekOf(s, start.plus(DatePeriod(days = -7))), s.meals.data.entries, favs, slots.toSet(), seed)

@Composable
private fun Arrow(label: String, tag: String, onClick: () -> Unit) {
    val px = LocalPx.current
    Box(
        Modifier.testTag(tag).size(px.dp(40)).clip(RoundedCornerShape(px.dp(10))).border(1.dp, C.ring, RoundedCornerShape(px.dp(10))).tap(onClick),
        contentAlignment = Alignment.Center,
    ) { BasicText(label, style = style(22)) }
}

@Composable
private fun SmallChip(label: String, onClick: () -> Unit) {
    val px = LocalPx.current
    BasicText(label, Modifier.clip(RoundedCornerShape(50)).border(1.dp, C.ring, RoundedCornerShape(50)).tap(onClick)
        .padding(horizontal = px.dp(14), vertical = px.dp(6)), style(15, C.navText))
}

@Composable
private fun Grid(
    s: WallState, start: LocalDate, today: LocalDate, week: List<Map<Slot, Meal>>, slots: List<Slot>,
    ghosts: Map<Pair<Int, Slot>, Dish>?, modifier: Modifier, onTap: (Int, Slot) -> Unit,
) {
    val px = LocalPx.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(px.dp(8))) {
        Row(Modifier.height(px.dp(44)), horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
            Spacer(Modifier.width(px.dp(110)))
            for (i in 0 until 7) {
                val d = start.plus(DatePeriod(days = i))
                val on = d == today
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(px.dp(10))).then(if (on) Modifier.background(C.mint) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { BasicText(if (on) "Today · ${dayLabel(d)}" else dayLabel(d), style = style(16, if (on) C.onMint else C.navText, if (on) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1) }
            }
        }
        for (slot in slots) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                Box(Modifier.width(px.dp(110)).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    BasicText(slot.label, style = style(17, weight = FontWeight.Medium))
                }
                for (i in 0 until 7) {
                    val d = start.plus(DatePeriod(days = i))
                    Cell(s, week[i][slot], ghosts?.get(i to slot), d == today, d < today, Modifier.weight(1f).fillMaxHeight().testTag(MealTags.cell(i, slot))) { onTap(i, slot) }
                }
            }
        }
    }
}

private fun Modifier.dashed(color: Color, radius: Dp, width: Dp) = drawBehind {
    drawRoundRect(color, cornerRadius = CornerRadius(radius.toPx()), style = Stroke(width.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))))
}

@Composable
private fun Cell(s: WallState, meal: Meal?, ghost: Dish?, today: Boolean, past: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(12))
    val base = modifier.clip(shape).tap(onClick)
    when {
        ghost != null -> Column(base.background(Ghost).dashed(C.mint, px.dp(12), 1.5.dp).padding(px.dp(12)), verticalArrangement = Arrangement.Center) {
            BasicText(ghost.emoji, style = style(22))
            BasicText(ghost.name, Modifier.padding(top = px.dp(4)), style(16, C.mint), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText("⇄ swap", Modifier.padding(top = px.dp(4)), style(13, C.mint))
        }
        meal == null -> Box(base.alpha(if (past) 0.5f else 1f).dashed(Dash, px.dp(12), 1.5.dp), contentAlignment = Alignment.Center) {
            BasicText("+ Add", style = style(16, C.muted))
        }
        else -> Column(
            base.background(if (today) TodayTile else Tile).alpha(if (past) 0.6f else 1f).padding(px.dp(12)),
            verticalArrangement = Arrangement.Center,
        ) {
            BasicText(meal.icon, style = style(22))
            BasicText(meal.title, Modifier.padding(top = px.dp(6)), style(16).copy(lineHeight = style(16).fontSize * 1.25f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            val tag = when {
                meal.fromCalendar -> "🗓 from Calendar" to C.mint
                meal.out.isNotEmpty() -> (meal.out.sorted().joinToString(", ") + " out") to C.muted
                meal.repeats -> "⟳ every week" to C.muted
                meal.kind == Kind.LEFTOVERS -> "↺ leftovers" to C.muted
                meal.note.isNotEmpty() -> meal.note to C.muted
                else -> null
            }
            if (tag != null) BasicText(tag.first, Modifier.padding(top = px.dp(5)), style(13, tag.second), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------- Picking a meal ----------

/**
 * One meal: favourites as big tiles (one tap), a Quick row (leftovers, takeaway, eating out, no meal), a box for
 * anything else, who's eating, and Every <weekday>. Save keeps it; Clear empties the meal. [yesterday] names the
 * dish leftovers would be. Closes by itself after 2 minutes without a touch.
 */
@Composable
internal fun MealPicker(
    s: WallState, p: Picking, favs: List<Dish>, yesterday: String?,
    onSave: (Meal, Boolean) -> Unit, onClear: () -> Unit, onClose: () -> Unit,
) {
    val was = p.meal
    val field = rememberTextFieldState(if (was != null && was.kind == Kind.DISH && favs.none { it.name.equals(was.dish, true) }) was.dish else "")
    var kind by remember { mutableStateOf(was?.kind ?: Kind.DISH) }
    var dish by remember { mutableStateOf(if (was?.kind == Kind.DISH && favs.any { it.name.equals(was.dish, true) }) was.dish else null) }
    var out by remember { mutableStateOf(was?.out ?: emptySet()) }
    var every by remember { mutableStateOf(was?.repeats == true) }
    val note = rememberTextFieldState(was?.note ?: "")
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(touched) { delay(MEAL_CLOSE_MS); onClose() }
    val typed = field.text.toString().trim()
    // What Save would keep: a typed dish wins over a tile, which wins over a Quick choice.
    val meal: Meal? = when {
        typed.isNotEmpty() -> Meal(typed.take(60))
        dish != null -> favs.firstOrNull { it.name == dish }?.let { Meal(it.name, it.emoji) } ?: Meal(dish!!)
        kind == Kind.LEFTOVERS -> Meal("", kind = Kind.LEFTOVERS, leftoversOf = yesterday ?: "")
        kind != Kind.DISH -> Meal("", kind = kind)
        else -> null
    }?.copy(out = out, note = note.text.toString().trim().take(80))
    val weekday = Labels.DAYS[Meals.weekday(p.date)]
    val title = "$weekday ${p.slot.label.lowercase()}"

    DesignScreen(
        Modifier.testTag(MealTags.PICKER)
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
                BasicText(title, style = style(30, weight = FontWeight.Light))
                BasicText("${dayLabel(p.date)} ${Labels.MONTHS[p.date.month.ordinal]}", Modifier.padding(start = px.dp(16)).weight(1f), style(17, C.muted))
                KitButton("Cancel", primary = false, small = true, onClick = onClose)
            }
            if (was?.fromCalendar == true) BasicText(
                "Planned in Google Calendar. Saving here changes it on this tablet only.", Modifier.padding(top = px.dp(6)), style(15, C.mint),
            )
            Row(Modifier.weight(1f).padding(top = px.dp(20)), horizontalArrangement = Arrangement.spacedBy(px.dp(36))) {
                Column(Modifier.weight(1f)) {
                    Label(if (favs.isEmpty()) "Favourites appear here once you've added a few dishes" else "Favourites (tap to pick)")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(px.dp(12)), verticalArrangement = Arrangement.spacedBy(px.dp(12)), maxLines = 2) {
                        favs.take(8).forEach { f ->
                            val on = dish == f.name && typed.isEmpty()
                            Column(
                                Modifier.testTag(MealTags.fav(f.name)).width(px.dp(174)).height(px.dp(96)).clip(RoundedCornerShape(px.dp(16)))
                                    .background(if (on) C.mint else Tile).then(if (on) Modifier else Modifier.border(1.dp, TileLine, RoundedCornerShape(px.dp(16))))
                                    .tap { dish = if (on) null else f.name; kind = Kind.DISH; field.edit { replace(0, length, "") } }
                                    .padding(horizontal = px.dp(16), vertical = px.dp(14)),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                BasicText(f.emoji, style = style(28))
                                BasicText(f.name, style = style(18, if (on) C.onMint else C.text, if (on) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Label("Quick", top = 22)
                    Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
                        listOf(Kind.LEFTOVERS, Kind.TAKEAWAY, Kind.OUT, Kind.NONE).forEach { k ->
                            val on = kind == k && dish == null && typed.isEmpty()
                            val label = k.emoji + " " + k.label + if (k == Kind.LEFTOVERS && yesterday != null) " ($yesterday)" else ""
                            BasicText(
                                label,
                                Modifier.testTag(MealTags.quick(k)).height(px.dp(46)).clip(RoundedCornerShape(px.dp(19)))
                                    .then(if (on) Modifier.background(C.mint) else Modifier.border(1.dp, C.ring, RoundedCornerShape(px.dp(19))))
                                    .tap { kind = if (on) Kind.DISH else k; dish = null; field.edit { replace(0, length, "") } }
                                    .padding(horizontal = px.dp(16), vertical = px.dp(11)),
                                style(17, if (on) C.onMint else C.text, if (on) FontWeight.Medium else FontWeight.Normal), maxLines = 1,
                            )
                        }
                    }
                    Label("Something else", top = 22)
                    Box2(field, "Type a dish", "🎤 the keyboard's mic works too", MealTags.FIELD)
                }
                Column(Modifier.width(px.dp(300))) {
                    if (s.people.isNotEmpty()) {
                        Label("Who's eating")
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(16))) {
                            s.people.take(6).forEach { person ->
                                val isOut = person.name in out
                                Column(
                                    Modifier.testTag(MealTags.eater(person.name)).alpha(if (isOut) 0.35f else 1f)
                                        .tap { out = if (isOut) out - person.name else out + person.name },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(Modifier.size(px.dp(44)).clip(CircleShape).background(personColor(person.colorIndex)), contentAlignment = Alignment.Center) {
                                        BasicText(person.initial, style = style(22, C.onMint, FontWeight.SemiBold))
                                    }
                                    BasicText(person.name + if (isOut) " · out" else "", Modifier.padding(top = px.dp(6)), style(14), maxLines = 1)
                                }
                            }
                        }
                        BasicText("Tap someone who's out. Everyone is in by default.", Modifier.padding(top = px.dp(10)), style(14, C.muted))
                    }
                    Row(
                        Modifier.testTag(MealTags.REPEAT).padding(top = px.dp(22)).fillMaxWidth().clip(RoundedCornerShape(px.dp(12))).background(Tile)
                            .tap { every = !every }.padding(horizontal = px.dp(16), vertical = px.dp(14)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicText("Every $weekday", style = style(17))
                            BasicText("Repeat this ${p.slot.label.lowercase()} each week", style = style(14, C.muted))
                        }
                        com.madroid.clockwall.ui.common.Switch(every)
                    }
                    Box(Modifier.padding(top = px.dp(12))) { Box2(note, "Note, e.g. make extra for lunch", null, "meal-note", small = true) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = px.dp(16)).drawBehind { drawLine(C.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = px.dp(16)),
                verticalAlignment = Alignment.CenterVertically) {
                val summary = meal?.let { m ->
                    val eating = s.people.map { it.name }.filterNot { it in m.out }
                    mealLine(m) + if (s.people.isNotEmpty() && m.out.isNotEmpty()) " · " + eating.joinToString(", ").ifEmpty { "nobody in" } else ""
                } ?: "Pick a dish"
                BasicText("$title: ", style = style(17, C.muted))
                BasicText(summary + if (every && meal != null) " · every week" else "", Modifier.weight(1f), style(17, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (was != null && !was.fromCalendar) Box(Modifier.testTag(MealTags.CLEAR).padding(end = px.dp(10))) { KitButton("Clear", primary = false, small = true, onClick = onClear) }
                Box(Modifier.testTag(MealTags.SAVE)) { KitButton("Save", enabled = meal != null) { meal?.let { onSave(it, every) } } }
            }
        }
    }
}

@Composable
private fun Label(text: String, top: Int = 0) {
    val px = LocalPx.current
    BasicText(text, Modifier.padding(top = px.dp(top), bottom = px.dp(10)), style(15, C.muted))
}

@Composable
private fun Box2(state: TextFieldState, hint: String, trailing: String?, tag: String, small: Boolean = false) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(12))
    val size = if (small) 16 else 19
    Row(
        Modifier.fillMaxWidth().height(px.dp(if (small) 48 else 54)).clip(shape).border(1.dp, C.ring, shape).padding(horizontal = px.dp(18)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (state.text.isEmpty()) BasicText(hint, style = style(size, HintOff), maxLines = 1)
            BasicTextField(
                state, Modifier.fillMaxWidth().testTag(tag), textStyle = style(size), lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(C.mint), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        if (trailing != null) BasicText(trailing, Modifier.padding(start = px.dp(12)), style(15, HintOff))
    }
}
