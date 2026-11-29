package com.davidlg.iptvplayer.ui.vod

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.OttTab
import com.davidlg.iptvplayer.data.Channel
import com.davidlg.iptvplayer.ui.Poppins
import com.davidlg.iptvplayer.ui.Sans
import com.davidlg.iptvplayer.ui.dlClickable
import org.json.JSONArray

private val SERIES_RX = Regex("""\bs\d{1,2}\s?e\d{1,3}\b|temporada|season|episodio""", RegexOption.IGNORE_CASE)

/** "movie" | "series" | "anime" según grupo y nombre (como ott-vod.js). */
internal fun vodKind(c: Channel): String {
    val g = c.group.lowercase()
    return when {
        g.contains("anime") -> "anime"
        g.contains("serie") || SERIES_RX.containsMatchIn(c.name) || c.url.contains("/series/") -> "series"
        else -> "movie"
    }
}

internal fun readFavs(vm: MainViewModel): Set<String> = try {
    val a = JSONArray(vm.prefs.getString("davidlgVodFavorites", "[]")); (0 until a.length()).map { a.getString(it) }.toSet()
} catch (_: Exception) { emptySet() }

internal fun writeFavs(vm: MainViewModel, s: Set<String>) = vm.prefs.putString("davidlgVodFavorites", JSONArray(s.toList()).toString())

/** Catálogo VOD (OTT). tab: Movie, Series, Anime o Fav (Mi lista). Filtros: género, año, calidad, orden y búsqueda instantánea. */
@Composable
fun VodScreen(vm: MainViewModel, tab: OttTab, classic: Boolean = false, onHome: () -> Unit) {
    val all by vm.vod.collectAsState()
    val vs by vm.vodSettings.collectAsState()
    var favs by remember { mutableStateOf(readFavs(vm)) }
    var q by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf<String?>(null) }
    var year by remember { mutableStateOf<Int?>(null) }
    var quality by remember { mutableStateOf<String?>(null) }
    var order by remember { mutableStateOf(vs.str("sort", "source")) }
    var detail by remember { mutableStateOf<Entry?>(null) }
    var picker by remember { mutableStateOf<Triple<String, List<String>, (Int) -> Unit>?>(null) }
    val acc = if (classic) Color(0xFF56AAFF) else Color(0xFFE0C38A)
    val font: FontFamily = if (classic) Sans else Poppins
    BackHandler(detail != null || picker != null) { if (picker != null) picker = null else detail = null }

    // Base de la pestaña (sin filtros) → sirve para listar géneros/años disponibles.
    val base = remember(all, tab, favs) {
        all.filter {
            when (tab) { OttTab.Movie -> vodKind(it) == "movie"; OttTab.Series -> vodKind(it) == "series"; OttTab.Anime -> vodKind(it) == "anime"; else -> it.id in favs }
        }
    }
    val genres = remember(base) { base.map { it.group.ifBlank { "Sin categoría" } }.distinct().sorted().take(400) }
    val years = remember(base) { base.mapNotNull { VodIndex.year(it) }.distinct().sortedDescending().take(120) }
    val filtering = q.isNotBlank() || genre != null || year != null || quality != null

    val entries = remember(base, q, genre, year, quality, order, tab) {
        var l = base
        if (q.isNotBlank()) l = l.filter { it.name.contains(q, true) || it.group.contains(q, true) }
        genre?.let { g -> l = l.filter { it.group.ifBlank { "Sin categoría" } == g } }
        year?.let { y -> l = l.filter { VodIndex.year(it) == y } }
        quality?.let { z -> l = l.filter { VodIndex.quality(it) == z } }
        l = when (order) {
            "az" -> l.sortedBy { it.name.lowercase() }
            "recent" -> l.reversed()
            "year" -> l.sortedByDescending { VodIndex.year(it) ?: 0 }
            else -> l
        }
        VodIndex.entries(l, tab == OttTab.Series || tab == OttTab.Anime)
    }
    val hero = entries.firstOrNull()
    val resume = remember(entries, detail) { entries.filter { e -> (e.eps?.any { vm.vodProgress(it.ch.id) > 10_000 } ?: (vm.vodProgress(e.ch.id) > 10_000)) }.take(40) }
    val rows = remember(entries) { entries.groupBy { it.ch.group.ifBlank { "Sin categoría" } }.toList() }

    fun openPicker(title: String, opts: List<String>, onPick: (Int) -> Unit) { picker = Triple(title, opts, onPick) }

    Column(Modifier.fillMaxSize().padding(horizontal = 64.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            var f by remember { mutableStateOf(false) }
            Box(Modifier.width(300.dp).height(52.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).border(if (f) 3.dp else 1.dp, if (f) acc else Color(0x33FFFFFF), RoundedCornerShape(14.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontFamily = font), cursorBrush = SolidColor(acc), modifier = Modifier.fillMaxWidth().onFocusChanged { f = it.isFocused })
                if (q.isEmpty()) Text("Buscar (instantáneo)…", color = Color(0x66FFFFFF), fontSize = 18.sp, fontFamily = font)
            }
            Chip("Género: " + (genre ?: "Todos"), font, genre != null) {
                openPicker("Género", listOf("Todos") + genres) { i -> genre = if (i == 0) null else genres[i - 1] }
            }
            Chip("Año: " + (year?.toString() ?: "Todos"), font, year != null) {
                openPicker("Año", listOf("Todos") + years.map { it.toString() }) { i -> year = if (i == 0) null else years[i - 1] }
            }
            Chip("Calidad: " + (quality ?: "Todas"), font, quality != null) {
                val o = listOf("Todas", "4K", "HDR", "FHD", "HD")
                openPicker("Calidad", o) { i -> quality = if (i == 0) null else o[i] }
            }
            Chip("Orden", font, order != "source") {
                val o = listOf("source" to "Orden de la lista", "az" to "Nombre A–Z", "recent" to "Añadidos recientemente", "year" to "Año: más nuevo")
                openPicker("Ordenar por", o.map { it.second }) { i -> order = o[i].first }
            }
            if (!classic && tab != OttTab.Fav) Chip("★ MI LISTA", font, false) { vm.ottTab = OttTab.Fav }
            Chip("‹ INICIO", font, false, onHome)
        }
        if (hero == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (tab == OttTab.Fav && !filtering) "Aún no tienes títulos en Mi lista" else "No hay resultados con estos filtros", color = Color(0x99FFFFFF), fontSize = 28.sp, fontFamily = font)
            }
        } else if (filtering || tab == OttTab.Fav) {
            Text("${entries.size} resultados", color = Color(0x99FFFFFF), fontSize = 18.sp, fontFamily = font, modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 8.dp))
            LazyVerticalGrid(GridCells.Fixed(6), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                gridItems(entries.take(600), key = { it.ch.id }) { e -> Poster(e, acc, font, Modifier.fillMaxWidth().aspectRatio(0.667f)) { detail = e } }
            }
        } else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Column(Modifier.padding(top = 40.dp, bottom = 18.dp)) {
                    Text("— DESTACADO DE TU LISTA", color = acc, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = font, letterSpacing = 4.sp)
                    Text(hero.title, color = Color(0xFFF6EEE0), fontSize = 60.sp, fontWeight = FontWeight.Bold, fontFamily = font, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
                    Text(kindEs(hero.ch) + (if (hero.eps != null) " · ${hero.eps.map { it.season }.distinct().size} temp. · ${hero.eps.size} episodios" else "") + " · " + hero.ch.group, color = Color.White, fontSize = 22.sp, fontFamily = font, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Btn("▶ REPRODUCIR", true, font) { playEntry(vm, hero) }
                        Btn("ⓘ MÁS INFORMACIÓN", false, font) { detail = hero }
                    }
                }
            }
            if (resume.isNotEmpty()) item(key = "resume") { RowOf("Seguir viendo", resume, acc, font) { detail = it } }
            items(rows, key = { it.first }) { (g, list) -> RowOf(g, list, acc, font) { detail = it } }
            item { Box(Modifier.height(40.dp)) }
        }
    }

    detail?.let { e -> DetailDialog(vm, e, favs, acc, font, { favs = it; writeFavs(vm, it) }) { detail = null } }
    picker?.let { (title, opts, onPick) -> PickOverlay(title, opts, acc, font, { picker = null }) { i -> picker = null; onPick(i) } }
}

private fun kindEs(c: Channel) = vodKind(c).uppercase().replace("MOVIE", "PELÍCULA").replace("SERIES", "SERIE")

/** Reproduce una película o el siguiente episodio por ver de una serie. */
private fun playEntry(vm: MainViewModel, e: Entry) {
    val eps = e.eps
    if (eps == null) { vm.play(e.ch, listOf(e.ch), vm.vodProgress(e.ch.id).takeIf { it > 10_000 } ?: 0L); return }
    val next = nextEp(vm, eps)
    vm.play(next.ch, eps.map { it.ch }, vm.vodProgress(next.ch.id).takeIf { it > 10_000 } ?: 0L)
}

/** Primer episodio con progreso a medias; si no, el primero sin ver (aprox.: el posterior al último con progreso). */
private fun nextEp(vm: MainViewModel, eps: List<Ep>): Ep {
    val partial = eps.lastOrNull { vm.vodProgress(it.ch.id) > 10_000 }
    return partial ?: eps.first()
}

@Composable private fun RowOf(title: String, list: List<Entry>, acc: Color, font: FontFamily, onOpen: (Entry) -> Unit) {
    Column {
        Text(title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = font, modifier = Modifier.padding(start = 8.dp, bottom = 12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
            items(list.take(150), key = { it.ch.id }) { e -> Poster(e, acc, font, Modifier.size(210.dp, 315.dp)) { onOpen(e) } }
        }
    }
}

@Composable
private fun DetailDialog(vm: MainViewModel, e: Entry, favs: Set<String>, acc: Color, font: FontFamily, onFavs: (Set<String>) -> Unit, onClose: () -> Unit) {
    val c = e.ch
    val fav = c.id in favs
    val eps = e.eps
    val seasons = remember(e) { eps?.map { it.season }?.distinct()?.sorted().orEmpty() }
    var season by remember(e) { mutableStateOf(eps?.let { nextEp(vm, it).season } ?: 0) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    val year = VodIndex.year(c)
    val ql = VodIndex.quality(c)
    Box(Modifier.fillMaxSize().background(Color(0xE6000000)), contentAlignment = Alignment.Center) {
        Row(Modifier.width(1400.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF14110C)).border(1.dp, acc.copy(alpha = .3f), RoundedCornerShape(24.dp)).padding(36.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
            Box(Modifier.width(280.dp).height(420.dp).clip(RoundedCornerShape(16.dp))) { PosterArt(c, acc, font, 80) }
            Column(Modifier.weight(1f)) {
                Text(e.title, color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Bold, fontFamily = font, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(kindEs(c), c.group, year?.toString(), ql.ifEmpty { null }).joinToString(" · "), color = acc, fontSize = 22.sp, fontFamily = font, modifier = Modifier.padding(vertical = 10.dp))
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (eps == null) {
                        val prog = vm.vodProgress(c.id)
                        Box(Modifier.focusRequester(first)) { Btn("▶ REPRODUCIR", true, font) { onClose(); vm.play(c, listOf(c), 0L) } }
                        if (prog > 10_000) Btn("↻ CONTINUAR", false, font) { onClose(); vm.play(c, listOf(c), prog) }
                    } else {
                        val nx = nextEp(vm, eps)
                        val has = vm.vodProgress(nx.ch.id) > 10_000
                        Box(Modifier.focusRequester(first)) { Btn((if (has) "↻ CONTINUAR" else "▶ REPRODUCIR") + "  T${nx.season} · E${nx.ep}", true, font) { onClose(); playEntry(vm, e) } }
                    }
                    Btn(if (fav) "★ EN MI LISTA" else "☆ MI LISTA", false, font) { onFavs(if (fav) favs - c.id else favs + c.id) }
                    Btn("CERRAR", false, font, onClose)
                }
                if (eps != null) {
                    Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        seasons.forEach { sn -> Chip("Temporada $sn", font, sn == season) { season = sn } }
                    }
                    val list = eps.filter { it.season == season }
                    LazyColumn(Modifier.padding(top = 14.dp).height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(list, key = { it.ch.id }) { ep ->
                            val pr = vm.vodProgress(ep.ch.id)
                            val sh = RoundedCornerShape(10.dp)
                            Row(
                                Modifier.fillMaxWidth().height(58.dp).dlClickable(sh, acc, 3.dp, 1f, null) { onClose(); vm.play(ep.ch, eps.map { it.ch }, pr.takeIf { it > 10_000 } ?: 0L) }
                                    .background(Color(0x14FFFFFF)).padding(horizontal = 18.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Text("E" + ep.ep.toString().padStart(2, '0'), color = acc, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = font)
                                Text(ep.ch.name, Modifier.weight(1f), color = Color.White, fontSize = 22.sp, fontFamily = font, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (pr > 10_000) Text("en curso", color = acc, fontSize = 16.sp, fontFamily = font)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickOverlay(title: String, opts: List<String>, acc: Color, font: FontFamily, onCancel: () -> Unit, onPick: (Int) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color(0xE6000000)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(720.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF14110C)).border(1.dp, acc.copy(alpha = .3f), RoundedCornerShape(22.dp)).padding(32.dp)) {
            Text(title, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold, fontFamily = font, modifier = Modifier.padding(bottom = 16.dp))
            LazyColumn(Modifier.height(560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(opts) { i, o ->
                    val sh = RoundedCornerShape(12.dp)
                    Text(o, color = Color.White, fontSize = 26.sp, fontFamily = font, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                            .dlClickable(sh, acc, 3.dp, 1f, null) { onPick(i) }.background(Color(0x14FFFFFF)).padding(horizontal = 22.dp, vertical = 14.dp))
                }
            }
        }
    }
}

@Composable private fun Chip(t: String, font: FontFamily, on: Boolean, onClick: () -> Unit) {
    val s = RoundedCornerShape(50)
    Text(t, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = font, maxLines = 1,
        modifier = Modifier.dlClickable(s, Color.White, 3.dp, 1.03f, null, onClick).background(if (on) Color(0x33E0C38A) else Color(0x14FFFFFF)).border(1.dp, if (on) Color(0xFFE0C38A) else Color(0x33FFFFFF), s).padding(horizontal = 20.dp, vertical = 12.dp))
}

@Composable private fun Btn(t: String, primary: Boolean, font: FontFamily, onClick: () -> Unit) {
    val s = RoundedCornerShape(8.dp)
    Text(t, color = if (primary) Color.Black else Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = font,
        modifier = Modifier.dlClickable(s, Color(0xFFE0C38A), 3.dp, 1.04f, null, onClick).background(if (primary) Color.White else Color(0xFF555555)).padding(horizontal = 26.dp, vertical = 16.dp))
}

@Composable private fun PosterArt(c: Channel, acc: Color, font: FontFamily, fs: Int) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A2C2A), Color(0xFF1E1412)))), contentAlignment = Alignment.Center) {
        if (c.logo.isNotBlank()) AsyncImage(c.logo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(c.name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase(), color = acc, fontSize = fs.sp, fontWeight = FontWeight.Black, fontFamily = font)
    }
}

@Composable private fun Poster(e: Entry, acc: Color, font: FontFamily, modifier: Modifier, onClick: () -> Unit) {
    val s = RoundedCornerShape(12.dp)
    val c = e.ch
    val ql = VodIndex.quality(c)
    Box(modifier.dlClickable(s, acc, 3.dp, 1.06f, null, onClick)) {
        PosterArt(c, acc, font, 72)
        Text(kindEs(c), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = font,
            modifier = Modifier.padding(10.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xCC000000)).padding(horizontal = 8.dp, vertical = 3.dp))
        if (ql == "4K" || ql == "HDR") Text(ql, color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Black, fontFamily = font,
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(6.dp)).background(acc).padding(horizontal = 8.dp, vertical = 3.dp))
        Text(e.title, color = Color.White, fontSize = 16.sp, fontFamily = font, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(10.dp))
    }
}
