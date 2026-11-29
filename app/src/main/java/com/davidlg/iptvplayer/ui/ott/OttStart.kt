package com.davidlg.iptvplayer.ui.ott

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.OttTab
import com.davidlg.iptvplayer.R
import com.davidlg.iptvplayer.Screen
import com.davidlg.iptvplayer.data.EpgStore
import com.davidlg.iptvplayer.data.Channel
import androidx.compose.foundation.lazy.items
import com.davidlg.iptvplayer.ui.Poppins
import com.davidlg.iptvplayer.ui.dlClickable

internal fun greetingNow(): String {
    val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return if (h in 5..11) "Buenos días" else if (h in 12..18) "Buenas tardes" else "Buenas noches"
}

/** Cola de episodios hermanos (mismo título de serie) para que "Siguiente episodio" funcione desde el inicio. */
private fun queueFor(vm: MainViewModel, c: Channel): List<Channel> {
    val e = com.davidlg.iptvplayer.ui.vod.VodIndex.parse(c) ?: return listOf(c)
    return vm.vod.value.mapNotNull { x -> com.davidlg.iptvplayer.ui.vod.VodIndex.parse(x)?.takeIf { it.show.equals(e.show, true) && x.sourceId == c.sourceId } }
        .sortedWith(compareBy({ it.season }, { it.ep })).map { it.ch }.ifEmpty { listOf(c) }
}

/** Inicio OTT: hero con vista previa silenciosa + filas horizontales (Seguir viendo, Canales, Tendencias, Agregado recientemente). */
@Composable
fun OttStart(vm: MainViewModel) {
    val live by vm.live.collectAsState()
    val vod by vm.vod.collectAsState()
    val recents by vm.recents.collectAsState()
    val epgVer by vm.epgVersion.collectAsState()
    val last = remember(recents, live) { vm.recentChannels().firstOrNull() }
    val target = last ?: live.firstOrNull()
    val prog = remember(target, epgVer) { target?.let { EpgStore.now(it) } }
    val groupsCount = remember(live) { live.map { it.group }.distinct().size }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    // Filas
    val recentLive = remember(recents, live) { vm.recentChannels().take(20) }
    val resumeVod = remember(vod, recents) {
        val keys = try { vm.prefs.getKv("davidlgVodProgress").json().keys().asSequence().toList() } catch (_: Exception) { emptyList() }
        keys.mapNotNull { vm.channelById(it) }.filter { it.isVod }.take(20)
    }
    val trending = remember(vod) {
        val seed = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR).toLong()
        vod.shuffled(java.util.Random(seed)).take(20)
    }
    val added = remember(vod) { vod.takeLast(20).reversed() }

    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(start = 84.dp, end = 84.dp, top = 30.dp), verticalArrangement = Arrangement.spacedBy(30.dp)) {
        // ---------- Hero con vista previa ----------
        item {
            Box(
                Modifier.fillMaxWidth().height(470.dp).clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF0B0A09))
                    .border(1.dp, Color(0x29E0C38A), RoundedCornerShape(28.dp))
            ) {
                if (target != null) PreviewPlayer(vm, target, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.72f), 1200)
                else Image(painterResource(R.drawable.logo_mark), null, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(380.dp).alpha(0.9f), contentScale = ContentScale.Fit)
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(0f to Color(0xFF080706), 0.34f to Color(0xF2080706), 0.62f to Color(0x59080706), 1f to Color(0x1A080706))
                    )
                )
                Column(Modifier.padding(start = 64.dp, top = 46.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(38.dp).height(2.dp).background(OttGoldDim))
                        Text(
                            "DAVIDLG IPTV · " + esDate("EEEE, d 'de' MMMM").uppercase(),
                            color = OttGoldDim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = Poppins,
                            letterSpacing = 3.64.sp, modifier = Modifier.padding(start = 14.dp),
                        )
                    }
                    Text(
                        greetingNow() + ", " + vm.activeProfile.collectAsState().value.name, fontSize = 52.sp, fontWeight = FontWeight.Bold, fontFamily = Poppins, letterSpacing = (-1.2).sp,
                        style = TextStyle(brush = Brush.verticalGradient(0.15f to Color.White, 1f to OttCream)), maxLines = 1,
                        modifier = Modifier.width(900.dp).padding(top = 14.dp, bottom = 10.dp),
                    )
                    if (target != null) {
                        Text("AHORA EN " + target.name.uppercase(), color = OttGoldDim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = Poppins, letterSpacing = 3.sp, maxLines = 1, modifier = Modifier.width(700.dp))
                        Text(prog?.title ?: "Televisión en vivo", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = Poppins, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(700.dp).padding(top = 6.dp))
                        Text(prog?.desc.orEmpty(), color = OttText.copy(alpha = 0.72f), fontSize = 20.sp, lineHeight = 29.sp, fontFamily = Poppins, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(700.dp).padding(top = 8.dp, bottom = 22.dp))
                    } else {
                        Text("Agrega una lista M3U o Xtream en Ajustes para empezar.", color = OttText.copy(alpha = 0.72f), fontSize = 24.sp, fontFamily = Poppins, modifier = Modifier.width(700.dp).padding(bottom = 26.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        GoldPill("▶  CONTINUAR VIENDO", 19, 38, 19, Modifier.focusRequester(first), 1.14f) {
                            val c = last ?: live.firstOrNull()
                            if (c != null) vm.play(c, live) else vm.ottTab = OttTab.Live
                        }
                        GoldPill("TV EN VIVO", 19, 38, 19, Modifier, 1.14f) { vm.ottTab = OttTab.Live }
                    }
                }
                if (target != null && prog != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(EpgStore.progress(prog)).fillMaxHeight().background(OttGold))
                }
            }
        }
        // ---------- Filas ----------
        if (resumeVod.isNotEmpty()) item { MediaRow("Seguir viendo", resumeVod) { c -> vm.play(c, queueFor(vm, c), vm.vodProgress(c.id).takeIf { it > 10_000 } ?: 0L) } }
        if (recentLive.isNotEmpty()) item { MediaRow("Canales recientes", recentLive, wide = true) { c -> vm.play(c, live) } }
        if (trending.isNotEmpty()) item { MediaRow("Tendencias", trending) { c -> vm.play(c, queueFor(vm, c)) } }
        if (added.isNotEmpty()) item { MediaRow("Agregado recientemente", added) { c -> vm.play(c, queueFor(vm, c)) } }
        // ---------- Tarjetas ----------
        item {
            Row(Modifier.fillMaxWidth().height(200.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                StartCard(Ico.tv, "TV EN VIVO", "Explora categorías y canales", Modifier.weight(1f)) { vm.ottTab = OttTab.Live }
                StartCard(Ico.play, "PELÍCULAS Y SERIES", if (vod.isEmpty()) "Explora tu catálogo VOD" else "${vod.size} títulos disponibles", Modifier.weight(1f)) { vm.ottTab = OttTab.Movie }
                StartCard(Ico.fav, "MI LISTA", "Tus favoritos", Modifier.weight(1f)) { vm.ottTab = OttTab.Fav }
                StartCard(Ico.gear, "AJUSTES", "Configura listas, vídeo y sonido", Modifier.weight(1f)) { vm.screen = Screen.Settings }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 40.dp)) {
                Stat("ÚLTIMO CANAL", last?.name ?: "Ninguno", Modifier.weight(838f))
                Box(Modifier.width(1.dp).height(72.dp).background(Color(0x33E0C38A)))
                Stat("CANALES CARGADOS", "%,d".format(live.size), Modifier.weight(437f).padding(start = 34.dp))
                Box(Modifier.width(1.dp).height(72.dp).background(Color(0x33E0C38A)))
                Stat("GRUPOS", groupsCount.toString(), Modifier.weight(476f).padding(start = 34.dp))
            }
        }
    }
}

@Composable
private fun MediaRow(title: String, list: List<Channel>, wide: Boolean = false, onClick: (Channel) -> Unit) {
    Column {
        Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = Poppins, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp))
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp)) {
            items(list, key = { it.id }) { c ->
                val shape = RoundedCornerShape(14.dp)
                Box(
                    Modifier.size(if (wide) 300.dp else 200.dp, if (wide) 170.dp else 290.dp)
                        .dlClickable(shape, OttGold, 3.dp, 1.06f, null) { onClick(c) }
                        .background(Brush.verticalGradient(listOf(Color(0xFF3A2C2A), Color(0xFF1E1412)))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (c.logo.isNotBlank()) AsyncImage(c.logo, null, Modifier.fillMaxSize().padding(if (wide) 22.dp else 0.dp), contentScale = if (wide) ContentScale.Fit else ContentScale.Crop)
                    else Text(c.name.take(2).uppercase(), color = OttGold, fontSize = 44.sp, fontWeight = FontWeight.Black, fontFamily = Poppins)
                    Text(
                        c.name, color = Color.White, fontSize = 16.sp, fontFamily = Poppins, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier.padding(top = 0.dp)) {
        Text(label, color = OttGoldDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = Poppins, letterSpacing = 2.64.sp)
        Text(value, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, fontFamily = Poppins, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun StartCard(ico: List<String>, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.fillMaxHeight()
            .dlClickable(shape, Color.White, 3.dp, 1.03f, null, onClick)
            .background(Brush.linearGradient(listOf(Color(0xFF1A1512), Color(0xFF15110E), Color(0xFF0B0A09)), tileMode = TileMode.Clamp))
            .border(1.dp, Color(0xFF3A3126), shape)
    ) {
        Column(Modifier.padding(start = 30.dp, top = 30.dp, end = 30.dp, bottom = 28.dp)) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0x3DE0C38A), Color(0x0FE0C38A))))
                    .border(1.dp, Color(0x57E0C38A), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) { SvgIcon(ico, 34.dp, OttCream, 1.7f) }
            Box(Modifier.weight(1f))
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Poppins, letterSpacing = 0.88.sp, maxLines = 1)
            Text(sub, color = OttText.copy(alpha = 0.58f), fontSize = 15.sp, fontFamily = Poppins, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 28.dp).size(42.dp).clip(RoundedCornerShape(50))
                .border(1.dp, Color(0x59E0C38A), RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) { Text("›", color = OttCream, fontSize = 22.sp) }
    }
}
