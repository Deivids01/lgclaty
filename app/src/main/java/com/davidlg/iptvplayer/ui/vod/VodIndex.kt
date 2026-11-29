package com.davidlg.iptvplayer.ui.vod

import com.davidlg.iptvplayer.data.Channel

/** Episodio detectado en el nombre de un canal VOD ("Serie S01E02", "Serie 1x02", "Serie Temporada 1 Episodio 2"). */
class Ep(val ch: Channel, val show: String, val season: Int, val ep: Int)

/** Entrada del catálogo: una película o una serie completa (con sus episodios). */
class Entry(val ch: Channel, val title: String, val eps: List<Ep>?)

object VodIndex {
    private val EP1 = Regex("""^(.*?)[\s._\-\[(]*\bs(\d{1,2})\s?e(\d{1,3})\b""", RegexOption.IGNORE_CASE)
    private val EP2 = Regex("""^(.*?)[\s._\-\[(]*\b(\d{1,2})x(\d{1,3})\b""", RegexOption.IGNORE_CASE)
    private val EP3 = Regex("""^(.*?)[\s._\-]*(?:temporada|season|temp\.?)\s?(\d{1,2})\s*[-–.,]?\s*(?:episodio|episode|cap[ií]tulo|cap\.?|ep\.?|e)\s?(\d{1,3})""", RegexOption.IGNORE_CASE)
    private val YEAR = Regex("""(?<!\d)(19[5-9]\d|20[0-3]\d)(?!\d)""")

    fun parse(c: Channel): Ep? {
        for (rx in listOf(EP1, EP2, EP3)) {
            val m = rx.find(c.name) ?: continue
            val show = m.groupValues[1].trim().trim('-', '–', '.', '_', '[', '(').trim()
            if (show.isEmpty()) continue
            return Ep(c, show, m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        return null
    }

    fun year(c: Channel): Int? = YEAR.find(c.name)?.groupValues?.get(1)?.toIntOrNull()
        ?: c.props["tvg-year"]?.toIntOrNull()

    /** "4K", "HDR", "FHD", "HD" o "" según etiquetas del título o del grupo. */
    fun quality(c: Channel): String {
        val t = (c.name + " " + c.group).lowercase()
        return when {
            Regex("""\b(4k|uhd|2160p?)\b""").containsMatchIn(t) -> "4K"
            Regex("""\b(hdr10?\+?|dolby ?vision|dv)\b""").containsMatchIn(t) -> "HDR"
            Regex("""\b(fhd|1080p?|full ?hd)\b""").containsMatchIn(t) -> "FHD"
            Regex("""\b(720p?|hd)\b""").containsMatchIn(t) -> "HD"
            else -> ""
        }
    }

    /** Agrupa los episodios por serie. Lo que no tiene patrón de episodio queda como entrada suelta. */
    fun entries(items: List<Channel>, collapseSeries: Boolean): List<Entry> {
        if (!collapseSeries) return items.map { Entry(it, it.name, null) }
        val shows = LinkedHashMap<String, MutableList<Ep>>()
        val out = ArrayList<Any>()
        for (c in items) {
            val e = parse(c)
            if (e == null) { out.add(c); continue }
            val key = e.show.lowercase() + "|" + c.sourceId
            val l = shows[key]
            if (l == null) { val n = mutableListOf(e); shows[key] = n; out.add(key) } else l.add(e)
        }
        return out.map { o ->
            if (o is Channel) Entry(o, o.name, null)
            else {
                val l = shows[o as String]!!.sortedWith(compareBy({ it.season }, { it.ep }))
                Entry(l.first().ch, l.first().show, l)
            }
        }
    }
}
