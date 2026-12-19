package dev.glaze.model

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import java.io.File

/** Theme specs as JSON files in the app's private storage; the list is observable by Compose. */
class ThemeStore(context: Context) {
    private val dir = File(context.filesDir, "themes").also { it.mkdirs() }
    val themes = mutableStateListOf<ThemeSpec>()

    init {
        dir.listFiles { f -> f.name.endsWith(".json") }
            ?.mapNotNull { f -> runCatching { ThemeSpec.fromJson(f.readText()) }.getOrNull() }
            ?.sortedByDescending { it.updatedAt }
            ?.let(themes::addAll)
    }

    operator fun get(id: String): ThemeSpec? = themes.firstOrNull { it.id == id }

    fun save(spec: ThemeSpec) {
        val i = themes.indexOfFirst { it.id == spec.id }
        if (i >= 0) themes[i] = spec else themes.add(0, spec)
        File(dir, "${spec.id}.json").writeText(spec.toJson())
    }

    fun delete(id: String) {
        themes.removeAll { it.id == id }
        File(dir, "$id.json").delete()
        dir(id).deleteRecursively()
    }

    /** The theme's own folder, for files that belong to it (wallpapers). */
    fun dir(id: String): File = File(dir, id).also { it.mkdirs() }

    fun newName(): String {
        val used = themes.map { it.name }.toSet()
        var n = themes.size + 1
        while ("Theme $n" in used) n++
        return "Theme $n"
    }
}
