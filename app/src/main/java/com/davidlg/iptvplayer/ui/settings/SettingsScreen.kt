package com.davidlg.iptvplayer.ui.settings

import android.media.MediaDrm
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.Screen
import com.davidlg.iptvplayer.data.Channel
import com.davidlg.iptvplayer.data.EpgStore
import com.davidlg.iptvplayer.data.Playlist
import com.davidlg.iptvplayer.ui.Sans
import com.davidlg.iptvplayer.ui.dlClickable
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.UUID

/** Dos pieles, como en settings-tv.css: OTT (dorado) y Clásico (azul). */
private class Pal(
    val acc: Color, val accTxt: Color, val onAcc: Color, val dim: Color, val bg: List<Color>, val left: Color,
    val card: Color, val catSel: Color, val rowFocus: Brush, val pickFocus: Color, val pickFocusText: Color,
)
private val PalOtt = Pal(
    Color(0xFFDFC48E), Color(0xFFE0C38A), Color(0xFF1B140A), Color(0xFF9AA3B8), listOf(Color(0xFF0E1426), Color(0xFF070A14)),
    Color(0x66000000), Color(0xFF111A30), Color(0xFF1C2033), Brush.horizontalGradient(listOf(Color(0xFF55504F), Color(0xFF2B2A31))),
    Color(0xFF3A3638), Color.White,
)
private val PalClassic = Pal(
    Color(0xFF56AAFF), Color(0xFF56AAFF), Color(0xFF04121F), Color(0xFF8DA2B8),
    listOf(Color(0xFF08182A), Color(0xFF040C16), Color(0xFF02060C)),
    Color(0x8C02080E), Color(0xFF0B1A2B), Color(0x0FFFFFFF),
    Brush.horizontalGradient(listOf(Color(0x5756AAFF), Color(0x1F56AAFF))), Color(0xFF56AAFF), Color(0xFF04121F),
)
private var P: Pal = PalOtt
private val Danger = Color(0xFFFF8A8A)
private const val VER = "3.2.162"

private val IcoAcc = listOf("M12 8m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M4 21c0-4 3.6-7 8-7s8 3 8 7")
private val IcoLists = listOf("M4 6h13", "M4 12h13", "M4 18h8", "M19 18m-1.5 0a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0")
private val IcoPlayer = listOf("M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M10 9l5 3-5 3z")
private val IcoLook = listOf("M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 3a9 9 0 0 1 0 18z")
private val IcoVod = listOf("M3 9h18v11H3z", "M3 9l2-4h4l-2 4", "M9 9l2-4h4l-2 4", "M15 9l2-4h3v4")
private val IcoSys = listOf("M3 12h4l3-8 4 16 3-8h4")

private enum class Sec(val label: String) { Listas("Listas"), Cuenta("Cuenta"), Reproductor("Reproductor"), Apariencia("Apariencia"), Vod("Catálogo VOD"), Sistema("Sistema") }
private enum class End { Chev, Check, On, Off }
private typealias Opts = List<Pair<String, String>>

private sealed class SR {
    class Hdr(val t: String) : SR()
    class Info(val t: String) : SR()
    class Item(
        val label: String, val value: String, val end: End = End.Chev,
        val primary: Boolean = false, val danger: Boolean = false, val plus: Boolean = false, val onClick: () -> Unit,
    ) : SR()
}

private sealed class Dlg {
    class Pick(val title: String, val desc: String, val labels: List<String>, val cur: Int, val onPick: (Int) -> Unit) : Dlg()
    class Txt(val title: String, val desc: String, val initial: String, val secret: Boolean, val onOk: (String) -> Unit) : Dlg()
    class Confirm(val title: String, val msg: String, val yes: String, val onYes: () -> Unit) : Dlg()
    object Diag : Dlg()
}

private data class Form(
    val id: String? = null, val name: String = "", val type: String = "mixed", val m3u: String = "", val epg: String = "",
    val shift: Int = 0, val xtServer: String = "", val xtUser: String = "", val xtPass: String = "", val xtOut: String = "m3u8",
)

private val OnOff: Opts = listOf("on" to "Activado", "off" to "Desactivado")
private val Quality: Opts = listOf("auto" to "Automática", "highest" to "Máxima disponible", "2160" to "4K · 2160p", "1080" to "FHD · 1080p", "720" to "HD · 720p", "480" to "SD · 480p")
private val Opacity: Opts = (0..100 step 10).map { it.toString() to (if (it == 0) "0% · Transparente" else if (it == 100) "100% · Opaca" else "$it%") }
private val Colors: Opts = listOf("white" to "Blanco perla", "platinum" to "Plata platino", "champagne" to "Dorado champán")
private val Types: Opts = listOf("tv" to "Solo TV en vivo", "vod" to "Solo contenido VOD", "mixed" to "TV en vivo + VOD")

@Composable
fun SettingsScreen(vm: MainViewModel, onClose: () -> Unit) {
    val pp by vm.playbackPrefs.collectAsState()
    val vs by vm.vodSettings.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val activeIds by vm.activeIds.collectAsState()
    val live by vm.live.collectAsState()
    val profile by vm.activeProfile.collectAsState()
    val sourceFilter by vm.sourceFilter.collectAsState()
    val panelOn by vm.panelConnected.collectAsState()
    val panelAcc by vm.panelAccount.collectAsState()
    val panelErr by vm.panelError.collectAsState()
    val panelBusy by vm.panelBusy.collectAsState()

    P = if (vm.isClassic) PalClassic else PalOtt
    var sec by remember { mutableStateOf(Sec.Listas) }
    var zoneRight by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf<Form?>(null) }
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var toast by remember { mutableStateOf("") }
    var testUrl by remember { mutableStateOf("") }
    var chSel by remember { mutableStateOf("all") }
    var lastRow by remember { mutableStateOf(0) }
    val catFr = remember { List(Sec.values().size) { FocusRequester() } }
    val rowFr = remember { HashMap<Int, FocusRequester>() }
    fun fr(i: Int) = rowFr.getOrPut(i) { FocusRequester() }
    fun say(t: String) { toast = t }
    LaunchedEffect(toast) { if (toast.isNotEmpty()) { delay(3800); toast = "" } }
    LaunchedEffect(Unit) { delay(60); runCatching { catFr[0].requestFocus() } }
    // Al abrir/cerrar el formulario de lista, el foco entra a su primera fila (si no, Compose lo manda al menú).
    var formSeen by remember { mutableStateOf(false) }
    LaunchedEffect(form != null) {
        if (!formSeen) { formSeen = true; return@LaunchedEffect }
        delay(100); zoneRight = true; lastRow = if (form != null) 1 else 0
        runCatching { fr(lastRow).requestFocus() }
    }
    LaunchedEffect(dlg == null) {
        if (dlg == null) { delay(60); runCatching { if (zoneRight) fr(lastRow).requestFocus() else catFr[sec.ordinal].requestFocus() } }
    }

    fun setPref(vod: Boolean, k: String, v: String) {
        val value: Any = if (k == "navOpacity" || k == "epgOpacity") v.toInt() else v
        if (vod) vm.putVodSetting(k, value) else vm.putPlaybackPref(k, value)
    }
    fun pick(label: String, desc: String, opts: Opts, cur: String, onPick: (String) -> Unit): SR.Item {
        val idx = opts.indexOfFirst { it.first == cur }.coerceAtLeast(0)
        return SR.Item(label, opts[idx].second) { dlg = Dlg.Pick(label, desc, opts.map { it.second }, idx) { i -> onPick(opts[i].first) } }
    }
    fun pref(vod: Boolean, key: String, label: String, desc: String, opts: Opts, def: String): SR.Item {
        val cur = (if (vod) vs else pp).str(key, def)
        val sw = opts.size == 2 && opts.map { it.first }.sorted() == listOf("off", "on")
        if (sw) return SR.Item(label, opts.first { it.first == cur }.second, if (cur == "on") End.On else End.Off) { setPref(vod, key, if (cur == "on") "off" else "on") }
        return pick(label, desc, opts, cur) { setPref(vod, key, it) }
    }
    fun txt(label: String, desc: String, value: String, secret: Boolean = false, onOk: (String) -> Unit): SR.Item =
        SR.Item(label, if (value.isEmpty()) "Sin definir" else if (secret) "•".repeat(minOf(value.length, 16)) else value) { dlg = Dlg.Txt(label, desc, value, secret, onOk) }

    // ---------------- filas por categoría ----------------
    val rows: List<SR> = run {
        val f = form
        if (f != null) {
            val shiftOpts: Opts = (-12..12).map { it.toString() to (if (it == 0) "Sin desfase" else if (it > 0) "+$it h" else "−${-it} h") }
            listOf(
                SR.Hdr("Datos de la lista"),
                txt("Nombre de la lista", "Cómo quieres verla en el reproductor", f.name) { form = f.copy(name = it) },
                pick("Tipo de contenido", "", Types, f.type) { form = f.copy(type = it) },
                SR.Hdr("Enlaces"),
                txt("URL de la lista M3U", "Dirección de tu lista .m3u / .m3u8", f.m3u) { form = f.copy(m3u = it) },
                txt("URL de la guía EPG (opcional)", "Puedes poner varias separadas por espacio; admite .xml y .xml.gz", f.epg) { form = f.copy(epg = it) },
                pick("Desfase horario de la guía", "Corrige la hora de la guía de esta lista", shiftOpts, f.shift.toString()) { form = f.copy(shift = it.toInt()) },
                SR.Hdr("Proveedor Xtream Codes (opcional)"),
                txt("Servidor", "Por ejemplo http://servidor:puerto", f.xtServer) { form = f.copy(xtServer = it) },
                txt("Usuario", "", f.xtUser) { form = f.copy(xtUser = it) },
                txt("Contraseña", "", f.xtPass, true) { form = f.copy(xtPass = it) },
                pick("Formato de los canales", "", listOf("m3u8" to "HLS (m3u8) · recomendado", "ts" to "MPEG-TS"), f.xtOut) { form = f.copy(xtOut = it) },
                SR.Item("Generar enlaces Xtream", "Rellena la lista M3U y la guía EPG con los datos de arriba") {
                    var s = f.xtServer.trim().trimEnd('/')
                    if (s.isNotEmpty()) {
                        if (!s.startsWith("http", true)) s = "http://$s"
                        val u = f.xtUser.trim(); val p = f.xtPass.trim()
                        form = f.copy(
                            m3u = "$s/get.php?username=$u&password=$p&type=m3u_plus&output=${f.xtOut}",
                            epg = "$s/xmltv.php?username=$u&password=$p",
                            name = f.name.ifBlank { "Xtream" },
                        )
                        say("Enlaces generados")
                    } else say("Escribe primero el servidor")
                },
                SR.Item(if (f.id == null) "Guardar lista" else "Guardar cambios", "Guarda la lista y vuelve a Mis listas", primary = true) {
                    if (f.m3u.isBlank()) say("Escribe la URL M3U o genera los enlaces Xtream") else {
                        val nm = f.name.ifBlank { "Lista ${playlists.size + 1}" }
                        if (f.id == null) vm.addPlaylist(Playlist(UUID.randomUUID().toString().take(8), nm, f.m3u.trim(), f.epg.trim(), f.type, f.shift))
                        else vm.updatePlaylist(Playlist(f.id, nm, f.m3u.trim(), f.epg.trim(), f.type, f.shift))
                        form = null; say("Lista guardada")
                    }
                },
            )
        } else when (sec) {
            Sec.Listas -> buildList<SR> {
                add(SR.Item("Añadir lista", "M3U, Xtream Codes o guía XMLTV", primary = true, plus = true) { form = Form() })
                add(pick("Mostrar contenido de", "Elige de qué lista se muestran canales y películas", listOf("all" to "Todas las listas activas") + (if (panelOn) listOf("panel" to "Panel DAVIDLG") else emptyList()) + playlists.map { it.id to it.name }, sourceFilter) { vm.setSourceFilter(it) })
                add(SR.Hdr("Mis listas · ${activeIds.size}/5 activas · ${playlists.size} guardadas"))
                if (playlists.isEmpty()) add(SR.Info("Todavía no hay listas guardadas. Pulsa «Añadir lista» para empezar."))
                playlists.forEach { p ->
                    val on = p.id in activeIds
                    val badge = when (p.contentType) { "vod" -> "Solo VOD"; "tv" -> "Solo TV en vivo"; else -> "TV en vivo + VOD" }
                    add(SR.Item(p.name, (if (on) "Incluida · " else "No incluida · ") + badge + " · " + (if (p.epgUrl.isNotBlank()) "EPG configurada" else "Sin EPG propia"), if (on) End.Check else End.Chev) {
                        dlg = Dlg.Pick(p.name, "", listOf(if (on) "Quitar de la combinación" else "Incluir en la combinación", "Editar lista", "Eliminar lista"), -1) { i ->
                            when (i) {
                                0 -> vm.toggleActive(p.id)
                                1 -> form = Form(p.id, p.name, p.contentType, p.m3uUrl, p.epgUrl, p.epgShift)
                                2 -> dlg = Dlg.Confirm("Eliminar lista", "¿Eliminar «${p.name}»? Se quitará de este televisor.", "Eliminar") { vm.removePlaylist(p.id) }
                            }
                        }
                    })
                }
                add(SR.Hdr("Guía EPG"))
                add(pref(false, "epgClock", "Formato de hora", "", listOf("auto" to "Automático (según el estilo)", "12" to "12 horas (a. m. / p. m.)", "24" to "24 horas"), "auto"))
                add(pref(false, "hideNoEpg", "Ocultar canales sin programación", "Solo muestra en la guía los canales que tienen EPG", OnOff, "off"))
                add(SR.Item("Actualizar guía ahora", "Vuelve a descargar listas y guía EPG") { vm.clearCacheAndReload(); say("Actualizando guía…") })
                add(SR.Hdr("Herramientas"))
                add(txt("Prueba rápida de señal", "Escribe la URL de un canal y ábrelo", testUrl) { u ->
                    testUrl = u
                    if (u.startsWith("http", true)) {
                        val c = Channel("test", 1, "Prueba de señal", "", "", "Prueba", "", u, emptyMap(), false, "test")
                        vm.play(c, listOf(c))
                    }
                })
                add(SR.Item("Abrir diagnóstico", "Revisa reproducción, almacenamiento, fuentes y guía EPG") { dlg = Dlg.Diag })
                add(SR.Item("Borrar fuentes guardadas", "Elimina todas las listas de este televisor", danger = true) {
                    dlg = Dlg.Confirm("Borrar fuentes guardadas", "Se eliminarán todas las listas y datos guardados en este televisor. Esta acción no se puede deshacer.", "Borrar todo") { vm.clearAllSources(); say("Fuentes borradas") }
                })
            }
            Sec.Cuenta -> buildList<SR> {
                add(SR.Hdr("Panel DAVIDLG"))
                add(SR.Info(if (panelOn) "Sesión iniciada como ${panelAcc.ifBlank { "tu cuenta" }}. El catálogo del panel se mezcla con tus listas." else "Sin cuenta conectada. Inicia sesión para usar el catálogo del panel y sincronizar tus perfiles."))
                if (panelErr.isNotBlank()) add(SR.Info(panelErr))
                if (panelBusy) add(SR.Info("Trabajando…"))
                if (!panelOn) add(SR.Item("Iniciar sesión o crear cuenta", "También puedes vincular este televisor con un código QR") { vm.screen = Screen.Login })
                add(txt("Dirección del panel", "URL del archivo app.php de tu panel", vm.prefs.panelBaseUrl()) { vm.prefs.setPanelBaseUrl(it) })
                if (panelOn) {
                    add(SR.Hdr("Gestión"))
                    add(txt("Canjear código de activación", "Introduce el código de tu paquete o renovación", "") { if (it.isNotBlank()) vm.redeemCode(it.trim().uppercase()) })
                    add(txt("Autorizar otro televisor", "Escribe el código que aparece en el televisor que quieres vincular", "") { if (it.isNotBlank()) vm.authorizeDeviceCode(it) })
                    add(SR.Item("Actualizar catálogo del panel", "Vuelve a descargar canales, películas y guía") { vm.reload(true); say("Actualizando catálogo…") })
                    add(SR.Item("Cerrar sesión", "Quita la cuenta de este dispositivo") {
                        dlg = Dlg.Confirm("Cerrar sesión", "Se cerrará la sesión del panel en este dispositivo. Tus listas locales se conservan.", "Cerrar sesión") { vm.disconnectPanel() }
                    })
                }
            }
            Sec.Reproductor -> {
                val chOpts: Opts = listOf("all" to "Todos los canales") + live.take(1500).map { it.id to (pad(it.number) + " " + it.name) }
                val cq = pp.json().optJSONObject("channelQuality")?.optString(chSel, "auto") ?: "auto"
                listOf(
                    SR.Hdr("Reproducción"),
                    pref(false, "engine", "Motor de reproducción", "Automático usa ExoPlayer y cambia a Shaka si un canal no abre", listOf("auto" to "Automático (ExoPlayer + Shaka)", "exo" to "Solo ExoPlayer", "shaka" to "Solo Shaka Player"), "auto"),
                    pref(false, "clock", "Reloj del reproductor", "Muestra la hora mientras ves un canal", OnOff, "on"),
                    pref(false, "audio", "Idioma de audio preferido", "Se usa cuando la señal ofrece varios idiomas", listOf("es" to "Español", "en" to "English", "auto" to "Automático"), "es"),
                    pref(false, "subs", "Mostrar subtítulos", "Activa las pistas de subtítulos si existen", listOf("off" to "Desactivados", "on" to "Activados"), "off"),
                    pref(true, "fastZap", "Cambio rápido de canal", "Precarga el servidor de los canales vecinos", OnOff, "on"),
                    SR.Hdr("Calidad de vídeo"),
                    pref(false, "quality", "Calidad general", "", Quality, "auto"),
                    pref(false, "fps", "Fotogramas por segundo (FPS)", "Solo tiene efecto si el canal ofrece varias versiones.", listOf("auto" to "Automático", "30" to "30 fps", "60" to "60 fps", "120" to "120 fps", "max" to "El máximo que ofrezca el canal"), "auto"),
                    SR.Hdr("Decodificador y vídeo (motor)"),
                    pref(false, "decoder", "Decodificador", "Hardware usa el chip del dispositivo. Hardware+ añade decodificadores extra si existen. Software usa la CPU (más compatible, más consumo). Se aplica al abrir un canal.", listOf("hw" to "Hardware (HW)", "hwplus" to "Hardware+ (con extensiones)", "sw" to "Software"), "hw"),
                    pref(false, "matchFps", "Igualar velocidad de fotogramas", "Cambia la frecuencia de la pantalla a los FPS del vídeo (24/25/30/50/60 Hz) para evitar tirones. Depende de que la TV lo permita.", OnOff, "on"),
                    pref(false, "sharp", "Nitidez de imagen (GPU)", "Realza bordes y detalle con un shader en la GPU. No es IA: mejora el escalado de 720p/1080p. En TVs lentas puede restar fluidez.", listOf("off" to "Apagado", "low" to "Suave", "mid" to "Media", "high" to "Fuerte"), "off"),
                    SR.Hdr("Sonido"),
                    pref(false, "atmos", "Dolby Atmos / Audio espacial", "Automático usa Atmos (E-AC3 JOC) si el equipo lo admite; Desactivado prefiere AC3/E-AC3 5.1 o AAC.", listOf("auto" to "Automático", "off" to "Desactivado"), "auto"),
                    pref(false, "passthrough", "Salida Passthrough (HDMI eARC)", "Envía el audio sin decodificar (Dolby/DTS) a la barra de sonido o receptor. Se aplica al abrir un canal.", OnOff, "off"),
                    SR.Hdr("Red y caché"),
                    pick("Tamaño del búfer", "Milisegundos de precarga: más alto = menos cortes en redes inestables, pero zapping algo más lento.", listOf(1000, 2000, 3000, 5000, 8000, 12000, 20000).map { it.toString() to "$it ms" }, pp.int("bufferMs", 3000).toString()) { vm.putPlaybackPref("bufferMs", it.toInt()) },
                    txt("User-Agent", "Déjalo vacío para usar el de la lista", pp.str("ua", "")) { vm.putPlaybackPref("ua", it.trim()) },
                    pick("Canal para ajuste individual", "Elige un canal para darle su propia calidad", chOpts, chSel) { chSel = it },
                    pick("Calidad de ese canal", "", listOf("auto" to "Usar calidad general") + Quality.drop(1), cq) { q ->
                        if (chSel != "all") {
                            val o = pp.json().optJSONObject("channelQuality") ?: JSONObject()
                            o.put(chSel, q); vm.putPlaybackPref("channelQuality", o)
                        }
                    },
                )
            }
            Sec.Apariencia -> listOf(
                SR.Hdr("Barra lateral del reproductor"),
                pref(false, "navOpacity", "Opacidad del fondo", "", Opacity, "100"),
                pref(false, "navTextColor", "Color de las letras", "", Colors, "white"),
                SR.Hdr("Barra de guía (EPG)"),
                pref(false, "epgOpacity", "Opacidad del fondo", "", Opacity, "100"),
                pref(false, "epgTextColor", "Color de las letras", "", Colors, "white"),
                SR.Hdr("Estilo de la aplicación"),
                pref(true, "style", "Estilo visual", "", listOf("ott" to "OTT (nuevo)", "classic" to "Clásico"), "ott"),
                pref(true, "theme", "Tema de color (OTT)", "", listOf("champan" to "Medianoche y champán", "violeta" to "Violeta nocturno", "esmeralda" to "Esmeralda", "burdeos" to "Burdeos y oro rosa", "grafito" to "Grafito y plata"), "champan"),
                pref(true, "bannerArt", "Imagen del banner (TV en vivo)", "", listOf("right" to "Completa, a la derecha", "full" to "Pantalla completa"), "right"),
                pref(true, "bannerFade", "Degradado del banner (TV en vivo)", "", listOf("rtl" to "Invertido: imagen a la izquierda, color de derecha a izquierda", "ltr" to "Clásico: imagen a la derecha, color de izquierda a derecha", "ltr2" to "Clásico 2: imagen a la derecha, color de derecha a izquierda", "rtl2" to "Invertido 2: imagen a la izquierda, color de izquierda a derecha"), "rtl"),
                pref(true, "preview", "Vista previa automática (inicio y TV en vivo)", "Reproduce en miniatura el canal destacado o enfocado", OnOff, "on"),
                pref(false, "previewSound", "Sonido en la vista previa", "", OnOff, "off"),
                pref(true, "titles", "Títulos de los pósters (VOD)", "", listOf("focus" to "Solo al enfocar (estilo Netflix)", "always" to "Siempre visibles"), "focus"),
            )
            Sec.Vod -> listOf(
                SR.Hdr("Catálogo"),
                pref(true, "landing", "Pantalla inicial", "", listOf("hero" to "Portada y filas de contenido", "catalog" to "Ir directamente al catálogo"), "hero"),
                pref(true, "kind", "Mostrar contenido", "", listOf("all" to "Películas, series y animes", "movies" to "Solo películas", "series" to "Solo series", "anime" to "Solo animes"), "all"),
                pref(true, "sort", "Orden del catálogo", "", listOf("source" to "Orden de la lista", "az" to "Nombre: A–Z", "recent" to "Añadidos recientemente", "year" to "Año: más nuevo primero"), "source"),
                SR.Hdr("Datos de películas (TMDB)"),
                txt("API key de TMDB", "Para carátulas, sinopsis y reparto", vs.str("tmdbKey", ""), true) { vm.putVodSetting("tmdbKey", it.trim()) },
            )
            Sec.Sistema -> listOf(
                SR.Hdr("Perfil"),
                SR.Item("Cambiar de perfil", "Ahora: ${profile.name}") { vm.showProfileSwitcher() },
                SR.Hdr("Control parental"),
                SR.Item("Perfiles y PIN", if (profile.locked) "Este perfil tiene PIN · administra perfiles para cambiarlo" else "Pon un PIN de 4 dígitos desde «Administrar perfiles»") { vm.showProfileSwitcher() },
                SR.Hdr("Sistema"),
                SR.Item("Diagnóstico del sistema", "Reproducción, almacenamiento, fuentes y capacidades de la TV") { dlg = Dlg.Diag },
                SR.Item("Cerrar ajustes", "Volver al inicio") { onClose() },
                SR.Hdr("Acerca de"),
                SR.Info("DavidLG IPTV Player · versión $VER"),
            )
        }
    }

    BackHandler {
        when {
            dlg != null -> dlg = null
            form != null -> { form = null; zoneRight = true }
            zoneRight -> { zoneRight = false; runCatching { catFr[sec.ordinal].requestFocus() } }
            else -> onClose()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxSize().background(Brush.verticalGradient(P.bg)).focusProperties { canFocus = dlg == null },
        ) {
            // ---- Menú izquierdo ----
            Column(Modifier.width(540.dp).fillMaxHeight().background(P.left).padding(start = 52.dp, end = 34.dp, top = 56.dp)) {
                Text("Ajustes", color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, modifier = Modifier.padding(start = 20.dp))
                Text("DavidLG IPTV Player · v$VER", color = P.dim, fontSize = 20.sp, fontFamily = Sans, letterSpacing = 1.sp, modifier = Modifier.padding(start = 20.dp, bottom = 38.dp))
                Sec.values().forEach { s ->
                    val sel = s == sec
                    var foc by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        Modifier.fillMaxWidth().height(94.dp).padding(bottom = 8.dp)
                            .focusRequester(catFr[s.ordinal])
                            .onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown && (e.key == Key.DirectionRight || e.key == Key.DirectionCenter || e.key == Key.Enter)) {
                                    runCatching { fr(0).requestFocus() }.onFailure { runCatching { fr(1).requestFocus() } }; zoneRight = true; true
                                } else false
                            }
                            .dlClickable(shape, Color.Transparent, 0.dp, 1f, { f -> foc = f; if (f && dlg == null) { if (s != sec) form = null; sec = s; zoneRight = false } }) { zoneRight = true; runCatching { fr(0).requestFocus() } }
                            .background(if (foc) P.acc else if (sel) P.catSel else Color.Transparent),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (sel && !foc) Box(Modifier.width(5.dp).height(50.dp).background(P.acc, RoundedCornerShape(3.dp)))
                        Row(Modifier.padding(start = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                        com.davidlg.iptvplayer.ui.ott.SvgIcon(
                            when (s) { Sec.Listas -> IcoLists; Sec.Cuenta -> IcoAcc; Sec.Reproductor -> IcoPlayer; Sec.Apariencia -> IcoLook; Sec.Vod -> IcoVod; Sec.Sistema -> IcoSys },
                            42.dp, if (foc) P.onAcc else if (sel) P.accTxt else Color(0xFFC3C9D6), 1.9f,
                        )
                        Text(s.label, color = if (foc) P.onAcc else if (sel) P.accTxt else Color(0xFFC3C9D6), fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
                        }
                    }
                }
            }
            // ---- Contenido ----
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 78.dp, end = 70.dp, top = 56.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(if (form != null) "Añadir o editar lista" else sec.label, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
                    if (form != null) Text("Listas › Lista", color = P.dim, fontSize = 22.sp, fontFamily = Sans, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
                }
                Box(Modifier.padding(top = 22.dp).fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
                LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
                    itemsIndexed(rows) { i, r ->
                        when (r) {
                            is SR.Hdr -> Text(r.t.uppercase(), color = P.accTxt, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, letterSpacing = 4.sp, modifier = Modifier.padding(start = 30.dp, top = 34.dp, bottom = 10.dp))
                            is SR.Info -> Text(r.t, color = P.dim, fontSize = 22.sp, fontFamily = Sans, modifier = Modifier.padding(start = 30.dp, top = 10.dp, bottom = 10.dp))
                            is SR.Item -> SRow(r, Modifier.focusRequester(fr(i)).onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) {
                                    if (form != null) form = null
                                    zoneRight = false; runCatching { catFr[sec.ordinal].requestFocus() }; true
                                } else false
                            }) { zoneRight = true; lastRow = i }
                        }
                    }
                    item { Box(Modifier.height(80.dp)) }
                }
            }
        }

        when (val d = dlg) {
            is Dlg.Pick -> PickDialog(d) { dlg = null }
            is Dlg.Txt -> TxtDialog(d) { dlg = null }
            is Dlg.Confirm -> ConfirmDialog(d) { dlg = null }
            Dlg.Diag -> DiagDialog(vm) { dlg = null }
            null -> {}
        }
        if (toast.isNotEmpty()) Text(
            toast, color = Color.White, fontSize = 24.sp, fontFamily = Sans, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).clip(RoundedCornerShape(50)).background(Color(0xF0182038)).border(1.dp, Color(0x40E0C38A), RoundedCornerShape(50)).padding(horizontal = 36.dp, vertical = 14.dp),
        )
    }
}

private fun pad(n: Int) = n.toString().padStart(3, '0')

@Composable
private fun SRow(r: SR.Item, modifier: Modifier, onFocus: () -> Unit) {
    var foc by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(
            modifier.fillMaxWidth().padding(vertical = 2.dp)
                .dlClickable(shape, P.acc, 3.dp, 1f, { foc = it; if (it) onFocus() }, r.onClick)
                .background(if (foc) P.rowFocus else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (r.plus) Text("+", color = P.accTxt, fontSize = 44.sp, fontWeight = FontWeight.Light, fontFamily = Sans, modifier = Modifier.width(72.dp))
            Column(Modifier.weight(1f)) {
                Text(r.label, color = if (r.danger) Danger else if (r.primary) P.accTxt else Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.value.isNotEmpty()) Text(r.value, color = Color(0xFFA6AEC2), fontSize = 22.sp, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            when (r.end) {
                End.Chev -> Text("›", color = if (foc) P.accTxt else P.dim, fontSize = 40.sp, fontFamily = Sans, modifier = Modifier.padding(start = 16.dp))
                End.Check -> Text("✓", color = P.accTxt, fontSize = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, modifier = Modifier.padding(start = 16.dp))
                End.On, End.Off -> {
                    val on = r.end == End.On
                    Box(Modifier.width(84.dp).height(46.dp).clip(RoundedCornerShape(50)).background(if (on) P.acc else Color(0xFF3A3F52)).padding(5.dp)) {
                        Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(36.dp).clip(RoundedCornerShape(50)).background(if (on) P.onAcc else Color(0xFFB4BBCB)))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
    }
}

// ---------------- Diálogos ----------------
@Composable
private fun DlgBox(width: Int, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(width.dp).clip(RoundedCornerShape(24.dp)).background(P.card).border(1.dp, P.acc.copy(alpha = 0.2f), RoundedCornerShape(24.dp)).padding(36.dp)

        ) { content() }
    }
}

@Composable
private fun PickDialog(d: Dlg.Pick, close: () -> Unit) {
    val fr = remember { FocusRequester() }
    val st = androidx.compose.foundation.lazy.rememberLazyListState(maxOf(0, d.cur - 3))
    LaunchedEffect(Unit) { delay(80); runCatching { fr.requestFocus() } }
    DlgBox(1100) {
        Text(d.title, color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (d.desc.isNotEmpty()) Text(d.desc, color = P.dim, fontSize = 22.sp, fontFamily = Sans, modifier = Modifier.padding(top = 6.dp))
        LazyColumn(Modifier.padding(top = 18.dp).height(72.dp * minOf(d.labels.size, 7)), state = st) {
            itemsIndexed(d.labels) { i, l ->
                var foc by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.fillMaxWidth().height(68.dp).padding(vertical = 2.dp).then(if (i == maxOf(0, d.cur)) Modifier.focusRequester(fr) else Modifier)
                        .dlClickable(shape, P.acc, 3.dp, 1f, { foc = it }) { close(); d.onPick(i) }
                        .background(if (foc) P.pickFocus else Color(0x0DFFFFFF)).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(26.dp).border(3.dp, if (i == d.cur) P.acc else Color(0xFF6B7287), RoundedCornerShape(50)).padding(5.dp)) {
                        if (i == d.cur) Box(Modifier.fillMaxSize().background(P.acc, RoundedCornerShape(50)))
                    }
                    Text(l, Modifier.padding(start = 20.dp), color = if (foc) P.pickFocusText else Color.White, fontSize = 26.sp, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (d.labels.size > 7) Text("${maxOf(0, d.cur) + 1} / ${d.labels.size}", color = P.dim, fontSize = 18.sp, fontFamily = Sans, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun TxtDialog(d: Dlg.Txt, close: () -> Unit) {
    var v by remember { mutableStateOf(d.initial) }
    val kb = LocalSoftwareKeyboardController.current
    val fieldFr = remember { FocusRequester() }
    var ff by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(80); runCatching { fieldFr.requestFocus() } }
    DlgBox(1100) {
        Text(d.title, color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
        Text(d.desc.ifEmpty { "Pulsa OK sobre el campo para escribir" }, color = P.dim, fontSize = 22.sp, fontFamily = Sans, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
        Box(
            Modifier.fillMaxWidth().height(68.dp).background(Color(0x14FFFFFF), RoundedCornerShape(12.dp))
                .border(if (ff) 3.dp else 1.dp, if (ff) P.acc else Color(0x33FFFFFF), RoundedCornerShape(12.dp)).padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                v, { v = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 28.sp, fontFamily = Sans), cursorBrush = SolidColor(P.acc),
                visualTransformation = if (d.secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions.Default,
                modifier = Modifier.fillMaxWidth().focusRequester(fieldFr).onFocusChanged { ff = it.isFocused }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && (e.key == Key.DirectionCenter || e.key == Key.Enter)) { kb?.show(); false } else false
                    },
            )
        }
        Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DBtn("Aceptar", true) { close(); d.onOk(v.trim()) }
            DBtn("Cancelar", false) { close() }
        }
    }
}

@Composable
private fun ConfirmDialog(d: Dlg.Confirm, close: () -> Unit) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { fr.requestFocus() } }
    DlgBox(900) {
        Text(d.title, color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Sans)
        Text(d.msg, color = P.dim, fontSize = 24.sp, fontFamily = Sans, modifier = Modifier.padding(top = 10.dp, bottom = 26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DBtn(d.yes, false, danger = true) { close(); d.onYes() }
            DBtn("Cancelar", true, Modifier.focusRequester(fr)) { close() }
        }
    }
}

@Composable
private fun DBtn(t: String, primary: Boolean, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        t, color = if (primary) P.onAcc else if (danger) Danger else Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Sans,
        modifier = modifier.dlClickable(shape, Color.White, 3.dp, 1.04f, null, onClick).background(if (primary) P.acc else Color(0x1FFFFFFF)).padding(horizontal = 36.dp, vertical = 16.dp),
    )
}

@Composable
private fun DiagDialog(vm: MainViewModel, close: () -> Unit) {
    val live by vm.live.collectAsState(); val v by vm.vod.collectAsState(); val st by vm.status.collectAsState(); val er by vm.errors.collectAsState()
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { fr.requestFocus() } }
    fun drm(u: java.util.UUID) = try { MediaDrm.isCryptoSchemeSupported(u) } catch (_: Throwable) { false }
    val wv = try { android.webkit.WebView.getCurrentWebViewPackage()?.versionName ?: "?" } catch (_: Throwable) { "?" }
    val lines = listOf(
        "Versión" to VER,
        "Dispositivo" to "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}",
        "Canales en vivo" to live.size.toString(),
        "Películas y series" to v.size.toString(),
        "Estado" to st.ifBlank { "Listo" },
        "Widevine" to if (drm(androidx.media3.common.C.WIDEVINE_UUID)) "Sí" else "No",
        "ClearKey" to if (drm(androidx.media3.common.C.CLEARKEY_UUID)) "Sí" else "No",
        "WebView (Shaka)" to wv,
        "Perfil" to vm.activeProfile.value.name,
    )
    DlgBox(1200) {
        Text("Diagnóstico del sistema", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Sans, modifier = Modifier.padding(bottom = 14.dp))
        lines.forEach { (k, x) ->
            Row(Modifier.padding(vertical = 5.dp)) {
                Text(k, Modifier.width(320.dp), color = P.dim, fontSize = 24.sp, fontFamily = Sans)
                Text(x, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        er.take(4).forEach { Text("• $it", color = Danger, fontSize = 20.sp, fontFamily = Sans, modifier = Modifier.padding(top = 4.dp), maxLines = 2) }
        Row(Modifier.padding(top = 22.dp)) { DBtn("Cerrar", true, Modifier.focusRequester(fr)) { close() } }
    }
}
