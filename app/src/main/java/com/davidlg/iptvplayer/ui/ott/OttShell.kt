package com.davidlg.iptvplayer.ui.ott

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.OttTab
import com.davidlg.iptvplayer.Screen
import com.davidlg.iptvplayer.ui.Poppins
import com.davidlg.iptvplayer.ui.dlClickable
import com.davidlg.iptvplayer.ui.profiles.ProfileAvatar
import kotlinx.coroutines.delay

/** Modo OTT (el "nuevo"): barra superior + Inicio / TV en vivo / EPG / VOD / Mi lista. */
@Composable
fun OttShell(vm: MainViewModel) {
    val contentFr = remember { FocusRequester() }
    // Al cambiar de sección el foco entra al contenido (como en la app de LG).
    LaunchedEffect(vm.ottTab) { delay(150); runCatching { contentFr.requestFocus() } }
    androidx.activity.compose.BackHandler(vm.ottTab != OttTab.Start) { vm.ottTab = OttTab.Start }
    Column(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF14110C), Color(0xFF0A0908), Color(0xFF050505)))
        )
    ) {
        OttTopBar(vm)
        Box(Modifier.fillMaxWidth().weight(1f).focusRequester(contentFr).focusGroup()) {
            when (vm.ottTab) {
                OttTab.Start -> OttStart(vm)
                OttTab.Live -> OttLive(vm)
                OttTab.Epg -> OttEpg(vm)
                OttTab.Movie -> OttVod(vm, "movie", "Películas")
                OttTab.Series -> OttVod(vm, "series", "Series")
                OttTab.Anime -> OttVod(vm, "anime", "Anime")
                OttTab.Fav -> OttVod(vm, "fav", "Mi lista")
            }
        }
    }
}

private val TABS = listOf(
    OttTab.Start to "Inicio",
    OttTab.Live to "TV en vivo",
    OttTab.Epg to "EPG",
    OttTab.Movie to "Películas",
    OttTab.Series to "Series",
    OttTab.Anime to "Anime",
)

private val Ink = Color(0xFFEFE6D8)

/** Barra superior: logo · píldora de pestañas · perfil · ajustes. */
@Composable
private fun OttTopBar(vm: MainViewModel) {
    val profile by vm.activeProfile.collectAsState()
    Row(
        Modifier.fillMaxWidth().height(112.dp).padding(start = 36.dp, end = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoMark(64.dp)
        Text(
            "DavidLG IPTV", color = Ink, fontSize = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Poppins,
            letterSpacing = (-0.5).sp, maxLines = 1, modifier = Modifier.padding(start = 20.dp, end = 52.dp),
        )
        // Píldora de pestañas
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color(0x4D2A3558))
                .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            for ((tab, label) in TABS) {
                val sel = vm.ottTab == tab
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier.height(62.dp)
                        .dlClickable(shape, Color.White, 3.dp, 1.04f) { vm.ottTab = tab }
                        .background(if (sel) Color(0x38FFFFFF) else Color.Transparent)
                        .then(if (sel) Modifier.border(2.5.dp, Color(0xE6FFFFFF), shape) else Modifier)
                        .padding(horizontal = 30.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, color = if (sel) Color.White else Ink.copy(alpha = 0.92f), fontSize = 27.sp,
                        fontWeight = if (sel) FontWeight.Medium else FontWeight.SemiBold, fontFamily = Poppins, maxLines = 1,
                    )
                }
            }
        }
        Box(Modifier.weight(1f))
        // Perfil (cambiar de perfil)
        Row(
            Modifier.height(64.dp)
                .dlClickable(RoundedCornerShape(50), Color.White, 3.dp, 1.04f) { vm.showProfileSwitcher() }
                .background(Color(0x242A3558), RoundedCornerShape(50))
                .padding(start = 7.dp, end = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(50.dp).clip(CircleShape)) { ProfileAvatar(profile.av, 50.dp) }
            Text(profile.name, color = Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, fontFamily = Poppins, maxLines = 1, modifier = Modifier.padding(start = 14.dp, end = 16.dp))
            Text("⇄", color = Ink, fontSize = 30.sp)
        }
        Box(Modifier.size(14.dp))
        // Ajustes
        Row(
            Modifier.height(64.dp)
                .dlClickable(RoundedCornerShape(50), Color.White, 3.dp, 1.04f) { vm.screen = Screen.Settings }
                .background(Color(0x242A3558), RoundedCornerShape(50))
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SvgIcon(Ico.gear, 32.dp, Ink, 1.8f)
            Text("Ajustes", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, fontFamily = Poppins, maxLines = 1, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/** Marca: triángulo de "play" redondeado en tono arena, con la cara izquierda más oscura. */
@Composable
private fun LogoMark(size: Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val r = s * 0.13f
        drawRoundRect(Color(0xFF8E7A64), Offset(s * 0.06f, s * 0.08f), Size(s * 0.17f, s * 0.84f), CornerRadius(r))
        val tri = Path().apply {
            moveTo(s * 0.24f + r / 2, s * 0.08f + r / 2)
            lineTo(s * 0.96f - r / 2, s * 0.50f)
            lineTo(s * 0.24f + r / 2, s * 0.92f - r / 2)
            close()
        }
        val brush = Brush.linearGradient(listOf(Color(0xFFF1E4CE), Color(0xFFB99E80)), Offset(0f, 0f), Offset(s, s))
        drawPath(tri, brush, style = Fill)
        drawPath(tri, brush, style = Stroke(width = r, join = StrokeJoin.Round))
    }
}
