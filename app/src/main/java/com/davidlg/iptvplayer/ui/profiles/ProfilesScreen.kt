package com.davidlg.iptvplayer.ui.profiles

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.Screen
import com.davidlg.iptvplayer.data.AppPrefs
import com.davidlg.iptvplayer.data.Profile
import com.davidlg.iptvplayer.ui.Sans
import com.davidlg.iptvplayer.ui.dlClickable
import kotlinx.coroutines.delay

private val PfAcc = Color(0xFFE0C38A)   // acento dorado del modo OTT (--acc-rgb)
private val PfDim = Color(0xFF8F9BAB)

private sealed interface PfDialog {
    data class Edit(val p: Profile?) : PfDialog
    data class Confirm(val p: Profile) : PfDialog
    /** set=false: pedir el PIN para entrar; set=true: crear/cambiar el PIN. */
    data class Pin(val p: Profile, val set: Boolean, val old: String = "", val change: Boolean = false) : PfDialog
}

/** Pantalla "¿Quién está viendo?" — réplica de profiles.js / profiles.css. */
@Composable
fun ProfilesScreen(vm: MainViewModel) {
    val profiles by vm.profiles.collectAsState()
    val active by vm.activeProfile.collectAsState()
    var manage by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<PfDialog?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }

    // Atrás: cierra diálogo → sale del modo administrar → (si se abrió desde la app) vuelve.
    BackHandler(enabled = dialog != null || manage || vm.profileMode == "switch") {
        when {
            dialog != null -> dialog = null
            manage -> manage = false
            else -> vm.screen = Screen.Main
        }
    }
    LaunchedEffect(toast) { if (toast != null) { delay(3200); toast = null } }
    LaunchedEffect(dialog == null) { if (dialog == null) runCatching { firstFocus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().background(
            Brush.radialGradient(
                colors = listOf(Color(0xFF1B2140), Color(0xFF0A0F1E), Color(0xFF05070D)),
                center = Offset(960f, 0f), radius = 1500f,
            )
        ),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "¡Hola!", color = PfAcc, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans,
                letterSpacing = 1.4.sp, modifier = Modifier.then(if (manage || leaving) Modifier.height(0.dp) else Modifier),
            )
            Text(
                if (leaving) "Cambiando de perfil…" else if (manage) "Administrar perfiles" else "¿Quién está viendo?",
                color = Color(0xFFF4F6F9), fontSize = 84.sp, fontWeight = FontWeight.Bold, fontFamily = Sans,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
            )
            Row(
                Modifier.padding(top = 84.dp).height(300.dp),
                horizontalArrangement = Arrangement.spacedBy(54.dp),
                verticalAlignment = Alignment.Top,
            ) {
                profiles.forEachIndexed { i, p ->
                    PfCard(
                        p.name, p.av, manage, p.id == active.id,
                        if (p.id == active.id) Modifier.focusRequester(firstFocus) else Modifier,
                    ) {
                        if (manage) dialog = PfDialog.Edit(p)
                        else if (p.locked && p.id != active.id) dialog = PfDialog.Pin(p, false)
                        else if (p.id == active.id) vm.selectProfile(p.id)
                        else { leaving = true; vm.selectProfile(p.id) }
                    }
                }
                if (profiles.size < AppPrefs.MAX_PROFILES) PfAddCard { dialog = PfDialog.Edit(null) }
            }
            var mfoc by remember { mutableStateOf(false) }
            Box(
                Modifier.padding(top = 96.dp).widthIn(min = 420.dp).height(84.dp)
                    .dlClickable(RoundedCornerShape(12.dp), Color.White, 0.dp, 1f, { mfoc = it }) { manage = !manage }
                    .background(if (mfoc) Color.White else Color.Transparent)
                    .pfManageStyle(mfoc),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    (if (manage) "Listo" else "Administrar perfiles").uppercase(),
                    color = if (mfoc) Color(0xFF111111) else Color(0xBFFFFFFF), fontSize = 31.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans,
                    letterSpacing = 1.5.sp, modifier = Modifier.padding(horizontal = 54.dp),
                )
            }
        }

        dialog?.let { d ->
            Box(Modifier.fillMaxSize().background(Color(0xC7000000)), contentAlignment = Alignment.Center) {
                when (d) {
                    is PfDialog.Edit -> EditDialog(vm, d.p, profiles, onDone = { dialog = null }, onToast = { toast = it },
                        onDelete = { p -> dialog = PfDialog.Confirm(p) },
                        onPin = { p -> dialog = if (p.locked) PfDialog.Pin(p, false, change = true) else PfDialog.Pin(p, true) })
                    is PfDialog.Confirm -> ConfirmDialog(d.p, onCancel = { dialog = PfDialog.Edit(d.p) },
                        onDelete = { vm.deleteProfile(d.p.id); dialog = null; toast = "Perfil eliminado" })
                    is PfDialog.Pin -> PinDialog(
                        d.p, d.set,
                        verify = { pin, cb -> vm.verifyPin(d.p, pin, cb) },
                        onCancel = { dialog = if (d.set || d.change) PfDialog.Edit(d.p) else null },
                        onDone = { pin ->
                            when {
                                !d.set && d.change -> dialog = PfDialog.Pin(d.p, true, pin)
                                !d.set -> { dialog = null; leaving = true; vm.selectProfile(d.p.id) }
                                else -> vm.changePin(d.p, d.old, pin) { err ->
                                    toast = err.ifEmpty { if (pin.isEmpty()) "PIN eliminado" else "PIN guardado" }; dialog = null
                                }
                            }
                        },
                    )
                }
            }
        }
        toast?.let {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp).widthIn(max = 1100.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Color(0xFF1A222D))
                    .border(1.dp, PfAcc.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 40.dp, vertical = 20.dp)
            ) { Text(it, color = Color.White, fontSize = 27.sp, fontFamily = Sans, textAlign = TextAlign.Center) }
        }
    }
}

private fun Modifier.pfManageStyle(focused: Boolean): Modifier =
    this.border(3.dp, if (focused) Color.White else Color(0x59FFFFFF), RoundedCornerShape(12.dp))

@Composable
private fun PfCard(name: String, av: Int, manage: Boolean, isActive: Boolean, extra: Modifier, onClick: () -> Unit) {
    var foc by remember { mutableStateOf(false) }
    Column(Modifier.width(212.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(212.dp).then(extra)
                .dlClickable(RoundedCornerShape(18.dp), Color.White, 6.dp, 1.1f, { foc = it }, onClick),
        ) {
            ProfileAvatar(av, 212.dp)
            if (manage) {
                Box(Modifier.fillMaxSize().background(Color(0x73000000)))
                Box(
                    Modifier.align(Alignment.Center).size(84.dp).clip(RoundedCornerShape(50))
                        .background(Color(0x8C000000)).border(3.dp, Color.White, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center,
                ) { Text("✎", color = Color.White, fontSize = 44.sp) }
            }
        }
        Text(
            name, color = if (foc) Color.White else PfDim, fontSize = 31.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 24.dp).widthIn(max = 230.dp),
        )
    }
}

@Composable
private fun PfAddCard(onClick: () -> Unit) {
    var foc by remember { mutableStateOf(false) }
    Column(Modifier.width(212.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(212.dp)
                .dlClickable(RoundedCornerShape(18.dp), Color.White, 4.dp, 1.1f, { foc = it }, onClick)
                .background(if (foc) Color(0x1FFFFFFF) else Color(0x0FFFFFFF))
                .drawBehind {
                    if (!foc) drawRoundRect(
                        Color(0x47FFFFFF), cornerRadius = CornerRadius(18f), size = Size(size.width, size.height),
                        style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))),
                    )
                },
            contentAlignment = Alignment.Center,
        ) { Text("+", color = if (foc) Color.White else Color(0x8CFFFFFF), fontSize = 120.sp, fontWeight = FontWeight.Light, fontFamily = Sans) }
        Text(
            "Añadir perfil", color = if (foc) Color.White else PfDim, fontSize = 31.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = Sans, modifier = Modifier.padding(top = 24.dp),
        )
    }
}

@Composable
private fun PfDlgBox(width: Int, content: @Composable () -> Unit) {
    Column(
        Modifier.width(width.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF10151C))
            .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(24.dp))
            .padding(start = 64.dp, end = 64.dp, top = 56.dp, bottom = 46.dp)
    ) { content() }
}

@Composable
private fun PfButton(text: String, kind: String = "", modifier: Modifier = Modifier, onClick: () -> Unit) {
    var foc by remember { mutableStateOf(false) }
    val bg = when {
        foc && kind == "danger" -> Color(0xFFFF6E6E)
        foc -> Color.White
        kind == "pri" -> PfAcc.copy(alpha = 0.25f)
        kind == "danger" -> Color(0x33FF6464)
        else -> Color(0x1AFFFFFF)
    }
    val fg = when {
        foc && kind == "danger" -> Color(0xFF2A0707)
        foc -> Color(0xFF111111)
        kind == "danger" -> Color(0xFFFFB3B3)
        else -> Color.White
    }
    Box(
        modifier.widthIn(min = 230.dp).height(80.dp).dlClickable(RoundedCornerShape(14.dp), Color.Transparent, 0.dp, 1f, { foc = it }, onClick)
            .background(bg).padding(horizontal = 36.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans) }
}

@Composable
private fun EditDialog(
    vm: MainViewModel, p: Profile?, all: List<Profile>,
    onDone: () -> Unit, onToast: (String) -> Unit, onDelete: (Profile) -> Unit, onPin: (Profile) -> Unit,
) {
    var name by remember { mutableStateOf(p?.name ?: "") }
    var av by remember { mutableStateOf(p?.av ?: (all.size % PROFILE_AVATAR_COUNT)) }
    val active by vm.activeProfile.collectAsState()
    val canDelete = p != null && p.id != "p1" && p.id != active.id
    val note = when {
        p?.id == "p1" -> "El perfil principal no se puede eliminar."
        p != null && p.id == active.id -> "Estás usando este perfil; cambia a otro para poder eliminarlo."
        else -> ""
    }
    var fieldFocused by remember { mutableStateOf(false) }

    PfDlgBox(1180) {
        Text(if (p == null) "Añadir perfil" else "Editar perfil", color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
        Row(Modifier.padding(top = 34.dp), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
            Box(Modifier.size(230.dp).clip(RoundedCornerShape(18.dp))) { ProfileAvatar(av, 230.dp) }
            Column(Modifier.weight(1f)) {
                Text("NOMBRE", color = PfDim, fontSize = 23.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, letterSpacing = 3.2.sp)
                Box(
                    Modifier.padding(top = 12.dp, bottom = 34.dp).fillMaxWidth().height(88.dp)
                        .clip(RoundedCornerShape(14.dp)).background(Color(0x4D000000))
                        .border(3.dp, if (fieldFocused) Color.White else Color(0x33FFFFFF), RoundedCornerShape(14.dp))
                        .padding(horizontal = 26.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = name, onValueChange = { if (it.length <= 14) name = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 34.sp, fontFamily = Sans),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { fieldFocused = it.isFocused },
                        decorationBox = { inner ->
                            if (name.isEmpty()) Text("Nombre del perfil", color = Color(0x59FFFFFF), fontSize = 34.sp, fontFamily = Sans)
                            inner()
                        },
                    )
                }
                Text("AVATAR", color = PfDim, fontSize = 23.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, letterSpacing = 3.2.sp)
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (row in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (i in row * 4 until row * 4 + 4) {
                            var foc by remember { mutableStateOf(false) }
                            Box(
                                Modifier.size(92.dp)
                                    .dlClickable(RoundedCornerShape(14.dp), Color.White, 4.dp, 1.12f, { foc = it }) { av = i }
                            ) {
                                ProfileAvatar(i, 92.dp)
                                if (i != av && !foc) Box(Modifier.fillMaxSize().background(Color(0x4D000000)))
                                if (i == av && !foc) Box(Modifier.fillMaxSize().border(4.dp, Color(0x8CFFFFFF), RoundedCornerShape(14.dp)))
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.End)) {
            PfButton("Guardar", "pri") {
                val n = name.replace(Regex("\\s+"), " ").trim()
                when {
                    n.isEmpty() -> onToast("Escribe un nombre para el perfil")
                    all.any { it.id != p?.id && it.name.equals(n, ignoreCase = true) } -> onToast("Ya existe un perfil con ese nombre")
                    else -> { if (p != null) vm.editProfile(p.id, n, av) else vm.addProfile(n, av); onDone() }
                }
            }
            PfButton("Cancelar") { onDone() }
            if (p != null) PfButton(if (!p.locked) "Poner PIN" else "Cambiar o quitar PIN") { onPin(p) }
            if (canDelete && p != null) PfButton("Eliminar perfil", "danger") { onDelete(p) }
        }
        Text(note, color = PfDim, fontSize = 23.sp, fontFamily = Sans, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().padding(top = 22.dp).height(28.dp))
    }
}

@Composable
private fun ConfirmDialog(p: Profile, onCancel: () -> Unit, onDelete: () -> Unit) {
    PfDlgBox(860) {
        Text("Eliminar perfil", color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
        Text(
            "¿Eliminar «${p.name}»? Se borrarán sus favoritos, su historial y sus preferencias.",
            color = Color(0xCCFFFFFF), fontSize = 29.sp, fontFamily = Sans, lineHeight = 43.sp, modifier = Modifier.padding(top = 34.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.End)) {
            PfButton("Eliminar", "danger") { onDelete() }
            PfButton("Cancelar", "pri") { onCancel() }
        }
    }
}


/** Teclado numérico para el PIN parental (se maneja con las flechas del mando). */
@Composable
private fun PinDialog(p: Profile, set: Boolean, verify: (String, (Boolean) -> Unit) -> Unit, onCancel: () -> Unit, onDone: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    fun press(d: String) {
        bad = false
        if (d == "<") { pin = pin.dropLast(1); return }
        if (pin.length >= 4) return
        pin += d
        if (pin.length == 4) {
            if (set) onDone(pin)
            else { val typed = pin; verify(typed) { ok -> if (ok) onDone(typed) else { bad = true; pin = "" } } }
        }
    }
    PfDlgBox(760) {
        Text(if (set) "PIN de ${p.name}" else "PIN de ${p.name}", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
        Text(
            if (bad) "PIN incorrecto, inténtalo de nuevo" else if (set) "Elige 4 dígitos para proteger este perfil" else "Escribe el PIN para entrar",
            color = if (bad) Color(0xFFFF9C9C) else PfDim, fontSize = 27.sp, fontFamily = Sans, modifier = Modifier.padding(top = 14.dp),
        )
        Row(Modifier.fillMaxWidth().padding(vertical = 30.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
            for (i in 0 until 4) Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(50)).background(if (i < pin.length) PfAcc else Color(0x33FFFFFF)),
            )
        }
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "<", "0", "OK")
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            for (r in 0 until 4) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (k in keys.subList(r * 3, r * 3 + 3)) {
                    var foc by remember { mutableStateOf(false) }
                    Box(
                        Modifier.size(width = 150.dp, height = 84.dp)
                            .then(if (k == "5") Modifier.focusRequester(first) else Modifier)
                            .dlClickable(RoundedCornerShape(14.dp), Color.Transparent, 0.dp, 1f, { foc = it }) {
                                if (k == "OK") { if (set) onDone("") else onCancel() } else press(k)
                            }
                            .background(if (foc) Color.White else Color(0x1AFFFFFF)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (k == "<") "⌫" else if (k == "OK") (if (set) "Quitar" else "Salir") else k, color = if (foc) Color(0xFF111111) else Color.White, fontSize = if (k.length > 1) 26.sp else 36.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 26.dp), horizontalArrangement = Arrangement.End) { PfButton("Cancelar") { onCancel() } }
    }
}
