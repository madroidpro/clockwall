package com.madroid.clockwall.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.madroid.clockwall.data.SettingsStore
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.setup.Cities
import com.madroid.clockwall.ui.wall.tap

/**
 * Finding a location without a geocoding service: search the built-in city list, or type
 * "latitude, longitude, place". Nothing is sent anywhere until a forecast is fetched for it.
 */
@Composable
internal fun LocationPicker(onPick: (Location) -> Unit, query: TextFieldState = rememberTextFieldState()) {
    val px = LocalPx.current
    var manual by remember { mutableStateOf(false) }
    if (!manual) {
        Field(query, "Find your city, e.g. Bengaluru")
        val results = Cities.search(query.text.toString(), 6)
        if (results.isNotEmpty()) {
            Column(Modifier.padding(top = px.dp(6)).fillMaxWidth().clip(RoundedCornerShape(px.dp(12)))) {
                results.forEach { c ->
                    BasicText(
                        c.label,
                        Modifier.fillMaxWidth().background(C.nav).tap { onPick(c.toLocation()) }.padding(horizontal = px.dp(16), vertical = px.dp(12)),
                        style(18),
                    )
                }
            }
        } else if (query.text.isNotBlank()) {
            BasicText("Not in the list. Type the latitude and longitude instead.", Modifier.padding(top = px.dp(8)), style(16, C.muted))
        }
        BasicText("Not in the list? Type the latitude and longitude", Modifier.padding(top = px.dp(12)).tap { manual = true }, style(17, C.mint))
    } else {
        val entry = rememberTextFieldState()
        var error by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(entry) { snapshotFlow { entry.text }.collect { error = null } }
        Field(entry, "Latitude, longitude, place  e.g.  12.9716, 77.5946, Home")
        error?.let { BasicText(it, Modifier.padding(top = px.dp(8)), style(16, C.error)) }
        Row(Modifier.padding(top = px.dp(12)), horizontalArrangement = Arrangement.spacedBy(px.dp(12))) {
            Button("Use this", enabled = entry.text.isNotBlank()) {
                val loc = SettingsStore.parseLocation(entry.text.toString())
                if (loc == null) error = "Type it as latitude, longitude and a name, like 12.9716, 77.5946, Home."
                else onPick(loc)
            }
            Button("Search the city list", primary = false) { manual = false }
        }
    }
}
