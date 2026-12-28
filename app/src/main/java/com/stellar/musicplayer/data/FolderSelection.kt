package com.stellar.musicplayer.data

/** Carpeta de arriba: "/a/b" → "/a"; la raíz es "/". */
internal fun parentFolder(dir: String): String = dir.substringBeforeLast('/', "").ifEmpty { "/" }

/** true si [path] (canción o carpeta) está dentro de [dir], a cualquier profundidad. */
internal fun isInside(path: String, dir: String): Boolean = path.startsWith(if (dir.endsWith("/")) dir else "$dir/")

/**
 * Lo que recuerda una playlist hecha con carpetas, para añadir sola la música nueva.
 *
 * - [marks]: carpetas que sigue (true) y subcarpetas que se quitaron (false). Manda la más cercana.
 * - [seen]: canciones que ya estaban cuando se guardó. Las que se quitaron también están aquí,
 *   por eso no regresan.
 */
data class FolderFollow(val marks: Map<String, Boolean>, val seen: Set<String>) {

    /** Carpetas que sigue, para mostrarlas. */
    val folders: List<String> get() = marks.filterValues { it }.keys.sortedBy { it.lowercase() }

    fun follows(folder: String): Boolean {
        var d = folder
        while (true) {
            marks[d]?.let { return it }
            if (d == "/" || d.isEmpty()) return false
            d = parentFolder(d)
        }
    }

    /** Junta con otra selección guardada después en la misma playlist: en sus carpetas manda la nueva. */
    fun merge(newer: FolderFollow): FolderFollow {
        val kept = marks.filterKeys { old -> newer.marks.keys.none { old == it || isInside(old, it) } }
        return FolderFollow(kept + newer.marks, seen + newer.seen)
    }
}

/** Árbol de carpetas con música, desde [root] hacia abajo. Se arma una vez por biblioteca. */
class FolderTree(songs: List<Song>, val root: String) {
    /** Canciones de cada carpeta contando sus subcarpetas, en orden de ruta. */
    val under: Map<String, List<Song>>

    /** Canciones que están directamente en cada carpeta. */
    val direct: Map<String, List<Song>>

    /** Subcarpetas directas de cada carpeta. */
    val children: Map<String, List<String>>

    init {
        val u = HashMap<String, MutableList<Song>>()
        val c = HashMap<String, MutableSet<String>>()
        val mine = songs.filter { isInside(it.path, root) }.sortedBy { it.path.lowercase() }
        for (s in mine) forEachLevel(s.folder) { dir ->
            u.getOrPut(dir) { ArrayList() } += s
            if (dir != root) c.getOrPut(parentFolder(dir)) { HashSet() } += dir
        }
        under = u
        direct = mine.groupBy { it.folder }
        children = c.mapValues { (_, set) -> set.sortedBy { it.lowercase() } }
    }

    val all: List<Song> get() = under[root].orEmpty()

    /** Recorre [folder] y las de arriba hasta la raíz del árbol. */
    private inline fun forEachLevel(folder: String, block: (String) -> Unit) {
        var d = folder
        while (true) {
            block(d)
            if (d == root || d == "/") return
            d = parentFolder(d)
        }
    }

    /** Cuántas canciones elegidas hay en cada carpeta, contando subcarpetas. */
    fun countSelected(selected: Set<String>): Map<String, Int> {
        val out = HashMap<String, Int>()
        for ((folder, list) in direct) {
            val n = list.count { it.path in selected }
            if (n > 0) forEachLevel(folder) { out[it] = (out[it] ?: 0) + n }
        }
        return out
    }
}

/** Lo elegido en la pantalla de lista rápida: canciones y carpetas marcadas completas. No cambia: cada toque da otra. */
data class FolderSelection(
    val songs: Set<String> = emptySet(),
    val marks: Map<String, Boolean> = emptyMap(),
) {
    /** Marca la carpeta completa; si ya lo estaba, la quita completa. */
    fun toggleFolder(tree: FolderTree, dir: String): FolderSelection {
        val paths = tree.under[dir].orEmpty().map { it.path }
        val turnOn = !songs.containsAll(paths)
        // Lo que se había marcado dentro ya no cuenta: manda esta carpeta
        val outside = marks.filterKeys { it != dir && !isInside(it, dir) }
        val parentOn = FolderFollow(outside, emptySet()).follows(dir)
        return FolderSelection(
            songs = if (turnOn) songs + paths else songs - paths.toSet(),
            marks = if (turnOn == parentOn) outside else outside + (dir to turnOn),
        )
    }

    /** Pone o quita una sola canción. No cambia qué carpetas se siguen. */
    fun toggleSong(path: String) = copy(songs = if (path in songs) songs - path else songs + path)

    /** Qué debe seguir la playlist, o null si solo se eligieron canciones sueltas. */
    fun follow(tree: FolderTree): FolderFollow? {
        val result = marks.toMutableMap()
        // Una carpeta marcada en la que al final se quitó todo ya no se sigue
        result.entries.removeAll { (dir, on) -> on && tree.under[dir].orEmpty().none { it.path in songs } }
        // Marcar una por una todas las canciones de una carpeta es igual que marcar la carpeta
        for ((dir, _) in tree.direct) {
            val full = tree.under[dir].orEmpty().all { it.path in songs }
            if (full && !FolderFollow(result, emptySet()).follows(dir)) result[dir] = true
        }
        if (result.none { it.value }) return null
        val rule = FolderFollow(result, emptySet())
        val seen = tree.all.filter { it.path in songs || rule.follows(it.folder) }.mapTo(HashSet()) { it.path }
        return rule.copy(seen = seen)
    }
}
