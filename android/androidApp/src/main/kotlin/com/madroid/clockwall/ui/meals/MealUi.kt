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
import com.madroid.clockwall.data.cuisine
import com.madroid.clockwall.meals.Balance
import com.madroid.clockwall.meals.Dish
import com.madroid.clockwall.meals.Food
import com.madroid.clockwall.meals.FoodGroup
import com.madroid.clockwall.meals.Part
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
    const val BALANCE = "meal-balance"
    const val DISH = "meal-dish"
    const val DISH_OK = "meal-dish-ok"
    const val DISH_SKIP = "meal-dish-skip"
    fun plate(name: String) = "meal-plate-$name"
    /** A grid cell: "meal-cell-<day index>-<slot key>". */
    fun cell(day: Int, slot: Slot) = "meal-cell-$day-${slot.key}"
    fun fav(name: String) = "meal-fav-$name"
    fun quick(kind: Kind) = "meal-quick-${kind.key}"
    fun eater(name: String) = "meal-eater-$name"
}

interface MealActions {
    fun set(slot: Slot, meal: Meal?, date: LocalDate?, weekday: Int?)
    fun addAll(entries: List<Entry>)
    fun saveDish(old: String?, dish: Dish) {}
    /** Runs [then] once changing the plan is allowed: at once, or after the PIN in kiosk when Settings asks for it. */
    fun guardEdit(then: () -> Unit) { then() }
}

private val Dash: Color @Composable @ReadOnlyComposable get() = C.x.dash
private val Tile: Color @Composable @ReadOnlyComposable get() = C.x.tile
private val TileLine: Color @Composable @ReadOnlyComposable get() = C.x.tileLine
private val TodayTile: Color @Composable @ReadOnlyComposable get() = C.x.mealToday
private val Ghost: Color @Composable @ReadOnlyComposable get() = C.x.accentFaint
private val HintOff: Color @Composable @ReadOnlyComposable get() = C.x.hint
private val CardBg = Color(0xFF183029)   // the wall's meal card (always dark)
private val CardLine: Color @Composable @ReadOnlyComposable get() = C.x.accentLine
private val Dim: Color @Composable @ReadOnlyComposable get() = C.x.dim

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

internal fun mealLine(m: Meal): String = listOf(m.icon, m.short).filter { it.isNotEmpty() }.joinToString(" ")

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
            com.madroid.clockwall.ui.wall.FitText(head, 1.35f, 0.9f, { v -> w.text(v, w.colors.mint, FontWeight.Medium) }, Modifier.fillMaxWidth())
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

/** A food group's dot colour (docs/designs/MealBalance). */
internal fun groupColor(g: FoodGroup): Color = when (g) {
    FoodGroup.GRAIN -> Color(0xFFD9B36C); FoodGroup.MILLET -> Color(0xFFC98B3A); FoodGroup.DAL -> Color(0xFFE08A5A)
    FoodGroup.MILK -> Color(0xFFE6EDF0); FoodGroup.VEG -> Color(0xFF9BD14B); FoodGroup.GREEN -> Color(0xFF3FAE6A)
    FoodGroup.FRUIT -> Color(0xFFFF8A7A); FoodGroup.NUT -> Color(0xFFB98A5E); FoodGroup.EGG -> Color(0xFFF4C15D)
}

@Composable
internal fun Dot(g: FoodGroup, size: Int) {
    val px = LocalPx.current
    Box(Modifier.size(px.dp(size)).clip(CircleShape).background(if (g == FoodGroup.MILK) C.x.milkDot else groupColor(g)))
}

@Composable
internal fun Dots(groups: Set<FoodGroup>, size: Int = 10) {
    val px = LocalPx.current
    Row(horizontalArrangement = Arrangement.spacedBy(px.dp(4)), verticalAlignment = Alignment.CenterVertically) {
        FoodGroup.entries.filter { it in groups }.forEach { Dot(it, size) }
    }
}

/** What the balance strip says about [b], each line with the group it's about and whether it's light. */
internal fun balanceLines(b: Balance): List<Triple<FoodGroup, String, Boolean>> {
    fun times(n: Int) = when (n) { 0 -> "not at all"; 1 -> "once"; 2 -> "twice"; else -> "$n times" }
    fun days(n: Int) = if (n == b.days) (if (n == 7) "on all 7 days" else "every planned day") else "on $n ${if (n == 1) "day" else "days"}"
    return listOf(
        Triple(FoodGroup.DAL, "Dal, egg or fish at ${b.protein} of ${b.meals} meals", FoodGroup.DAL in b.light),
        Triple(FoodGroup.VEG, "Vegetables ${days(b.vegDays)}", FoodGroup.VEG in b.light),
        Triple(FoodGroup.GREEN, "Greens ${days(b.greenDays)}", FoodGroup.GREEN in b.light),
        Triple(FoodGroup.FRUIT, "Fruit ${times(b.fruit)}", FoodGroup.FRUIT in b.light),
        Triple(FoodGroup.MILLET, "Millets ${times(b.millet)}", false),
        Triple(FoodGroup.MILK, "Curd or milk ${days(b.milkDays)}", false),
    )
}

internal fun leanWord(g: FoodGroup) = when (g) {
    FoodGroup.GREEN -> "greens"; FoodGroup.VEG -> "vegetables"; FoodGroup.FRUIT -> "fruit"; FoodGroup.DAL -> "dal or egg"; else -> g.label.lowercase()
}

/**
 * The week's meals: a column per day, a row per meal. ‹ › change the week; Copy last week and Fill the gaps fill the
 * empty meals. With food groups on, each meal shows its groups and the week's balance sits on top. Closes after 2
 * minutes without a touch.
 */
@Composable
fun MealPage(s: WallState, actions: MealActions, onClose: () -> Unit) {
    val today = s.clock.parts(s.now).date
    var offset by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    var suggest by remember { mutableStateOf<Map<Pair<Int, Slot>, Dish>?>(null) }
    var seed by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<List<String>>(emptyList()) }     // new dishes whose groups to ask about
    val start = Meals.weekStart(today, s.settings.mealsMondayFirst).plus(DatePeriod(days = 7 * offset))
    val week = weekOf(s, start)
    val slots = slotsOf(s)
    val dishes = s.meals.data.dishes
    val groupsOn = s.settings.mealGroups
    val balance = Balance.of(week, dishes)
    val lean = if (groupsOn && s.settings.mealLean) balance.light else emptySet()
    val plates = Meals.plates(s.meals.data.entries)

    confirm.firstOrNull()?.let { name ->
        DishGroups(name, onSave = { groups ->
            actions.saveDish(name, Dish(name, Meals.emojiFor(name), groups = groups)); confirm = confirm.drop(1)
        })
        return
    }

    picking?.let { p ->
        val before = p.date.plus(DatePeriod(days = -1))
        val yesterday = weekOf(s, Meals.weekStart(before, s.settings.mealsMondayFirst)).let { w ->
            val i = Meals.weekStart(before, s.settings.mealsMondayFirst).daysUntil(before)
            (listOf(Slot.DINNER, Slot.LUNCH).firstNotNullOfOrNull { w[i][it]?.takeIf { m -> m.kind == Kind.DISH } })
        } ?: p.date.takeIf { p.slot == Slot.DINNER }?.let { week.getOrNull(start.daysUntil(it))?.get(Slot.LUNCH)?.takeIf { m -> m.kind == Kind.DISH } }
        MealPicker(
            s, p, yesterday?.dish,
            onSave = { meal, every ->
                actions.set(p.slot, meal, p.date, if (every) Meals.weekday(p.date) else null)
                picking = null
                // New dishes get their food groups asked once (typed ones; the tiles' are known or guessed well).
                if (groupsOn) confirm = meal.items.filter { item -> dishes.none { it.name.equals(item, true) } && Food.starters(s.settings.cuisine).none { it.equals(item, true) } }
            },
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
            Column(Modifier.fillMaxSize().padding(horizontal = px.dp(48), vertical = px.dp(28))) {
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
                        if (copy.isNotEmpty()) Box(Modifier.padding(end = px.dp(10)).testTag(MealTags.COPY)) {
                            KitButton("Copy last week", primary = false, small = true) { actions.guardEdit { actions.addAll(copy) } }
                        }
                        if (gaps && plates.isNotEmpty()) Box(Modifier.padding(end = px.dp(10)).testTag(MealTags.FILL)) {
                            KitButton("Fill the gaps", primary = false, small = true) {
                                actions.guardEdit { suggest = fill(s, start, today, week, plates, slots, seed, lean).takeIf { it.isNotEmpty() } }
                            }
                        }
                    }
                    KitButton("Close", primary = true, small = true, onClick = onClose)
                }
                val sg = suggest
                if (sg != null) {
                    val leaning = lean.filter { g -> sg.values.any { g in Food.groupsOf(Meal(it.name), dishes) } }
                    Row(
                        Modifier.padding(top = px.dp(14)).fillMaxWidth().clip(RoundedCornerShape(px.dp(12))).background(C.x.mealBanner)
                            .border(1.dp, CardLine, RoundedCornerShape(px.dp(12))).padding(horizontal = px.dp(18), vertical = px.dp(12)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                "${sg.size} empty ${if (sg.size == 1) "meal" else "meals"} filled" +
                                    if (leaning.isNotEmpty()) ", leaning towards " + leaning.joinToString(" and ") { leanWord(it) } else " from your favourites",
                                style = style(19),
                            )
                            BasicText(
                                (if (leaning.isNotEmpty()) "Still from plates you've had · " else "") + "no dish twice within 4 days · not the same as last week · tap one to swap it",
                                Modifier.padding(top = px.dp(3)), style(15, C.mint),
                            )
                        }
                        Box(Modifier.testTag(MealTags.SHUFFLE)) {
                            KitButton("Shuffle", primary = false, small = true) { seed++; suggest = fill(s, start, today, week, plates, slots, seed, lean) }
                        }
                        Spacer(Modifier.width(px.dp(10)))
                        KitButton("Cancel", primary = false, small = true) { suggest = null }
                        Spacer(Modifier.width(px.dp(10)))
                        Box(Modifier.testTag(MealTags.USE)) {
                            KitButton("Use these", small = true) {
                                actions.addAll(sg.map { (k, d) -> Entry(k.second, Meal(d.name), date = start.plus(DatePeriod(days = k.first))) })
                                suggest = null
                            }
                        }
                    }
                } else if (groupsOn && !balance.isEmpty) {
                    FlowRowStrip(balance)
                }
                Spacer(Modifier.height(px.dp(14)))
                Grid(s, start, today, week, slots, sg, lean, groupsOn, Modifier.weight(1f)) { i, slot ->
                    val g = sg?.get(i to slot)
                    if (g != null) {
                        // Swap: the next candidate that keeps the rules, the others stay.
                        val others = sg - (i to slot)
                        val alt = (1..12).asSequence().mapNotNull { k -> fill(s, start, today, week, plates, slots, seed + k, lean)[i to slot] }
                            .firstOrNull { it.name != g.name && others.values.none { o -> o.name == it.name } }
                        if (alt != null) suggest = others + ((i to slot) to alt)
                    } else if (sg == null) {
                        actions.guardEdit { picking = Picking(start.plus(DatePeriod(days = i)), slot, week[i][slot]) }
                    }
                }
                Row(Modifier.padding(top = px.dp(10)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px.dp(14))) {
                    if (groupsOn) {
                        FoodGroup.entries.forEach { g ->
                            Row(verticalAlignment = Alignment.CenterVertically) { Dot(g, 9); BasicText(g.label, Modifier.padding(start = px.dp(5)), style(13, C.muted)) }
                        }
                    } else {
                        BasicText("Tap a meal to change it, or an empty one to add.", style = style(14, C.muted))
                        BasicText("↺ leftovers", style = style(14, C.muted))
                        BasicText("⟳ every week", style = style(14, C.muted))
                    }
                    Spacer(Modifier.weight(1f))
                    BasicText(if (groupsOn) "Food groups as in ICMR-NIN's My Plate · a guide, not diet advice" else "Closes after 2 minutes · kept on this tablet only", style = style(13, C.muted))
                }
            }
        }
    }
}

/** The week's balance in plain words, amber where it's light. */
@Composable
private fun FlowRowStrip(b: Balance) {
    val px = LocalPx.current
    FlowRow(Modifier.padding(top = px.dp(14)).testTag(MealTags.BALANCE), horizontalArrangement = Arrangement.spacedBy(px.dp(8)), verticalArrangement = Arrangement.spacedBy(px.dp(8))) {
        balanceLines(b).forEach { (g, text, light) ->
            Row(
                Modifier.clip(RoundedCornerShape(px.dp(10))).background(if (light) C.x.amberWash else Tile).padding(horizontal = px.dp(14), vertical = px.dp(8)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(g, 11)
                BasicText(text, Modifier.padding(start = px.dp(9)), style(15, if (light) Amber else C.text))
            }
        }
    }
}

private val Amber: Color @Composable @ReadOnlyComposable get() = C.x.mealAmber

private fun fill(s: WallState, start: LocalDate, today: LocalDate, week: List<Map<Slot, Meal>>, plates: List<Dish>, slots: List<Slot>, seed: Int, lean: Set<FoodGroup>) =
    Meals.fillGaps(
        start, today, week, weekOf(s, start.plus(DatePeriod(days = -7))), s.meals.data.entries, plates, slots.toSet(), seed,
        lean, { Food.groupsOf(Meal(it), s.meals.data.dishes) },
    )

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
    ghosts: Map<Pair<Int, Slot>, Dish>?, lean: Set<FoodGroup>, groupsOn: Boolean, modifier: Modifier, onTap: (Int, Slot) -> Unit,
) {
    val px = LocalPx.current
    val dishes = s.meals.data.dishes
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(px.dp(7))) {
        Row(Modifier.height(px.dp(40)), horizontalArrangement = Arrangement.spacedBy(px.dp(7))) {
            Spacer(Modifier.width(px.dp(104)))
            for (i in 0 until 7) {
                val d = start.plus(DatePeriod(days = i))
                val on = d == today
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(px.dp(10))).then(if (on) Modifier.background(C.mint) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { BasicText(if (on) "Today · ${dayLabel(d)}" else dayLabel(d), style = style(15, if (on) C.onMint else C.navText, if (on) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1) }
            }
        }
        for (slot in slots) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(px.dp(7))) {
                Box(Modifier.width(px.dp(104)).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    BasicText(slot.label, style = style(16, weight = FontWeight.Medium))
                }
                for (i in 0 until 7) {
                    val d = start.plus(DatePeriod(days = i))
                    val meal = week[i][slot]
                    val ghost = ghosts?.get(i to slot)
                    val why = ghost?.let { gd -> Food.groupsOf(Meal(gd.name), dishes).firstOrNull { it in lean } }
                    Cell(meal, ghost, if (groupsOn) (meal ?: ghost?.let { Meal(it.name) })?.let { Food.groupsOf(it, dishes) } else null, why,
                        d == today, d < today, Modifier.weight(1f).fillMaxHeight().testTag(MealTags.cell(i, slot))) { onTap(i, slot) }
                }
            }
        }
        if (groupsOn) Row(Modifier.height(px.dp(30)), horizontalArrangement = Arrangement.spacedBy(px.dp(7))) {
            Box(Modifier.width(px.dp(104)).fillMaxHeight(), contentAlignment = Alignment.CenterStart) { BasicText("Greens, fruit", style = style(13, C.muted)) }
            for (i in 0 until 7) {
                val all = week[i].values.flatMap { Food.groupsOf(it, dishes) }.toSet()
                val marks = listOf(FoodGroup.GREEN, FoodGroup.FRUIT).filter { it in all }
                Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (marks.isEmpty()) BasicText("—", style = style(13, C.muted)) else marks.forEach { Box(Modifier.padding(horizontal = px.dp(3))) { Dot(it, 9) } }
                }
            }
        }
    }
}

private fun Modifier.dashed(color: Color, radius: Dp, width: Dp) = drawBehind {
    drawRoundRect(color, cornerRadius = CornerRadius(radius.toPx()), style = Stroke(width.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))))
}

/** One meal. [groups] null: food groups are off, so the emoji and the tags show as before. */
@Composable
private fun Cell(meal: Meal?, ghost: Dish?, groups: Set<FoodGroup>?, why: FoodGroup?, today: Boolean, past: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(12))
    val base = modifier.clip(shape).tap(onClick)
    when {
        ghost != null -> Column(base.background(Ghost).dashed(C.mint, px.dp(12), 1.5.dp).padding(px.dp(11)), verticalArrangement = Arrangement.SpaceBetween) {
            BasicText(Meal(ghost.name).short, style = style(15, C.mint).copy(lineHeight = style(15).fontSize * 1.25f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Column {
                if (groups != null) Dots(groups, 9)
                BasicText(why?.let { "adds ${leanWord(it)}" } ?: "⇄ swap", Modifier.padding(top = px.dp(4)), style(12, C.mint))
            }
        }
        meal == null -> Box(base.alpha(if (past) 0.5f else 1f).dashed(Dash, px.dp(12), 1.5.dp), contentAlignment = Alignment.Center) {
            BasicText("+ Add", style = style(15, C.muted))
        }
        else -> Column(
            base.background(if (today) TodayTile else Tile).alpha(if (past) 0.6f else 1f).padding(px.dp(11)),
            verticalArrangement = if (groups != null) Arrangement.SpaceBetween else Arrangement.Center,
        ) {
            if (groups == null) BasicText(meal.icon, style = style(22))
            val more = meal.items.size - 2
            val text = if (meal.kind == Kind.DISH && more > 0) meal.items.take(2).joinToString(", ") else meal.title
            Row {
                BasicText(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(text)
                        if (meal.kind == Kind.DISH && more > 0) pushStyle(androidx.compose.ui.text.SpanStyle(color = C.muted)).also { append(" +$more") }
                    },
                    style = style(15).copy(lineHeight = style(15).fontSize * 1.25f), maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
            val tag = when {
                meal.fromCalendar -> "🗓 from Calendar" to C.mint
                meal.out.isNotEmpty() -> (meal.out.sorted().joinToString(", ") + " out") to C.muted
                meal.repeats -> "⟳ every week" to C.muted
                meal.kind == Kind.LEFTOVERS -> "↺ leftovers" to C.muted
                meal.note.isNotEmpty() -> meal.note to C.muted
                else -> null
            }
            Column {
                if (tag != null) BasicText(tag.first, Modifier.padding(bottom = px.dp(4)), style(12, tag.second), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (groups != null) Dots(groups, 9)
            }
        }
    }
}

// ---------- A new dish: its food groups ----------

/** Asked once per new dish: the groups guessed from its name, to confirm or change. Skip saves it with none. */
@Composable
internal fun DishGroups(name: String, onSave: (Set<FoodGroup>) -> Unit) {
    var groups by remember(name) { mutableStateOf(Food.guess(name).first) }
    DesignScreen(Modifier.testTag(MealTags.DISH).tap {}, background = C.x.dimDeep) {
        val px = LocalPx.current
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(px.dp(680)).clip(RoundedCornerShape(px.dp(18))).background(C.bg).border(1.dp, TileLine, RoundedCornerShape(px.dp(18)))
                    .padding(horizontal = px.dp(32), vertical = px.dp(28)),
            ) {
                BasicText("New dish", style = style(15, C.muted))
                BasicText(name, Modifier.padding(top = px.dp(4)), style(30, weight = FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(
                    if (Food.guess(name).first.isEmpty()) "Which food groups does it have? Tap all that apply." else "Guessed from the name. Tap to change.",
                    Modifier.padding(top = px.dp(10)), style(15, C.mint),
                )
                FlowRow(Modifier.padding(top = px.dp(18)), horizontalArrangement = Arrangement.spacedBy(px.dp(8)), verticalArrangement = Arrangement.spacedBy(px.dp(8))) {
                    FoodGroup.entries.forEach { g -> GroupChip(g, g in groups) { groups = if (g in groups) groups - g else groups + g } }
                }
                BasicText("Asked once per dish. Change it later in Settings → Meals → Favourites.", Modifier.padding(top = px.dp(18)), style(14, C.muted))
                Row(Modifier.fillMaxWidth().padding(top = px.dp(20)), horizontalArrangement = Arrangement.spacedBy(px.dp(10), Alignment.End)) {
                    Box(Modifier.testTag(MealTags.DISH_SKIP)) { KitButton("Skip", primary = false, small = true) { onSave(emptySet()) } }
                    Box(Modifier.testTag(MealTags.DISH_OK)) { KitButton("Looks right", small = true) { onSave(groups) } }
                }
            }
        }
    }
}

@Composable
internal fun GroupChip(g: FoodGroup, on: Boolean, onClick: () -> Unit) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(18))
    Row(
        Modifier.testTag("meal-group-${g.key}").height(px.dp(36)).clip(shape)
            .then(if (on) Modifier.background(C.x.tileHi) else Modifier.dashed(C.ring, px.dp(18), 1.dp))
            .tap(onClick).padding(horizontal = px.dp(14)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(g, 11)
        BasicText(g.label, Modifier.padding(start = px.dp(8)), style(15, if (on) C.text else C.muted))
    }
}

// ---------- Building the plate ----------

/**
 * One meal, built as a plate: plates had before at this meal (one tap), tiles grouped the way the meal is put
 * together (rice & tiffin, sambar-rasam-kuzhambu, poriyal-palya-thoran, sides), a Quick row (leftovers, takeaway,
 * eating out, no meal), a box for anything else, who's eating, and Every <weekday>. The side panel shows the plate's
 * food groups and points out a missing green. Closes by itself after 2 minutes without a touch.
 */
@Composable
internal fun MealPicker(s: WallState, p: Picking, yesterday: String?, onSave: (Meal, Boolean) -> Unit, onClear: () -> Unit, onClose: () -> Unit) {
    val was = p.meal
    val dishes = s.meals.data.dishes
    val groupsOn = s.settings.mealGroups
    var items by remember { mutableStateOf(if (was?.kind == Kind.DISH) was.items else emptyList()) }
    var kind by remember { mutableStateOf(was?.kind ?: Kind.DISH) }
    var out by remember { mutableStateOf(was?.out ?: emptySet()) }
    var every by remember { mutableStateOf(was?.repeats == true) }
    val field = rememberTextFieldState("")
    val note = rememberTextFieldState(was?.note ?: "")
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(touched) { delay(MEAL_CLOSE_MS); onClose() }
    fun toggle(item: String) {
        kind = Kind.DISH
        items = if (items.any { it.equals(item, true) }) items.filterNot { it.equals(item, true) } else items + item
    }
    // Typed text joins the plate on Save, comma-separated like the rest.
    val typed = Meal(field.text.toString()).items.filter { t -> items.none { it.equals(t, true) } }
    val plate = items + typed
    val meal: Meal? = when {
        plate.isNotEmpty() -> Meal(plate.joinToString(", ").take(120))
        kind == Kind.LEFTOVERS -> Meal("", kind = Kind.LEFTOVERS, leftoversOf = yesterday ?: "")
        kind != Kind.DISH -> Meal("", kind = kind)
        else -> null
    }?.copy(out = out, note = note.text.toString().trim().take(80))
    val weekday = Labels.DAYS[Meals.weekday(p.date)]
    val title = "$weekday ${p.slot.label.lowercase()}"

    // Tiles: the household's own items first (most had at this meal), then the cuisine's starters, by part of the plate.
    val own = Meals.favourites(s.meals.data.entries, dishes, p.slot).map { it.name }
    val hidden = dishes.filter { it.hidden }.map { it.name.lowercase() }.toSet()
    val pool = (own + Food.starters(s.settings.cuisine)).distinctBy { it.lowercase() }.filterNot { it.lowercase() in hidden }
    val byPart = pool.groupBy { Food.guess(it).second }
    val pastPlates = Meals.plates(s.meals.data.entries.filter { it.slot == p.slot }).filter { it.name.contains(",") }.take(3)

    DesignScreen(
        Modifier.testTag(MealTags.PICKER)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); touched++ } } }
            .tap {},
        background = Dim,
    ) {
        val px = LocalPx.current
        Column(
            Modifier.fillMaxSize().padding(horizontal = px.dp(64), vertical = px.dp(41)).clip(RoundedCornerShape(px.dp(15))).background(C.bg)
                .padding(start = px.dp(30), end = px.dp(30), top = px.dp(22), bottom = px.dp(18)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(title, style = style(30, weight = FontWeight.Light))
                BasicText("Tap everything on the plate", Modifier.padding(start = px.dp(16)).weight(1f), style(17, C.muted))
                KitButton("Cancel", primary = false, small = true, onClick = onClose)
            }
            if (was?.fromCalendar == true) BasicText(
                "Planned in Google Calendar. Saving here changes it on this tablet only.", Modifier.padding(top = px.dp(4)), style(15, C.mint),
            )
            Row(Modifier.weight(1f).padding(top = px.dp(8)), horizontalArrangement = Arrangement.spacedBy(px.dp(26))) {
                Column(Modifier.weight(1f)) {
                    if (pastPlates.isNotEmpty()) {
                        Label("Plates you've had", top = 6)
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(8))) {
                            pastPlates.forEach { pl ->
                                val on = plate.joinToString(", ").equals(pl.name, true)
                                BasicText(
                                    Meal(pl.name).short,
                                    Modifier.testTag(MealTags.plate(pl.name)).widthIn(max = px.dp(250)).clip(RoundedCornerShape(px.dp(17)))
                                        .then(if (on) Modifier.background(C.mint) else Modifier.border(1.dp, C.ring, RoundedCornerShape(px.dp(17))))
                                        .tap { kind = Kind.DISH; items = Meal(pl.name).items; field.edit { replace(0, length, "") } }
                                        .padding(horizontal = px.dp(14), vertical = px.dp(8)),
                                    style(15, if (on) C.onMint else C.text), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Part.entries.forEach { part ->
                        val tiles = byPart[part].orEmpty().take(5)
                        if (tiles.isEmpty()) return@forEach
                        Label(part.label, top = 7)
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(9))) {
                            tiles.forEach { name ->
                                val on = items.any { it.equals(name, true) }
                                Column(
                                    Modifier.testTag(MealTags.fav(name)).width(px.dp(138)).height(px.dp(52)).clip(RoundedCornerShape(px.dp(13)))
                                        .background(if (on) C.mint else Tile).then(if (on) Modifier else Modifier.border(1.dp, TileLine, RoundedCornerShape(px.dp(13))))
                                        .tap { toggle(name) }.padding(horizontal = px.dp(11), vertical = px.dp(8)),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    BasicText(name, style = style(15, if (on) C.onMint else C.text, if (on) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (groupsOn) Dots(Food.groupsOf(name, dishes), 8)
                                }
                            }
                        }
                    }
                    Label("Quick", top = 8)
                    Row(horizontalArrangement = Arrangement.spacedBy(px.dp(9))) {
                        listOf(Kind.LEFTOVERS, Kind.TAKEAWAY, Kind.OUT, Kind.NONE).forEach { k ->
                            val on = kind == k && plate.isEmpty()
                            val label = k.emoji + " " + k.label + if (k == Kind.LEFTOVERS && yesterday != null) " (${Meal(yesterday).short})" else ""
                            BasicText(
                                label,
                                Modifier.testTag(MealTags.quick(k)).clip(RoundedCornerShape(px.dp(17)))
                                    .then(if (on) Modifier.background(C.mint) else Modifier.border(1.dp, C.ring, RoundedCornerShape(px.dp(17))))
                                    .tap { kind = if (on) Kind.DISH else k; items = emptyList(); field.edit { replace(0, length, "") } }
                                    .padding(horizontal = px.dp(14), vertical = px.dp(8)),
                                style(15, if (on) C.onMint else C.text, if (on) FontWeight.Medium else FontWeight.Normal), maxLines = 1,
                            )
                        }
                    }
                    Box(Modifier.padding(top = px.dp(10))) { Box2(field, "Something else, e.g. Vendakkai fry", "🎤 the keyboard's mic works too", MealTags.FIELD, small = true) }
                }
                Column(Modifier.width(px.dp(290)).fillMaxHeight().clip(RoundedCornerShape(px.dp(14))).background(C.x.tileFaint).padding(px.dp(16))) {
                    BasicText("On the plate", style = style(18, weight = FontWeight.Medium))
                    BasicText(
                        meal?.let { if (plate.isNotEmpty()) plate.joinToString(" · ") else it.title } ?: "Nothing yet",
                        Modifier.padding(top = px.dp(6)), style(16, if (meal == null) C.muted else C.text).copy(lineHeight = style(16).fontSize * 1.5f), maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                    if (groupsOn && plate.isNotEmpty()) {
                        val gs = plate.flatMap { Food.groupsOf(it, dishes) }.toSet()
                        FlowRow(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(6)), verticalArrangement = Arrangement.spacedBy(px.dp(6))) {
                            FoodGroup.entries.filter { it in gs }.forEach { g ->
                                Row(Modifier.clip(RoundedCornerShape(px.dp(14))).background(C.x.tileHi).padding(horizontal = px.dp(10), vertical = px.dp(5)),
                                    verticalAlignment = Alignment.CenterVertically) { Dot(g, 9); BasicText(g.label, Modifier.padding(start = px.dp(6)), style(13)) }
                            }
                        }
                        if (p.slot != Slot.BREAKFAST && FoodGroup.GREEN !in gs) {
                            val greens = pool.filter { FoodGroup.GREEN in Food.groupsOf(it, dishes) }.take(2)
                            if (greens.isNotEmpty()) BasicText("Add greens? ${greens.joinToString(" or ")} would do it.", Modifier.padding(top = px.dp(10)), style(14, C.mint))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (s.people.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
                            s.people.take(5).forEach { person ->
                                val isOut = person.name in out
                                Column(
                                    Modifier.testTag(MealTags.eater(person.name)).alpha(if (isOut) 0.35f else 1f)
                                        .tap { out = if (isOut) out - person.name else out + person.name },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(Modifier.size(px.dp(36)).clip(CircleShape).background(personColor(person.colorIndex)), contentAlignment = Alignment.Center) {
                                        BasicText(person.initial, style = style(18, C.onMint, FontWeight.SemiBold))
                                    }
                                    BasicText(if (isOut) "out" else person.name, Modifier.padding(top = px.dp(3)), style(12), maxLines = 1)
                                }
                            }
                        }
                        BasicText("Tap someone who's out.", Modifier.padding(top = px.dp(6)), style(13, C.muted))
                    }
                    Row(
                        Modifier.testTag(MealTags.REPEAT).padding(top = px.dp(10)).fillMaxWidth().tap { every = !every },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText("Every $weekday", Modifier.weight(1f), style(16))
                        com.madroid.clockwall.ui.common.Switch(every)
                    }
                }
            }
            val rule = C.line
            Row(Modifier.fillMaxWidth().padding(top = px.dp(12)).drawBehind { drawLine(rule, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = px.dp(12)),
                verticalAlignment = Alignment.CenterVertically) {
                BasicText("$title: ", style = style(16, C.muted))
                val eating = s.people.map { it.name }.filterNot { meal != null && it in meal.out }
                val summary = meal?.let { m -> m.title + if (s.people.isNotEmpty() && m.out.isNotEmpty()) " · " + eating.joinToString(", ").ifEmpty { "nobody in" } else "" } ?: "Pick what's on the plate"
                BasicText(summary + if (every && meal != null) " · every week" else "", Modifier.weight(1f), style(16, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (was != null && !was.fromCalendar) Box(Modifier.testTag(MealTags.CLEAR).padding(end = px.dp(10))) { KitButton("Clear", primary = false, small = true, onClick = onClear) }
                Box(Modifier.testTag(MealTags.SAVE)) { KitButton("Save", enabled = meal != null) { meal?.let { onSave(it, every) } } }
            }
        }
    }
}

@Composable
private fun Label(text: String, top: Int = 0) {
    val px = LocalPx.current
    BasicText(text, Modifier.padding(top = px.dp(top), bottom = px.dp(6)), style(14, C.muted))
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
