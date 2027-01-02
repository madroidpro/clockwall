package com.madroid.clockwall.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.meals.Dish
import com.madroid.clockwall.meals.Meals
import com.madroid.clockwall.meals.Slot
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.common.Button
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.Field
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.Note
import com.madroid.clockwall.ui.common.ToggleRow
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.wall.tap

/**
 * The meal plan's settings (Android only): the wall card, which meals the plan has, the first day of the week,
 * 🍽 events, Kiosk editing, and the favourites (most used first) to rename, re-emoji or remove.
 */
@Composable
internal fun MealSection(s: WallState, cb: SettingsCallbacks) {
    val px = LocalPx.current
    val st = s.settings
    ToggleRow("Show the next meal on the wall", "Breakfast until 10 am, lunch until 2 pm, then dinner; tomorrow's breakfast after 9 pm", st.mealsOnWall) { v -> cb.update { it.copy(mealsOnWall = v) } }
    BasicText("Meals in the plan", Modifier.padding(top = px.dp(20), bottom = px.dp(10)), style(20))
    Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
        Slot.entries.forEach { slot ->
            val on = slot in st.mealSlots
            BasicText(
                slot.label,
                Modifier.testTag("meal-slot-${slot.key}").clip(RoundedCornerShape(px.dp(17)))
                    .then(if (on) Modifier.background(C.mint) else Modifier.border(1.dp, C.ring, RoundedCornerShape(px.dp(17))))
                    .tap { cb.update { it.copy(mealSlots = if (on) (it.mealSlots - slot).ifEmpty { it.mealSlots } else it.mealSlots + slot) } }
                    .padding(horizontal = px.dp(16), vertical = px.dp(9)),
                style(16, if (on) C.onMint else C.text, if (on) FontWeight.Medium else FontWeight.Normal),
            )
        }
    }
    val auto = com.madroid.clockwall.meals.Cuisine.fromLocation(st.location?.latitude, st.location?.longitude)
    BasicText("Dishes and food names", Modifier.padding(top = px.dp(20)), style(20))
    BasicText(
        if (st.mealCuisine.isEmpty()) "${auto.label}, from your location${st.location?.place?.takeIf { it.isNotEmpty() }?.let { " ($it)" } ?: ""}. The picker starts with these dishes and guesses food groups from their names."
        else "The picker starts with these dishes and guesses food groups from their names.",
        Modifier.padding(top = px.dp(3), bottom = px.dp(10)), style(15, C.muted),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
        (listOf("" to "From location") + com.madroid.clockwall.meals.Cuisine.entries.map { it.key to it.label }).forEach { (key, label) ->
            val on = st.mealCuisine == key
            BasicText(
                label,
                Modifier.testTag("meal-cuisine-${key.ifEmpty { "auto" }}").clip(RoundedCornerShape(px.dp(17)))
                    .then(if (on) Modifier.background(C.mint) else Modifier.border(1.dp, C.ring, RoundedCornerShape(px.dp(17))))
                    .tap { cb.update { it.copy(mealCuisine = key) } }
                    .padding(horizontal = px.dp(16), vertical = px.dp(9)),
                style(16, if (on) C.onMint else C.text, if (on) FontWeight.Medium else FontWeight.Normal),
            )
        }
    }
    ToggleRow("Food groups on the plan", "Coloured dots on each meal, and the week's balance in plain words on top", st.mealGroups) { v -> cb.update { it.copy(mealGroups = v) } }
    if (st.mealGroups) ToggleRow("Fill the gaps leans towards balance", "Prefers plates you've had with what the week is short of, like greens", st.mealLean) { v -> cb.update { it.copy(mealLean = v) } }
    ToggleRow("Week starts on Monday", "Off: Sunday first", st.mealsMondayFirst) { v -> cb.update { it.copy(mealsMondayFirst = v) } }
    ToggleRow("Meals from Google Calendar (🍽)", "Events whose title starts with 🍽, like “🍽 Dinner: Pasta”, become meals and leave the event list",
        st.mealsFromCalendar) { v -> cb.update { it.copy(mealsFromCalendar = v) } }
    ToggleRow("Anyone can change the plan in Kiosk mode", "Off: changing meals needs the PIN", st.mealsKioskEdit) { v -> cb.update { it.copy(mealsKioskEdit = v) } }

    var editing by remember { mutableStateOf<Dish?>(null) }
    var adding by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = px.dp(28), bottom = px.dp(8)), verticalAlignment = Alignment.CenterVertically) {
        BasicText("Favourites", Modifier.weight(1f), style(22, weight = FontWeight.Medium))
        Button("Add a dish", small = true) { cb.guardMeals { editing = null; adding = true } }
    }
    if (adding) DishEditor(null, onSave = { cb.saveDish(null, it); adding = false }, onCancel = { adding = false })
    val favs = Meals.favourites(s.meals.data.entries, s.meals.data.dishes)
    if (favs.isEmpty() && !adding) BasicText("Dishes become favourites when you add them to the plan.", style = style(17, C.muted))
    favs.forEach { d ->
        if (editing?.name == d.name) {
            DishEditor(d, onSave = { cb.saveDish(d.name, it); editing = null }, onRemove = { cb.saveDish(d.name, d.copy(hidden = true)); editing = null }, onCancel = { editing = null })
        } else Row(
            Modifier.fillMaxWidth().padding(top = px.dp(8)).clip(RoundedCornerShape(px.dp(12))).background(C.nav)
                .padding(horizontal = px.dp(18), vertical = px.dp(12)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(d.emoji, Modifier.width(px.dp(40)), style(24))
            Column(Modifier.weight(1f)) {
                BasicText(d.name, style = style(19), maxLines = 1)
                if (st.mealGroups) {
                    val gs = com.madroid.clockwall.meals.Food.groupsOf(d.name, s.meals.data.dishes)
                    BasicText(
                        if (gs.isEmpty()) "No food groups" else com.madroid.clockwall.meals.FoodGroup.entries.filter { it in gs }.joinToString(" · ") { it.label } + if (d.groups == null) " (guessed)" else "",
                        Modifier.padding(top = px.dp(2)), style(14, C.muted), maxLines = 1,
                    )
                }
            }
            BasicText(if (d.uses == 1) "once" else if (d.uses > 1) "${d.uses} times" else "", Modifier.padding(end = px.dp(16)), style(15, C.muted))
            Button("Edit", primary = false, small = true) { cb.guardMeals { adding = false; editing = d } }
        }
    }
    if (st.mealGroups) Note("Food groups as in ICMR-NIN's My Plate for the Day (Dietary Guidelines for Indians, 2024). ClockWall counts groups, not grams: a nudge for a varied week, not diet or medical advice.")
    Note("Fill the gaps suggests plates you've had, worked out on the tablet. Nothing is sent anywhere.")
    Note("Kept on this tablet only: not in backups, never sent anywhere. Meals older than 8 weeks are forgotten.")
}

private fun SettingsCallbacks.guardMeals(then: () -> Unit) = guardEdit(then)

@Composable
private fun DishEditor(d: Dish?, onSave: (Dish) -> Unit, onCancel: () -> Unit, onRemove: (() -> Unit)? = null) {
    val px = LocalPx.current
    val name = rememberTextFieldState(d?.name ?: "")
    val emoji = rememberTextFieldState(d?.emoji ?: "")
    var groups by remember(d) { mutableStateOf(d?.groups) }   // null: follow the guess from the name
    Column(Modifier.fillMaxWidth().padding(top = px.dp(8)).border(1.dp, C.mint, RoundedCornerShape(px.dp(12))).padding(px.dp(16))) {
        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
            Box(Modifier.width(px.dp(110))) { Field(emoji, "Emoji") }
            Box(Modifier.weight(1f)) { Field(name, "Dish, e.g. Vegetable pulao") }
        }
        val n = name.text.toString().trim()
        val shown = groups ?: com.madroid.clockwall.meals.Food.guess(n).first
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(8)), verticalArrangement = Arrangement.spacedBy(px.dp(8))) {
            com.madroid.clockwall.meals.FoodGroup.entries.forEach { g ->
                com.madroid.clockwall.ui.meals.GroupChip(g, g in shown) { groups = if (g in shown) shown - g else shown + g }
            }
        }
        Row(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
            Button("Save", small = true, enabled = n.isNotEmpty()) {
                onSave(Dish(n, emoji.text.toString().trim().take(8).ifEmpty { Meals.emojiFor(n) }, groups = groups))
            }
            Button("Cancel", primary = false, small = true, onClick = onCancel)
            if (onRemove != null) Button("Remove from favourites", primary = false, small = true, onClick = onRemove)
        }
    }
}
