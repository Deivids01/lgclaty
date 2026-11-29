package com.davidlg.iptvplayer.ui.classic

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.Screen
import com.davidlg.iptvplayer.data.Channel
import com.davidlg.iptvplayer.data.EpgStore
import com.davidlg.iptvplayer.ui.Sans
import com.davidlg.iptvplayer.ui.dlClickable
import com.davidlg.iptvplayer.ui.profiles.ProfileAvatar
import com.davidlg.iptvplayer.ui.vod.ClassicVodTab
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CTab(val label: String) { Live("TV en vivo"), Guide("Guía"), Vod("Películas y series"), Settings("Ajustes") }

private const val RECENT = "__recent"
private val Faint = Color(0x09FFFFFF)   // rgba(255,255,255,.035)
private val RowLine = Color(0x0DFFFFFF) // rgba(255,255,255,.05)

/** Modo clásico (estilo TiviMate): barra de pestañas + TV en vivo / Guía / Películas y series. */
@Composable
fun ClassicShell(vm: MainViewModel) {
    var tab by remember { mutableStateOf(CTab.Live) }
    val live by vm.live.collectAsState()
    val contentFr = remember { FocusRequester() }
    LaunchedEffect(tab) { delay(150); runCatching { contentFr.requestFocus() } }
    BackHandler(tab != CTab.Live) { tab = CTab.Live }

    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0A1C30), Color(0xFF050D17), Color(0xFF02060C))))) {
        ClassicTopBar(vm, tab) { t -> if (t == CTab.Settings) vm.screen = Screen.Settings else tab = t }
        Box(Modifier.fillMaxSize().focusRequester(contentFr).focusGroup()) {
            when (tab) {
                CTab.Live -> ClassicLive(vm, live)
                CTab.Guide -> ClassicGuide(vm, live)
                CTab.Vod -> ClassicVodTab(vm)
                CTab.Settings -> {}
            }
        }
    }
}

@Composable
private fun ClassicTopBar(vm: MainViewModel, tab: CTab, onTab: (CTab) -> Unit) {
    val profile by vm.activeProfile.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val src by vm.sourceFilter.collectAsState()
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (true) { clock = SimpleDateFormat("HH:mm", Locale.US).format(Date()); delay(1000) } }
    val srcName = when {
        playlists.isEmpty() -> "Sin listas"
        src == "all" -> "Todas las listas · ${playlists.size}"
        else -> playlists.firstOrNull { it.id == src }?.name ?: "Todas"
    }

    Row(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            for (t in CTab.values()) {
                var foc by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(14.dp)
                val active = t == tab
                Box(
                    Modifier.height(62.dp).dlClickable(shape, Color.Transparent, 0.dp, 1f, { foc = it }) { onTab(t) }
                        .background(if (foc) ClassicAcc else Color.Transparent)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t.label, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, maxLines = 1,
                        color = if (foc) ClassicOnAcc else if (active) ClassicText else ClassicText.copy(alpha = 0.58f),
                        modifier = Modifier.drawBehind {
                            if (active && !foc) drawRoundRect(ClassicAcc, Offset(0f, size.height + 3.dp.toPx()), Size(size.width, 4.dp.toPx()), CornerRadius(3.dp.toPx()))
                        },
                    )
                }
            }
        }
        Box(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(30.dp), verticalAlignment = Alignment.CenterVertically) {
            // FUENTE
            var fs by remember { mutableStateOf(false) }
            val s14 = RoundedCornerShape(14.dp)
            Column(
                Modifier.height(62.dp)
                    .dlClickable(s14, Color.Transparent, 0.dp, 1f, { fs = it }) {
                        val ids = listOf("all") + playlists.map { it.id }
                        vm.setSourceFilter(ids[(ids.indexOf(src).coerceAtLeast(0) + 1) % ids.size])
                    }
                    .background(if (fs) ClassicAcc else Color(0x0FFFFFFF))
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center,
            ) {
                Text("FUENTE", color = if (fs) ClassicOnAcc else ClassicDim, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, letterSpacing = 3.sp)
                Text(srcName, color = if (fs) ClassicOnAcc else ClassicText, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 420.dp))
            }
            Text(clock, color = ClassicText, fontSize = 38.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans)
            var ps by remember { mutableStateOf(false) }
            Row(
                Modifier.height(62.dp).dlClickable(s14, Color.Transparent, 0.dp, 1f, { ps = it }) { vm.showProfileSwitcher() }
                    .background(if (ps) ClassicAcc else Color(0x0FFFFFFF)).padding(start = 8.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))) { ProfileAvatar(profile.av, 46.dp) }
                Text(profile.name, color = if (ps) ClassicOnAcc else ClassicText, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp))
            }
        }
    }
}

// ============================ TV en vivo ============================
@Composable
private fun ClassicLive(vm: MainViewModel, live: List<Channel>) {
    val epgVer by vm.epgVersion.collectAsState()
    val recents by vm.recents.collectAsState()
    val recentList = remember(recents, live) { vm.recentChannels() }
    val numById = remember(live) { live.withIndex().associate { it.value.id to it.index + 1 } }
    val groups = remember(live) { live.groupBy { it.group.ifBlank { "Sin grupo" } } }
    var group by remember { mutableStateOf("") }              // "" = todos
    val list = remember(live, group, recentList) {
        when (group) { "" -> live; RECENT -> recentList; else -> groups[group].orEmpty() }
    }
    var sel by remember { mutableStateOf<Channel?>(null) }
    val cur = sel?.takeIf { c -> list.any { it.id == c.id } } ?: list.firstOrNull()
    val now = remember(cur, epgVer) { cur?.let { EpgStore.now(it) } }
    val next = remember(cur, epgVer) { cur?.let { EpgStore.next(it) } }

    Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, bottom = 28.dp)) {
        // ---- vista previa + información ----
        Row(Modifier.fillMaxWidth().height(342.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(46.dp)) {
            Box(Modifier.width(560.dp).height(315.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0D1722))) {
                if (!now?.icon.isNullOrBlank()) AsyncImage(now!!.icon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize().background(cur?.let { classicHue(it.name).copy(alpha = 0.9f) } ?: Color(0xFF0D1722)))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color(0x0D000000), 1f to Color(0xC7000000))))
                if (cur != null && cur.logo.isNotBlank()) AsyncImage(cur.logo, null, Modifier.align(Alignment.Center).size(260.dp, 150.dp), contentScale = ContentScale.Fit)
                Text("▶  Pulsa OK para ver", color = Color(0xEBFFFFFF), fontSize = 23.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 18.dp))
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 2.dp)) {
                if (cur != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Text(
                            classicPad(numById[cur.id] ?: cur.number), color = ClassicAcc, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Sans,
                            modifier = Modifier.width(84.dp).border(2.dp, ClassicAcc.copy(alpha = 0.85f), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 5.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Text(cur.name, color = ClassicText, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis, letterSpacing = (-0.5).sp, modifier = Modifier.weight(1f, false))
                        if (cur.group.isNotBlank()) Text(cur.group, color = ClassicDim, fontSize = 23.sp, fontFamily = Sans, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x12FFFFFF)).padding(horizontal = 14.dp, vertical = 4.dp))
                    }
                    Text(now?.title ?: "Sin información de guía", color = ClassicText, fontSize = 36.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 18.dp))
                    if (now != null) {
                        Text(classicHm(now.start) + " – " + classicHm(now.stop), color = ClassicDim, fontSize = 26.sp, fontFamily = Sans, modifier = Modifier.padding(top = 6.dp))
                        ClassicBar(classicProgress(now.start, now.stop), 8.dp, Modifier.padding(top = 14.dp).width(760.dp))
                        if (now.desc.isNotBlank()) Text(now.desc, color = ClassicText.copy(alpha = 0.72f), fontSize = 23.sp, lineHeight = 32.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, fontFamily = Sans, modifier = Modifier.padding(top = 16.dp).width(1000.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    if (next != null) Text("A continuación · ${classicHm(next.start)}  ${next.title}", color = ClassicAcc, fontSize = 25.sp, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
        }
        // ---- listas ----
        Row(Modifier.fillMaxSize().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            val keys = remember(groups, recentList) { buildList { add(""); if (recentList.isNotEmpty()) add(RECENT); addAll(groups.keys) } }
            LazyColumn(Modifier.width(410.dp).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Faint)) {
                items(keys) { g ->
                    val selected = g == group
                    var foc by remember { mutableStateOf(false) }
                    val name = when (g) { "" -> "Todos los canales"; RECENT -> "Recientes"; else -> g }
                    val count = when (g) { "" -> live.size; RECENT -> recentList.size; else -> groups[g]?.size ?: 0 }
                    Row(
                        Modifier.fillMaxWidth().height(74.dp)
                            .dlClickable(RoundedCornerShape(0.dp), Color.Transparent, 0.dp, 1f, { foc = it; if (it) { group = g; sel = null } }) { group = g; sel = null }
                            .background(if (foc) ClassicAcc else if (selected) ClassicAcc.copy(alpha = 0.16f) else Color.Transparent)
                            .drawBehind {
                                if (selected && !foc) drawRect(ClassicAcc, Offset.Zero, Size(5.dp.toPx(), size.height))
                                drawRect(RowLine, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
                            }
                            .padding(horizontal = 30.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(name, Modifier.weight(1f), color = if (foc) ClassicOnAcc else if (selected) ClassicText else ClassicText.copy(alpha = 0.78f), fontSize = 29.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(count.toString(), color = if (foc) ClassicOnAcc.copy(alpha = 0.7f) else ClassicDim, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans)
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Faint)) {
                items(list, key = { it.id }) { c ->
                    val p = remember(c, epgVer) { EpgStore.now(c) }
                    val selected = c.id == cur?.id
                    var foc by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().height(102.dp)
                            .dlClickable(RoundedCornerShape(0.dp), Color.Transparent, 0.dp, 1f, { foc = it; if (it) sel = c }) { vm.play(c, list) }
                            .background(
                                if (foc) Brush.horizontalGradient(listOf(ClassicAcc.copy(alpha = 0.38f), ClassicAcc.copy(alpha = 0.14f)))
                                else Brush.horizontalGradient(listOf(if (selected) ClassicAcc.copy(alpha = 0.12f) else Color.Transparent, if (selected) ClassicAcc.copy(alpha = 0.12f) else Color.Transparent))
                            )
                            .drawBehind {
                                if (foc) drawRect(ClassicAcc.copy(alpha = 0.95f), Offset.Zero, size, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6.dp.toPx()))
                                else drawRect(RowLine, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
                            }
                            .padding(horizontal = 30.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp),
                    ) {
                        Text(classicPad(numById[c.id] ?: c.number), Modifier.width(76.dp), color = if (foc) ClassicText else ClassicDim, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans)
                        ClassicLogo(c.logo, c.name, 92.dp, 70.dp, 34f)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(c.name, color = ClassicText, fontSize = 31.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p?.let { classicHm(it.start) + " " + it.title } ?: "Sin información de guía", color = if (foc) ClassicText.copy(alpha = 0.85f) else ClassicDim, fontSize = 24.sp, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p != null) ClassicBar(classicProgress(p.start, p.stop), 5.dp, Modifier.width(560.dp))
                        }
                    }
                }
            }
        }
    }
}

// ============================ Guía (rejilla horaria) ============================
private const val GH = 3 * 3600_000L      // ventana de 3 h
private const val HALF = 1800_000L
private const val GW = 1428               // ancho de la zona de programas (dp)

@Composable
private fun ClassicGuide(vm: MainViewModel, live: List<Channel>) {
    val epgVer by vm.epgVersion.collectAsState()
    val numById = remember(live) { live.withIndex().associate { it.value.id to it.index + 1 } }
    var ws by remember { mutableLongStateOf(((System.currentTimeMillis() - 900_000L) / HALF) * HALF) }
    var selRow by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { nowMs = System.currentTimeMillis(); delay(20_000) } }
    val dateTxt = remember(ws) {
        SimpleDateFormat("EEEE, d 'De' MMMM", Locale("es", "MX")).format(Date(ws))
            .split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }

    Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, bottom = 28.dp)) {
        Row(Modifier.padding(start = 6.dp, top = 2.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Text("Guía de programación", color = ClassicText, fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
            Text(dateTxt, color = ClassicDim, fontSize = 24.sp, fontFamily = Sans, modifier = Modifier.padding(bottom = 4.dp))
        }
        Box(Modifier.fillMaxSize().padding(top = 14.dp)) {
            Column(Modifier.fillMaxSize()) {
                // Escala de horas
                Row(Modifier.fillMaxWidth().height(50.dp)) {
                    Spacer(Modifier.width(380.dp))
                    Box(Modifier.width(GW.dp).fillMaxHeight()) {
                        for (i in 0 until 6) {
                            Text(
                                classicHm(ws + i * HALF), color = ClassicDim, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans,
                                modifier = Modifier.offset(x = (i * GW / 6).dp, y = 8.dp).height(34.dp)
                                    .drawBehind { drawRect(Color(0x1FFFFFFF), Offset.Zero, Size(2.dp.toPx(), size.height)) }
                                    .padding(start = 10.dp),
                            )
                        }
                    }
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0x08FFFFFF))) {
                    items(live.take(500), key = { it.id }) { c ->
                        val progs = remember(c, epgVer) { EpgStore.forChannel(c) }
                        GuideRow(vm, c, numById[c.id] ?: c.number, progs, live, ws, nowMs, selRow == c.id, { selRow = c.id }, { ws = it })
                    }
                }
            }
            // Línea de "ahora"
            val x = (nowMs - ws).toFloat() / GH
            if (x in 0f..1f) Box(
                Modifier.offset(x = (380 + x * GW).dp, y = 50.dp).width(3.dp).fillMaxHeight()
                    .background(Color(0xE6FF5A5A), RoundedCornerShape(2.dp))
            ) { Box(Modifier.offset(x = (-5).dp, y = (-8).dp).size(13.dp).background(Color(0xFFFF5A5A), CircleShape)) }
        }
    }
}

@Composable
private fun GuideRow(
    vm: MainViewModel, c: Channel, num: Int, progs: List<com.davidlg.iptvplayer.data.Program>, all: List<Channel>,
    ws: Long, nowMs: Long, selected: Boolean, onSel: () -> Unit, setWs: (Long) -> Unit,
) {
    val we = ws + GH
    Row(Modifier.fillMaxWidth().height(94.dp).drawBehind { drawRect(RowLine, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }) {
        Row(
            Modifier.width(380.dp).fillMaxHeight().background(if (selected) ClassicAcc.copy(alpha = 0.14f) else Color.Transparent)
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(classicPad(num), Modifier.width(58.dp), color = ClassicDim, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans)
            ClassicLogo(c.logo, c.name, 72.dp, 54.dp, 26f)
            Text(c.name, Modifier.weight(1f), color = ClassicText, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.width(GW.dp).fillMaxHeight()) {
            val visible = progs.filter { p -> val t = if (p.stop > 0) p.stop else p.start + 3600_000L; t > ws && p.start < we }
            if (visible.isEmpty()) {
                GuideBlock(0, GW - 4, "Sin información de guía", "", empty = true, now = false, onFocus = onSel) { vm.play(c, all) }
            } else visible.forEach { p ->
                val t = if (p.stop > 0) p.stop else p.start + 3600_000L
                val cs = maxOf(p.start, ws); val ce = minOf(t, we)
                val left = ((cs - ws).toFloat() / GH * GW).toInt()
                val w = maxOf(8, ((ce - cs).toFloat() / GH * GW).toInt() - 4)
                GuideBlock(
                    left, w, p.title, classicHm(p.start) + " – " + classicHm(t), empty = false, now = p.start <= nowMs && nowMs < t, onFocus = onSel,
                    onKey = { k ->
                        // Desplaza la ventana horaria al llegar a sus bordes.
                        if (k == Key.DirectionLeft && p.start <= ws) { setWs(ws - HALF); true }
                        else if (k == Key.DirectionRight && t >= we) { setWs(ws + HALF); true } else false
                    },
                ) { vm.play(c, all) }
            }
        }
    }
}

@Composable
private fun GuideBlock(
    left: Int, w: Int, title: String, time: String, empty: Boolean, now: Boolean, onFocus: () -> Unit,
    onKey: (Key) -> Boolean = { false }, onClick: () -> Unit,
) {
    var foc by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier.offset(x = left.dp).width(w.dp).fillMaxHeight().padding(vertical = 8.dp)
            .onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown) onKey(e.key) else false }
            .dlClickable(shape, Color.Transparent, 0.dp, 1f, { foc = it; if (it) onFocus() }, onClick)
            .background(if (foc) ClassicAcc else if (now) ClassicAcc.copy(alpha = 0.2f) else if (empty) Color(0x09FFFFFF) else Color(0x13FFFFFF))
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(title, color = if (foc) ClassicOnAcc else if (empty) ClassicDim else ClassicText, fontSize = 24.sp, fontWeight = if (empty) FontWeight.Medium else FontWeight.SemiBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (time.isNotEmpty()) Text(time, color = if (foc) ClassicOnAcc.copy(alpha = 0.78f) else ClassicDim, fontSize = 19.sp, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
}
