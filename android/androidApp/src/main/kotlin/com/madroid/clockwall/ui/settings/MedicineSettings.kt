package com.madroid.clockwall.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import com.madroid.clockwall.data.DEFAULT_SLOTS
import com.madroid.clockwall.health.Health
import com.madroid.clockwall.health.Medicine
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.common.Button
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.Note
import com.madroid.clockwall.ui.common.StepRow
import com.madroid.clockwall.ui.common.ToggleRow
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.health.scheduleLine
import com.madroid.clockwall.ui.health.slotTime

private val SLOT_NAMES = listOf("Morning", "Afternoon", "Evening", "Night")

/**
 * Healthcare's settings (Android only). [onEdit] opens the four-step wizard: null adds a medicine.
 * Changing the list goes through [SettingsCallbacks.guardEdit], so in kiosk it needs the PIN.
 */
@Composable
internal fun MedicineSection(s: WallState, cb: SettingsCallbacks, onEdit: (Medicine?) -> Unit) {
    val px = LocalPx.current
    val st = s.settings
    ToggleRow("Show medicines on the wall", "The next or due dose, in a card on the wall", st.healthOnWall) { v -> cb.update { it.copy(healthOnWall = v) } }
    ToggleRow("Reminder at dose time", "A card with who takes what; it goes by itself after 2 minutes", st.healthReminder) { v -> cb.update { it.copy(healthReminder = v) } }
    ToggleRow("Chime (once)", "The timer's soft chime, played once with the reminder", st.healthChime) { v -> cb.update { it.copy(healthChime = v) } }
    ToggleRow("Hide names on the wall", "The wall card shows who, not which medicine, for visitors", st.healthHideNames) { v -> cb.update { it.copy(healthHideNames = v) } }
    ToggleRow("Medicines from Google Calendar (💊)", "Events whose title starts with 💊, like “💊 Sam: Cough syrup 5 ml”, become doses and leave the event list",
        st.healthFromCalendar) { v -> cb.update { it.copy(healthFromCalendar = v) } }

    BasicText("Quick-pick times", Modifier.padding(top = px.dp(28), bottom = px.dp(4)), style(22, weight = FontWeight.Medium))
    st.healthSlots.forEachIndexed { i, t ->
        fun move(by: Int) {
            val n = t + by
            if (Health.slot(n) == Health.slot(DEFAULT_SLOTS[i]) && n in 0 until 24 * 60) cb.update { it.copy(healthSlots = it.healthSlots.toMutableList().also { l -> l[i] = n }) }
        }
        StepRow(SLOT_NAMES[i], slotTime(s, t), onMinus = { move(-15) }, onPlus = { move(15) })
    }

    Row(Modifier.fillMaxWidth().padding(top = px.dp(28), bottom = px.dp(8)), verticalAlignment = Alignment.CenterVertically) {
        BasicText("Medicines", Modifier.weight(1f), style(22, weight = FontWeight.Medium))
        Button("Add a medicine", small = true) { cb.guardEdit { onEdit(null) } }
    }
    if (s.health.medicines.isEmpty()) BasicText("None added on this tablet yet.", style = style(17, C.muted))
    s.health.medicines.forEach { m ->
        Row(
            Modifier.fillMaxWidth().padding(top = px.dp(8)).clip(RoundedCornerShape(px.dp(12))).background(C.nav)
                .padding(horizontal = px.dp(18), vertical = px.dp(14)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(listOf(m.who, if (m.dose.isEmpty()) m.name else "${m.name} ${m.dose}").filter { it.isNotEmpty() }.joinToString(" · "), style = style(20))
                BasicText(scheduleLine(s, m), Modifier.padding(top = px.dp(2)), style(16, C.muted), maxLines = 1)
            }
            Button("Edit", primary = false, small = true) { cb.guardEdit { onEdit(m) } }
        }
    }
    Note("Editing in Kiosk mode: anyone can tick a dose taken; adding or changing medicines needs the PIN.")
    Note("Kept on this tablet only: not in backups, never sent anywhere. ClockWall is a reminder, not medical advice.")
}
