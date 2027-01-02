package com.madroid.clockwall.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.madroid.clockwall.ui.WallState
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.ChoiceRow
import com.madroid.clockwall.ui.common.Divider
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.style
import com.madroid.clockwall.ui.theme.Palette
import com.madroid.clockwall.ui.theme.Palettes

/**
 * Settings → Clock & night → Appearance (docs/designs/ThemeSettings*.dc.html): how Settings and the pages over the
 * wall look. The wall keeps its sky or photos and dark glass whatever is picked.
 */
@Composable
internal fun AppearanceBlock(s: WallState, cb: SettingsCallbacks) {
    val px = LocalPx.current
    val st = s.settings
    fun hour(h: Int) = hourLabel(h, st.h24)
    BasicText("Appearance of pages and Settings", Modifier.padding(bottom = px.dp(4)), style(22))
    BasicText(
        "The wall keeps its sky or photos. This is for Settings, the week, Meals, Healthcare and the other pages.",
        Modifier.padding(bottom = px.dp(10)), style(16, C.muted),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(px.dp(32))) {
        Column(Modifier.weight(1f)) {
            listOf(
                Triple("auto", "Light by day, dark at night", "Dark from ${hour(st.nightFrom)} to ${hour(st.nightTo)}, the night hours below"),
                Triple("system", "Same as the tablet", "Android's dark theme setting"),
                Triple("light", "Always light", null),
                Triple("dark", "Always dark", null),
            ).forEach { (key, title, detail) ->
                Box(Modifier.testTag("appearance-$key")) {
                    ChoiceRow(title, detail, st.appearance == key, onClick = { cb.update { it.copy(appearance = key) } })
                }
            }
        }
        Row(Modifier.padding(top = px.dp(8)), horizontalArrangement = Arrangement.spacedBy(px.dp(14))) {
            Swatch(Palettes.Light, "Light")
            Swatch(Palettes.Dark, "Dark")
        }
    }
    Divider()
}

/** A small picture of a look: a page with a title, a line of text and a button. */
@Composable
private fun Swatch(p: Palette, label: String) {
    val px = LocalPx.current
    val shape = RoundedCornerShape(px.dp(14))
    Column(Modifier.width(px.dp(150)).clip(shape).border(1.dp, C.x.tileLine, shape)) {
        Column(Modifier.width(px.dp(150)).background(p.bg).padding(px.dp(12))) {
            Box(Modifier.width(px.dp(70)).height(px.dp(10)).clip(RoundedCornerShape(px.dp(5))).background(p.pageText))
            Box(Modifier.padding(top = px.dp(8)).width(px.dp(96)).height(px.dp(8)).clip(RoundedCornerShape(px.dp(4))).background(p.pageMuted))
            Box(Modifier.padding(top = px.dp(12)).width(px.dp(60)).height(px.dp(22)).clip(RoundedCornerShape(px.dp(11))).background(p.accent))
        }
        BasicText(label, Modifier.width(px.dp(150)).background(p.nav).padding(horizontal = px.dp(12), vertical = px.dp(8)), style(14, p.pageText))
    }
}
