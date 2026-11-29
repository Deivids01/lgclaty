package com.davidlg.iptvplayer.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Formato de hora de la guía (Ajustes > Guía EPG): "auto" (24 h en Clásico, 12 h en OTT), "12" o "24". */
object Fmt {
    @Volatile var mode: String = "auto"
    @Volatile var classic: Boolean = false
    fun is24(): Boolean = if (mode == "auto") classic else mode == "24"
    fun hm(ms: Long): String =
        if (ms <= 0L) "--:--"
        else if (is24()) SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))
        else SimpleDateFormat("h:mm a", Locale.US).format(Date(ms)).uppercase()
}
