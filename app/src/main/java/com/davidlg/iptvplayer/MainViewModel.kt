package com.davidlg.iptvplayer

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.davidlg.iptvplayer.data.AppPrefs
import com.davidlg.iptvplayer.data.Channel
import com.davidlg.iptvplayer.data.EpgStore
import com.davidlg.iptvplayer.data.IptvRepository
import com.davidlg.iptvplayer.data.JsonKv
import com.davidlg.iptvplayer.data.PanelApi
import com.davidlg.iptvplayer.data.Playlist
import com.davidlg.iptvplayer.data.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pantallas de nivel superior. Main = OttShell o ClassicShell según el estilo del perfil. */
enum class Screen { Login, AuthChecking, Profiles, Main, Settings, Player }

/** Pestañas de la barra superior del estilo OTT (igual que .ottTab de la versión web). */
enum class OttTab { Start, Movie, Series, Anime, Live, Epg, Fav }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = AppPrefs(app)
    private val repo = IptvRepository(app)
    private val panelApi = PanelApi(app)

    // ---------------- Navegación ----------------
    var screen by mutableStateOf(
        if (prefs.panelToken().isNotBlank()) Screen.AuthChecking else if (prefs.panelSkipped()) Screen.Profiles else Screen.Login
    )
    /** "launch" = al abrir la app (Atrás sale); "switch" = cambio de perfil desde dentro (Atrás vuelve). */
    var profileMode by mutableStateOf("launch")
    var ottTab by mutableStateOf(OttTab.Start)
    var returnTo: Screen = Screen.Main

    // ---------------- Perfiles ----------------
    val profiles = MutableStateFlow(prefs.profiles())
    val activeProfile = MutableStateFlow(profiles.value.first { it.id == prefs.activeProfileId })

    fun showProfileSwitcher() { profileMode = "switch"; screen = Screen.Profiles }

    fun selectProfile(id: String) {
        prefs.setActiveProfile(id)
        syncProfileToPanel(id)
        activeProfile.value = profiles.value.first { it.id == id }
        refreshProfileState()
        ottTab = OttTab.Start
        screen = Screen.Main
    }

    fun addProfile(name: String, av: Int): Boolean {
        if (profiles.value.size >= AppPrefs.MAX_PROFILES) return false
        val id = "p" + (System.currentTimeMillis() % 100000000L)
        profiles.value = profiles.value + Profile(id, name.ifBlank { "Perfil" }, av)
        prefs.saveProfiles(profiles.value, prefs.activeProfileId)
        syncProfileToPanel(id)
        return true
    }

    fun editProfile(id: String, name: String, av: Int) {
        profiles.value = profiles.value.map { if (it.id == id) it.copy(name = name.ifBlank { it.name }, av = av) else it }
        prefs.saveProfiles(profiles.value, prefs.activeProfileId)
        if (activeProfile.value.id == id) activeProfile.value = profiles.value.first { it.id == id }
        syncProfileToPanel(id)
    }

    private fun updateProfile(id: String, f: (Profile) -> Profile) {
        profiles.value = profiles.value.map { if (it.id == id) f(it) else it }
        prefs.saveProfiles(profiles.value, prefs.activeProfileId)
        if (activeProfile.value.id == id) activeProfile.value = profiles.value.first { it.id == id }
    }

    /** Comprueba el PIN: en el servidor si el perfil lo tiene en el panel, o localmente. */
    fun verifyPin(p: Profile, pin: String, cb: (Boolean) -> Unit) {
        if (p.hasPin && panelConnected.value) {
            viewModelScope.launch {
                val ok = try { withContext(Dispatchers.IO) { panelApi.verifyProfilePin(prefs.panelBaseUrl(), prefs.panelToken(), p.id, pin) } } catch (_: Exception) { false }
                cb(ok)
            }
        } else cb(pin == p.pin)
    }

    /** Pone, cambia (new no vacío) o quita (new vacío) el PIN. cb recibe "" si fue bien o el error. */
    fun changePin(p: Profile, old: String, new: String, cb: (String) -> Unit) {
        viewModelScope.launch {
            try {
                if (panelConnected.value) {
                    withContext(Dispatchers.IO) {
                        val b = prefs.panelBaseUrl(); val t = prefs.panelToken()
                        panelApi.saveRemoteProfile(b, t, p.id, p.name, p.av)
                        if (new.isEmpty()) { if (p.hasPin) panelApi.removeProfilePin(b, t, p.id, old) }
                        else panelApi.setProfilePin(b, t, p.id, new)
                    }
                    updateProfile(p.id) { it.copy(hasPin = new.isNotEmpty(), pin = "") }
                } else updateProfile(p.id) { it.copy(pin = new) }
                cb("")
            } catch (e: Exception) { cb(e.message ?: "No se pudo guardar el PIN") }
        }
    }

    /** No se puede eliminar el último perfil. */
    fun deleteProfile(id: String): Boolean {
        if (profiles.value.size <= 1) return false
        prefs.purgeProfile(id)
        val left = profiles.value.filter { it.id != id }
        profiles.value = left
        val act = if (prefs.activeProfileId == id) left[0].id else prefs.activeProfileId
        prefs.saveProfiles(left, act)
        activeProfile.value = left.first { it.id == act }
        refreshProfileState()
        if (panelConnected.value) viewModelScope.launch { withContext(Dispatchers.IO) { runCatching { panelApi.deleteRemoteProfile(prefs.panelBaseUrl(), prefs.panelToken(), id) } } }
        return true
    }

    // ---------------- Ajustes por perfil (mismas claves que la web) ----------------
    /** davidlgVodSettings: style ("ott"|"classic"), theme, fastZap ("on"|"off"), titles, tmdbKey, sort... */
    val vodSettings = MutableStateFlow(prefs.getKv("davidlgVodSettings"))
    /** playbackPrefs: clock, audio, subs, quality, fps, channelQuality. */
    val playbackPrefs = MutableStateFlow(prefs.getKv("playbackPrefs"))
    val recents = MutableStateFlow(prefs.recents())

    val isClassic: Boolean get() = vodSettings.value.str("style", "ott") == "classic"

    fun putVodSetting(k: String, v: Any?) {
        val n = vodSettings.value.with(k, v)
        prefs.putKv("davidlgVodSettings", n); vodSettings.value = n; syncFmt(); syncProfileToPanel(prefs.activeProfileId)
    }

    fun putPlaybackPref(k: String, v: Any?) {
        val n = playbackPrefs.value.with(k, v)
        prefs.putKv("playbackPrefs", n); playbackPrefs.value = n; syncFmt(); syncProfileToPanel(prefs.activeProfileId)
    }

    private fun syncFmt() {
        com.davidlg.iptvplayer.data.Fmt.mode = playbackPrefs.value.str("epgClock", "auto")
        com.davidlg.iptvplayer.data.Fmt.classic = isClassic
    }

    private fun refreshProfileState() {
        vodSettings.value = prefs.getKv("davidlgVodSettings")
        playbackPrefs.value = prefs.getKv("playbackPrefs")
        recents.value = prefs.recents()
        syncFmt()
    }

    // ---------------- Listas y canales ----------------
    val playlists = MutableStateFlow(prefs.playlists())
    val activeIds = MutableStateFlow(prefs.activeIds().ifEmpty { prefs.playlists().take(1).map { it.id } })
    /** "all" o el id de una lista (filtro de fuente del inicio). */
    val sourceFilter = MutableStateFlow(prefs.sourceFilter())

    /** Todos los canales en vivo / VOD de las listas activas (sin filtro de fuente). */
    val allLive = MutableStateFlow<List<Channel>>(emptyList())
    val allVod = MutableStateFlow<List<Channel>>(emptyList())
    /** Con el filtro de fuente aplicado. Los números de canal se recalculan sobre esta lista. */
    val live = MutableStateFlow<List<Channel>>(emptyList())
    val vod = MutableStateFlow<List<Channel>>(emptyList())

    val status = MutableStateFlow("")
    val errors = MutableStateFlow<List<String>>(emptyList())
    val epgVersion: StateFlow<Int> = EpgStore.version

    private var byId: Map<String, Channel> = emptyMap()
    private val tvgByPlaylist = HashMap<String, String>()


    fun reload(force: Boolean) {
        viewModelScope.launch {
            val all = playlists.value
            val act = activeIds.value.filter { id -> all.any { it.id == id } }.ifEmpty { all.take(1).map { it.id } }
            val pls = all.filter { it.id in act }
            status.value = "Cargando listas…"
            val errs = ArrayList<String>()
            val liveAcc = ArrayList<Channel>()
            val vodAcc = ArrayList<Channel>()
            var panelEpg: List<Pair<String, String>> = emptyList()
            for (pl in pls) {
                try {
                    val r = withContext(Dispatchers.IO) { repo.loadPlaylist(pl, force) }
                    tvgByPlaylist[pl.id] = r.urlTvg
                    for (c0 in r.channels) {
                        val c = c0.copy(sourceName = pl.name)
                        if (c.isVod) vodAcc.add(c) else liveAcc.add(c)
                    }
                } catch (e: Exception) {
                    errs.add("${pl.name}: ${e.message ?: e.javaClass.simpleName}")
                }
            }
            // Catálogo del panel (canales, VOD y EPG administrados desde el panel).
            val token = prefs.panelToken()
            if (token.isNotBlank()) {
                try {
                    val remote = withContext(Dispatchers.IO) { panelApi.content(prefs.panelBaseUrl(), token) }
                    liveAcc.addAll(remote.channels); vodAcc.addAll(remote.vod); panelEpg = remote.epgUrls
                    panelError.value = ""
                } catch (e: Exception) {
                    val f = e as? PanelApi.PanelApiException
                    stopPanelPlaybackIfNeeded()
                    when (f?.code) {
                        "full_block", "device_blocked", "auth", "account_suspended" -> {
                            current = null; prefs.clearPanelSession(); panelConnected.value = false; panelAccount.value = ""
                            screen = Screen.Login
                            panelError.value = f.message ?: "La cuenta o este dispositivo ya no están autorizados."
                        }
                        "cloud_block", "expired" -> panelError.value = f.message ?: "El catálogo del panel no está disponible para esta cuenta."
                    }
                    errs.add("Panel DAVIDLG: ${e.message ?: e.javaClass.simpleName}")
                }
            }
            allLive.value = liveAcc
            allVod.value = vodAcc
            errors.value = errs
            applyFilter()
            status.value = ""
            loadEpg(force, pls, panelEpg)
        }
    }

    private fun applyFilter() {
        val f = sourceFilter.value
        val l = if (f == "all") allLive.value else allLive.value.filter { it.sourceId == f }
        val v = if (f == "all") allVod.value else allVod.value.filter { it.sourceId == f }
        live.value = l.mapIndexed { i, c -> c.copy(number = i + 1) }
        vod.value = v.mapIndexed { i, c -> c.copy(number = i + 1) }
        byId = (live.value + vod.value).associateBy { it.id }
    }

    fun setSourceFilter(id: String) {
        sourceFilter.value = id; prefs.saveSourceFilter(id); applyFilter()
    }

    fun cycleSource() {
        val opts = listOf("all") + activeIds.value + (if (panelConnected.value) listOf("panel") else emptyList())
        val i = opts.indexOf(sourceFilter.value).coerceAtLeast(0)
        setSourceFilter(opts[(i + 1) % opts.size])
    }

    private fun loadEpg(force: Boolean, pls: List<Playlist>, panelUrls: List<Pair<String, String>> = emptyList()) {
        viewModelScope.launch {
            val urls = pls.mapNotNull { pl ->
                val u = pl.epgUrl.ifBlank { tvgByPlaylist[pl.id] ?: "" }
                if (u.isBlank()) null else Triple(pl.id, u, pl.epgShift)
            } + panelUrls.map { Triple(it.first, it.second, 0) }
            if (urls.isEmpty()) return@launch
            withContext(Dispatchers.IO) { repo.loadEpg(urls, force) }
        }
    }

    fun addPlaylist(p: Playlist) {
        playlists.value = playlists.value + p
        prefs.savePlaylists(playlists.value)
        if (activeIds.value.size < AppPrefs.MAX_PROFILES) { activeIds.value = activeIds.value + p.id; prefs.saveActiveIds(activeIds.value) }
        reload(true)
    }

    fun updatePlaylist(p: Playlist) {
        playlists.value = playlists.value.map { if (it.id == p.id) p else it }
        prefs.savePlaylists(playlists.value)
        reload(true)
    }

    fun removePlaylist(id: String) {
        playlists.value = playlists.value.filter { it.id != id }
        activeIds.value = activeIds.value.filter { it != id }
        prefs.savePlaylists(playlists.value); prefs.saveActiveIds(activeIds.value)
        if (sourceFilter.value == id) setSourceFilter("all")
        reload(false)
    }

    /** Activa/desactiva una lista (máximo 5 activas, como en la web). */
    fun toggleActive(id: String) {
        val cur = activeIds.value
        activeIds.value = if (id in cur) cur.filter { it != id } else (cur + id).take(5)
        prefs.saveActiveIds(activeIds.value)
        reload(false)
    }

    fun clearAllSources() {
        prefs.clearAllSources(); repo.clearCache()
        playlists.value = emptyList(); activeIds.value = emptyList(); sourceFilter.value = "all"
        reload(false)
    }

    fun clearCacheAndReload() { repo.clearCache(); reload(true) }

    // ---------------- Recientes ----------------
    fun markWatched(c: Channel) {
        if (c.isVod) return
        val l = recents.value.toMutableList()
        l.remove(c.id); l.add(0, c.id)
        recents.value = l.take(30); prefs.saveRecents(recents.value)
    }

    fun recentChannels(): List<Channel> = recents.value.mapNotNull { byId[it] }.filter { !it.isVod }
    fun channelById(id: String): Channel? = byId[id]

    // ---------------- Reproducción ----------------
    var current by mutableStateOf<Channel?>(null)
    var queue: List<Channel> = emptyList()
    /** Posición inicial (ms) para reanudar VOD; la consume el reproductor. */
    var startPositionMs: Long = 0L

    fun play(c: Channel, from: List<Channel>, startMs: Long = 0L) {
        if (screen != Screen.Player) returnTo = screen
        current = c; queue = from; startPositionMs = startMs
        screen = Screen.Player
    }

    fun zap(delta: Int) {
        val q = queue; val c = current ?: return
        if (q.isEmpty()) return
        val i = q.indexOfFirst { it.id == c.id }.let { if (it < 0) 0 else it }
        current = q[((i + delta) % q.size + q.size) % q.size]
    }

    fun closePlayer() { screen = returnTo }

    /** El reproductor registra aquí su manejo de teclas del mando (CH+/−, números, flechas). */
    var keyHook: ((android.view.KeyEvent) -> Boolean)? = null

    // ---------------- Progreso VOD (davidlgVodProgress) ----------------
    fun vodProgress(id: String): Long = try { prefs.getKv("davidlgVodProgress").json().optLong(id, 0L) } catch (_: Exception) { 0L }
    fun saveVodProgress(id: String, posMs: Long, durMs: Long) {
        val o = prefs.getKv("davidlgVodProgress").json()
        if (durMs > 0 && posMs > durMs * 0.95) o.remove(id) else o.put(id, posMs)
        prefs.putString("davidlgVodProgress", o.toString())
        syncProfileToPanel(prefs.activeProfileId)
    }

    // ---------------- Cuenta y panel DAVIDLG ----------------
    val panelBusy = MutableStateFlow(false)
    val panelError = MutableStateFlow("")
    val panelAccount = MutableStateFlow(prefs.panelEmail())
    val panelConnected = MutableStateFlow(prefs.panelToken().isNotBlank())
    var pairingCode by mutableStateOf("")
    var pairingStatus by mutableStateOf("")
    var pairingBusy by mutableStateOf(false)
    private var panelMonitorJob: Job? = null
    private var syncJob: Job? = null

    private fun stopPanelPlaybackIfNeeded() {
        if (current?.sourceId == "panel") { current = null; if (screen == Screen.Player) screen = returnTo }
    }

    private fun startupPanel() {
        if (!panelConnected.value) { reload(false); return }
        viewModelScope.launch {
            val token = prefs.panelToken()
            try {
                withContext(Dispatchers.IO) { panelApi.validateSession(prefs.panelBaseUrl(), token) }
            } catch (e: Exception) {
                val f = e as? PanelApi.PanelApiException
                if (f?.code in setOf("full_block", "device_blocked", "auth", "account_suspended")) {
                    prefs.clearPanelSession(); panelConnected.value = false; panelAccount.value = ""
                    screen = Screen.Login
                    panelError.value = f?.message ?: "La cuenta o el dispositivo ya no están autorizados."
                } else if (f?.code == "cloud_block" || f?.code == "expired") panelError.value = f?.message ?: "Catálogo del panel no disponible."
            }
            if (screen == Screen.AuthChecking) screen = Screen.Profiles
            if (panelConnected.value) { syncProfilesWithPanel(); startPanelMonitor() }
            reload(false)
        }
    }

    private suspend fun syncProfilesWithPanel() {
        val base = prefs.panelBaseUrl(); val token = prefs.panelToken()
        if (token.isBlank()) return
        try {
            val remote = withContext(Dispatchers.IO) { panelApi.remoteProfiles(base, token) }
            val local = profiles.value
            if (remote.isEmpty()) {
                local.forEach { p -> withContext(Dispatchers.IO) { panelApi.saveRemoteProfile(base, token, p.id, p.name, p.av) } }
            } else {
                val byRemote = remote.associateBy { it.id }
                val merged = local.map { p -> byRemote[p.id]?.let { p.copy(name = it.name, av = it.avatar, hasPin = it.hasPin) } ?: p }.toMutableList()
                remote.filter { r -> merged.none { it.id == r.id } }.forEach { r -> merged.add(Profile(r.id, r.name, r.avatar, "", r.hasPin)) }
                merged.take(AppPrefs.MAX_PROFILES).forEach { p ->
                    if (byRemote[p.id] == null) withContext(Dispatchers.IO) { panelApi.saveRemoteProfile(base, token, p.id, p.name, p.av) }
                }
                profiles.value = merged.take(AppPrefs.MAX_PROFILES)
                val activeId = prefs.activeProfileId.takeIf { id -> profiles.value.any { it.id == id } } ?: profiles.value.first().id
                prefs.saveProfiles(profiles.value, activeId)
                activeProfile.value = profiles.value.first { it.id == activeId }
            }
            profiles.value.forEach { p ->
                val (state, rev) = withContext(Dispatchers.IO) { panelApi.readProfileState(base, token, p.id) }
                if (rev > 0) prefs.importProfileState(p.id, state)
                else withContext(Dispatchers.IO) { panelApi.writeProfileState(base, token, p.id, prefs.exportProfileState(p.id), 0) }
            }
            refreshProfileState()
        } catch (e: Exception) {
            panelError.value = "No se pudieron sincronizar los perfiles: ${e.message ?: "error de conexión"}"
        }
    }

    /** Sube el perfil y su estado al panel (con espera de 2,5 s para agrupar cambios y no frenar el zapping). */
    private fun syncProfileToPanel(profileId: String) {
        if (!panelConnected.value) return
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            delay(2500)
            val base = prefs.panelBaseUrl(); val token = prefs.panelToken()
            val p = profiles.value.firstOrNull { it.id == profileId } ?: return@launch
            runCatching {
                withContext(Dispatchers.IO) {
                    panelApi.saveRemoteProfile(base, token, p.id, p.name, p.av)
                    val (_, rev) = panelApi.readProfileState(base, token, p.id)
                    panelApi.writeProfileState(base, token, p.id, prefs.exportProfileState(p.id), rev)
                }
            }.onFailure { panelError.value = "No se pudo guardar el perfil en la nube: ${it.message}" }
        }
    }

    private fun startPanelMonitor() {
        if (panelMonitorJob?.isActive == true) return
        panelMonitorJob = viewModelScope.launch {
            var down = false
            var cycles = 0
            while (panelConnected.value) {
                delay(120_000)
                cycles++
                val token = prefs.panelToken()
                if (token.isBlank()) continue
                try {
                    withContext(Dispatchers.IO) { panelApi.validateSession(prefs.panelBaseUrl(), token) }
                    if (down) { down = false; panelError.value = ""; reload(false) } else if (cycles % 3 == 0) reload(false)
                } catch (e: Exception) {
                    down = true
                    allLive.value = allLive.value.filterNot { it.sourceId == "panel" }
                    allVod.value = allVod.value.filterNot { it.sourceId == "panel" }
                    stopPanelPlaybackIfNeeded(); applyFilter()
                    val f = e as? PanelApi.PanelApiException
                    if (f?.code in setOf("full_block", "device_blocked", "auth", "account_suspended")) {
                        prefs.clearPanelSession(); panelConnected.value = false; panelAccount.value = ""
                        current = null; screen = Screen.Login
                        panelError.value = f?.message ?: "La cuenta o este dispositivo ya no están autorizados."
                    } else if (f?.code == "cloud_block" || f?.code == "expired") panelError.value = f?.message ?: "El catálogo del panel no está disponible para esta cuenta."
                }
            }
        }
    }

    fun connectPanel(baseUrl: String, email: String, password: String, activationCode: String = "", name: String = "", register: Boolean = false) {
        viewModelScope.launch {
            panelBusy.value = true; panelError.value = ""
            try {
                val session = withContext(Dispatchers.IO) {
                    val created = if (register) panelApi.register(baseUrl, name, email, password) else panelApi.login(baseUrl, email, password)
                    panelApi.validateSession(baseUrl, created.token)
                    created
                }
                prefs.savePanelSession(baseUrl, session.token, session.email.ifBlank { email })
                panelAccount.value = session.email.ifBlank { session.userName }
                panelConnected.value = true
                profileMode = "launch"; screen = Screen.Profiles
                if (activationCode.isNotBlank()) {
                    try { withContext(Dispatchers.IO) { panelApi.redeem(baseUrl, session.token, activationCode) } }
                    catch (ce: Exception) { panelError.value = ce.message ?: "No se pudo canjear el código" }
                }
                syncProfilesWithPanel(); reload(true); startPanelMonitor()
            } catch (e: Exception) {
                panelError.value = e.message ?: "No se pudo conectar con el panel"
            } finally { panelBusy.value = false }
        }
    }

    /** Entrar sin cuenta: solo listas locales (el catálogo del panel queda desactivado). */
    fun skipLogin() { prefs.setPanelSkipped(true); panelError.value = ""; screen = Screen.Profiles }

    fun redeemCode(code: String) {
        viewModelScope.launch {
            panelBusy.value = true
            try {
                withContext(Dispatchers.IO) { panelApi.redeem(prefs.panelBaseUrl(), prefs.panelToken(), code) }
                panelError.value = "Código canjeado correctamente"
                reload(true)
            } catch (e: Exception) { panelError.value = e.message ?: "No se pudo canjear el código" }
            finally { panelBusy.value = false }
        }
    }

    fun startDevicePairing(baseUrl: String = prefs.panelBaseUrl()) {
        if (pairingBusy) return
        viewModelScope.launch {
            pairingBusy = true; pairingStatus = "Generando código seguro…"; pairingCode = ""
            try {
                val ch = withContext(Dispatchers.IO) { panelApi.createQrChallenge(baseUrl) }
                pairingCode = ch.code
                pairingStatus = "Introduce este código en un dispositivo donde ya hayas iniciado sesión."
                while (System.currentTimeMillis() < ch.expires && pairingBusy) {
                    delay(2000)
                    val r = withContext(Dispatchers.IO) { panelApi.pollQrChallenge(baseUrl, ch.code) }
                    when (r.status) {
                        "authorized" -> {
                            if (r.token.isBlank()) throw IllegalStateException("El panel no entregó el token del dispositivo vinculado")
                            prefs.savePanelSession(baseUrl, r.token, r.email)
                            panelAccount.value = r.email.ifBlank { r.userName }
                            panelConnected.value = true
                            pairingStatus = "Dispositivo vinculado correctamente"
                            pairingBusy = false; profileMode = "launch"; screen = Screen.Profiles
                            syncProfilesWithPanel(); reload(true); startPanelMonitor(); return@launch
                        }
                        "denied", "expired" -> throw IllegalStateException("El código venció o fue rechazado")
                    }
                }
                if (pairingBusy) pairingStatus = "El código venció. Genera uno nuevo."
            } catch (e: Exception) { pairingStatus = e.message ?: "No se pudo vincular el dispositivo" }
            finally { pairingBusy = false }
        }
    }

    fun cancelDevicePairing() { pairingBusy = false; pairingCode = ""; pairingStatus = "Vinculación cancelada" }

    fun authorizeDeviceCode(code: String) {
        viewModelScope.launch {
            panelBusy.value = true; panelError.value = ""
            try {
                withContext(Dispatchers.IO) { panelApi.authorizeQr(prefs.panelBaseUrl(), prefs.panelToken(), code.trim().uppercase()) }
                panelError.value = "Televisor autorizado. Se conectará automáticamente."
            } catch (e: Exception) { panelError.value = e.message ?: "No se pudo autorizar el código" }
            finally { panelBusy.value = false }
        }
    }

    fun disconnectPanel() {
        val token = prefs.panelToken(); val base = prefs.panelBaseUrl()
        prefs.clearPanelSession(); panelConnected.value = false; panelAccount.value = ""
        viewModelScope.launch { if (token.isNotBlank()) withContext(Dispatchers.IO) { runCatching { panelApi.logout(base, token) } } }
        reload(false)
        screen = Screen.Login
    }

    init { syncFmt(); startupPanel() }
}
