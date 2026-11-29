package com.davidlg.iptvplayer.ui.vod

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.data.Channel
import com.davidlg.iptvplayer.ui.Sans
import com.davidlg.iptvplayer.ui.dlClickable

private val Acc = Color(0xFF56AAFF)
private val OnAcc = Color(0xFF04121F)
private val Txt = Color(0xFFF1F5FA)
private val Dim = Color(0xFF8DA2B8)

/** Pestaña "Películas y series" del estilo clásico: categorías a la izquierda + cuadrícula de 6 pósters. */
@Composable
fun ClassicVodTab(vm: MainViewModel) {
    val all by vm.vod.collectAsState()
    val favs = remember(all) { readFavs(vm) }
    var cat by remember { mutableStateOf("") }          // "" = Todo, "__fav" = Favoritos
    val groups = remember(all) { all.groupBy { it.group.ifBlank { "Sin categoría" } } }
    val keys = remember(groups) { listOf("", "__fav") + groups.keys.toList() }
    val items: List<Channel> = remember(all, cat, favs) {
        when (cat) { "" -> all; "__fav" -> all.filter { it.id in favs }; else -> groups[cat].orEmpty() }
    }

    Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, bottom = 28.dp)) {
        Row(Modifier.padding(start = 6.dp, top = 2.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Text("Películas y series", color = Txt, fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
            Text("${items.size} títulos", color = Dim, fontSize = 24.sp, fontFamily = Sans, modifier = Modifier.padding(bottom = 4.dp))
        }
        Row(Modifier.fillMaxSize().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            LazyColumn(Modifier.width(410.dp).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Color(0x09FFFFFF))) {
                items(keys) { k ->
                    val selected = k == cat
                    var foc by remember { mutableStateOf(false) }
                    val name = when (k) { "" -> "Todo"; "__fav" -> "Favoritos"; else -> k }
                    val count = when (k) { "" -> all.size; "__fav" -> all.count { it.id in favs }; else -> groups[k]?.size ?: 0 }
                    Row(
                        Modifier.fillMaxWidth().height(74.dp)
                            .dlClickable(RoundedCornerShape(0.dp), Color.Transparent, 0.dp, 1f, { foc = it; if (it) cat = k }) { cat = k }
                            .background(if (foc) Acc else if (selected) Acc.copy(alpha = 0.16f) else Color.Transparent)
                            .drawBehind {
                                if (selected && !foc) drawRect(Acc, Offset.Zero, Size(5.dp.toPx(), size.height))
                                drawRect(Color(0x0DFFFFFF), Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
                            }
                            .padding(horizontal = 30.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(name, Modifier.weight(1f), color = if (foc) OnAcc else if (selected) Txt else Txt.copy(alpha = 0.78f), fontSize = 29.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(count.toString(), color = if (foc) OnAcc.copy(alpha = 0.7f) else Dim, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans)
                    }
                }
            }
            if (items.isEmpty()) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text(if (all.isEmpty()) "Todavía no hay contenido VOD" else "Nada en esta categoría", color = Dim, fontSize = 27.sp, fontFamily = Sans)
            } else LazyVerticalGrid(
                GridCells.Fixed(6), Modifier.weight(1f).fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(items, key = { it.id }) { c ->
                    var foc by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(12.dp)
                    Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 14.dp)) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(0.713f)
                                .dlClickable(shape, Acc, 5.dp, 1f, { foc = it }) { vm.play(c, items) }
                                .background(Color(0xFF13202D)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c.logo.isNotBlank()) AsyncImage(c.logo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Text(c.name.trim().take(1).uppercase(), color = Color(0xD9FFFFFF), fontSize = 96.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Sans)
                        }
                        Text(c.name, color = if (foc) Acc else Txt, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp))
                        Text(vodKind(c).uppercase().replace("MOVIE", "PELÍCULA").replace("SERIES", "SERIE"), color = Dim, fontSize = 19.sp, fontFamily = Sans, letterSpacing = 1.5.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}
