@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.davidlg.iptvplayer.ui.ott

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.davidlg.iptvplayer.MainViewModel
import com.davidlg.iptvplayer.Screen
import com.davidlg.iptvplayer.data.Channel
import com.davidlg.iptvplayer.player.PlaybackFactory
import kotlinx.coroutines.delay

/**
 * Vista previa en miniatura (hero del inicio y TV en vivo). Reproduce el canal enfocado tras una breve pausa,
 * a 720p máx., sin controles. Silenciada salvo que el perfil active "Sonido en la vista previa".
 * Se desactiva con el ajuste "Vista previa automática" y para canales con DRM (los abre el reproductor completo).
 */
@Composable
fun PreviewPlayer(vm: MainViewModel, channel: Channel?, modifier: Modifier = Modifier, dwellMs: Long = 900) {
    val ctx = LocalContext.current
    val pp by vm.playbackPrefs.collectAsState()
    val vs by vm.vodSettings.collectAsState()
    val enabled = vs.str("preview", "on") == "on" && vm.screen != Screen.Player
    val player = remember {
        PlaybackFactory.newPlayer(ctx, pp, false).apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setMaxVideoSize(1280, 720).build()
            playWhenReady = true
        }
    }
    var ready by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { ready = state == Player.STATE_READY }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    LaunchedEffect(pp.str("previewSound", "off")) { player.volume = if (pp.str("previewSound", "off") == "on") 1f else 0f }
    LaunchedEffect(channel?.id, enabled) {
        ready = false
        player.stop()
        if (enabled && channel != null && !PlaybackFactory.isDrm(channel)) {
            delay(dwellMs)
            PlaybackFactory.play(ctx, player, channel)
        }
    }
    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { x ->
                PlayerView(x).apply {
                    useController = false
                    isFocusable = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
