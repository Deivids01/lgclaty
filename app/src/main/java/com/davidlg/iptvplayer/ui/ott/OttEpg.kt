package com.davidlg.iptvplayer.ui.ott

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.ui.Poppins
import com.davidlg.iptvplayer.ui.dlClickable

/** Pestaña EPG: guía de programación a pantalla completa, filtrable por categoría. */
@Composable
fun OttEpg(vm: MainViewModel) {
    val live by vm.live.collectAsState()
    val epgVer by vm.epgVersion.collectAsState()
    val groups = remember(live) { live.groupBy { it.group.ifBlank { "Sin grupo" } } }
    val names = remember(groups) { listOf("TODOS") + groups.keys.toList() }
    var group by remember { mutableStateOf("TODOS") }
    val list = remember(live, group) { if (group == "TODOS") live else groups[group].orEmpty() }

    Column(Modifier.fillMaxSize().padding(horizontal = 54.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("Guía de programación", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = Poppins)
            Box(Modifier.weight(1f))
            Pill("${list.size} CANALES · GUÍA EN VIVO")
            Pill(esDate("EEE d 'DE' MMM").uppercase())
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)) {
            items(names) { g ->
                val on = g == group
                val shape = RoundedCornerShape(50)
                Text(
                    g, color = if (on) Color(0xFF1B140A) else Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Poppins, maxLines = 1,
                    modifier = Modifier.dlClickable(shape, Color.White, 3.dp, 1.04f) { group = g }
                        .background(if (on) OttGold else Color(0x1FFFFFFF))
                        .border(1.dp, if (on) OttGold else Color(0x33FFFFFF), shape)
                        .padding(horizontal = 22.dp, vertical = 9.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text("CANAL", Modifier.width(376.dp), color = OttGoldDim, fontSize = 12.sp, fontFamily = Poppins, letterSpacing = 2.6.sp, fontWeight = FontWeight.Bold)
            Text("AHORA", Modifier.width(529.dp), color = OttGoldDim, fontSize = 12.sp, fontFamily = Poppins, letterSpacing = 2.6.sp, fontWeight = FontWeight.Bold)
            Text("SIGUIENTE", color = OttGoldDim, fontSize = 12.sp, fontFamily = Poppins, letterSpacing = 2.6.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(list.take(400), key = { it.id }) { c -> EpgRow(vm, c, list, epgVer) { } }
        }
    }
}
