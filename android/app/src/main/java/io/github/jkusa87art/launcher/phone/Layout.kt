package io.github.jkusa87art.launcher.phone

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Jedno miejsce na ekranie: aplikacja („pakiet/aktywność”) albo folder z nazwą. */
data class Cell(val keys: List<String>, val name: String? = null) { val folder get() = name != null }
/** area: 0 ekran główny, 1 pasek na dole */
data class Pos(val area: Int, val index: Int)

/** Układ ekranu głównego bez Androida; testy w LayoutTest. */
object Layout {
    const val DOCK = 5

    fun read(s: String?): List<Cell> = runCatching {
        val a = JSONArray(s ?: "[]")
        (0 until a.length()).mapNotNull { i ->
            when (val o = a.get(i)) {
                is String -> Cell(listOf(o))
                is JSONObject -> o.getJSONArray("k").let { k -> (0 until k.length()).map(k::getString) }.takeIf { it.isNotEmpty() }?.let { Cell(it, o.optString("n")) }
                else -> null
            }
        }
    }.getOrDefault(emptyList())

    fun write(l: List<Cell>): String = JSONArray().apply { for (c in l) put(if (c.folder) JSONObject().put("n", c.name).put("k", JSONArray(c.keys)) else c.keys[0]) }.toString()

    /** Co widać: bez odinstalowanych i ukrytych, ale z pierwotnym miejscem na liście. Układ zostaje, więc aplikacja po ponownej instalacji wraca na swoje miejsce. */
    fun shown(l: List<Cell>, here: (String) -> Boolean): List<IndexedValue<Cell>> = l.withIndex().mapNotNull { (i, c) -> c.keys.filter(here).takeIf { it.isNotEmpty() }?.let { IndexedValue(i, c.copy(keys = it)) } }

    /** Upuszczenie ikony: side 0 na środku innej (folder), -1 przed nią, 1 za nią. */
    fun drop(all: List<List<Cell>>, from: Pos, to: Pos, side: Int, name: String): List<List<Cell>> {
        val out = all.map { it.toMutableList() }
        val src = out[from.area].getOrNull(from.index) ?: return all
        if (from == to) return all
        val goal = out[to.area].getOrNull(to.index)
        if (side == 0 && !src.folder && goal != null) {
            out[to.area][to.index] = Cell((goal.keys + src.keys).distinct(), goal.name ?: name)
            out[from.area].removeAt(from.index); return out
        }
        if (to.area == 1 && from.area != 1 && out[1].size >= DOCK) return all
        out[from.area].removeAt(from.index)
        val at = to.index + (if (side > 0) 1 else 0) - (if (from.area == to.area && from.index < to.index) 1 else 0)
        out[to.area].add(at.coerceIn(0, out[to.area].size), src)
        return out
    }

    fun add(l: List<Cell>, key: String) = if (l.any { key in it.keys }) l else l + Cell(listOf(key))

    /** Usuwa aplikację z ekranu. Folder z jedną aplikacją znika, a ona zostaje w jego miejscu. */
    fun remove(l: List<Cell>, key: String): List<Cell> = l.mapNotNull { c -> if (key !in c.keys) c else less(c, key) }
    private fun less(c: Cell, key: String): Cell? = (c.keys - key).let { if (it.isEmpty()) null else if (it.size == 1) Cell(it) else c.copy(keys = it) }

    /** Wyjęcie z folderu: aplikacja trafia tuż za nim. */
    fun pull(l: List<Cell>, at: Int, key: String): List<Cell> = l.flatMapIndexed { i, c -> if (i != at || key !in c.keys) listOf(c) else listOfNotNull(less(c, key), Cell(listOf(key))) }
}

/** Szukanie bez polskich znaków i bez wielkości liter. */
object Find {
    fun fold(s: String) = Normalizer.normalize(s.lowercase().replace('ł', 'l').replace('ø', 'o').replace('đ', 'd').replace('ı', 'i').replace("ß", "ss"), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").trim()
    /** 0 początek nazwy, 1 początek słowa, 2 w środku, -1 nie pasuje. Oba napisy po fold. */
    fun rank(name: String, q: String): Int = when { name.startsWith(q) -> 0; name.split(' ', '-', '.', ':').any { it.startsWith(q) } -> 1; q.length > 1 && q in name -> 2; else -> -1 }
}
