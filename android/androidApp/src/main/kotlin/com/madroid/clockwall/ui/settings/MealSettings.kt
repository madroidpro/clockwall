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
            BasicText(d.name, Modifier.weight(1f), style(19), maxLines = 1)
            BasicText(if (d.uses == 1) "once" else if (d.uses > 1) "${d.uses} times" else "", Modifier.padding(end = px.dp(16)), style(15, C.muted))
            Button("Edit", primary = false, small = true) { cb.guardMeals { adding = false; editing = d } }
        }
    }
    Note("Fill the gaps suggests dishes from these, on the tablet. Nothing is sent anywhere.")
    Note("Kept on this tablet only: not in backups, never sent anywhere. Meals older than 8 weeks are forgotten.")
}

private fun SettingsCallbacks.guardMeals(then: () -> Unit) = guardEdit(then)

@Composable
private fun DishEditor(d: Dish?, onSave: (Dish) -> Unit, onCancel: () -> Unit, onRemove: (() -> Unit)? = null) {
    val px = LocalPx.current
    val name = rememberTextFieldState(d?.name ?: "")
    val emoji = rememberTextFieldState(d?.emoji ?: "")
    Column(Modifier.fillMaxWidth().padding(top = px.dp(8)).border(1.dp, C.mint, RoundedCornerShape(px.dp(12))).padding(px.dp(16))) {
        Row(horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
            Box(Modifier.width(px.dp(110))) { Field(emoji, "Emoji") }
            Box(Modifier.weight(1f)) { Field(name, "Dish, e.g. Vegetable pulao") }
        }
        Row(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(10))) {
            val n = name.text.toString().trim()
            Button("Save", small = true, enabled = n.isNotEmpty()) {
                onSave(Dish(n, emoji.text.toString().trim().take(8).ifEmpty { Meals.emojiFor(n) }))
            }
            Button("Cancel", primary = false, small = true, onClick = onCancel)
            if (onRemove != null) Button("Remove from favourites", primary = false, small = true, onClick = onRemove)
        }
    }
}
