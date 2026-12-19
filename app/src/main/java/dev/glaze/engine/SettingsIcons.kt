package dev.glaze.engine

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.DisplayMetrics
import com.caverock.androidsvg.RenderOptions
import com.caverock.androidsvg.SVG
import dev.glaze.R
import dev.glaze.model.SettingsStyle
import dev.glaze.model.ThemeSpec
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The Settings homepage icons. Honor draws each as a coloured gradient tile with a white glyph on top
 * (a layer-list whose glyph layer is `ic_item_*`). The glyphs come, in order, from:
 *  1. assets/settings/overrides/<name>.svg: Material Symbols outlines for the few icons that look better
 *     redrawn (Bluetooth, Scene mode, Parental controls, Home screen & style, Honor Connect, Help)
 *  2. assets/settings/<name>.svg and assets/settings/<pkg>/<name>.svg: Honor's own glyphs, pulled off a
 *     phone with tools/extract_settings.py (the same set the Dark Winds Mono build used)
 *  3. the installed app's resources on this phone, as a fallback
 * and are redrawn in the theme's style into a part per app: Settings itself, plus the apps that add
 * their own tiles to the page (System Manager, Assistant, wallpaper editor, control centre…).
 *
 * Honor's theme engine reads dark-mode overrides from a top-level night/ tree, so every icon is written
 * light and dark, into both the standard and the night folders.
 */
class SettingsIcons(private val context: Context, private val renderer: IconRenderer) {

    /** package -> (icon drawable name -> glyph drawable name, or null when unknown) */
    private val table: Map<String, Map<String, String?>> by lazy {
        val j = JSONObject(context.resources.openRawResource(R.raw.honor_settings).bufferedReader().readText())
        j.keys().asSequence().associateWith { pkg ->
            val o = j.getJSONObject(pkg)
            o.keys().asSequence().associateWith { n -> if (o.isNull(n)) null else o.getString(n) }
        }
    }

    private val glyphCache: MutableMap<String, Bitmap?> = Collections.synchronizedMap(HashMap())   // null = looked up, not found

    fun packages(): List<String> = table.keys.filter { installed(it) }

    private fun installed(pkg: String) = runCatching { context.packageManager.getApplicationInfo(pkg, 0) }.isSuccess

    /** A few icons that exist on every MagicOS phone, for the editor's preview row. */
    fun previewNames(): List<Pair<String, String>> = listOf(
        "ic_settings_wifi", "ic_hw_bluetooth_settings", "ic_settings_display", "ic_settings_sound", "ic_settings_security", "ic_settings_about",
    ).map { "com.android.settings" to it }

    /** The white glyph of one Settings tile on a transparent 512 px canvas, or null when it can't be found. */
    fun glyph(pkg: String, name: String): Bitmap? {
        val key = "$pkg/$name"
        if (glyphCache.containsKey(key)) return glyphCache[key]
        val bmp = svgAsset("settings/overrides/$name.svg")
            ?: svgAsset("settings/$pkg/$name.svg")
            ?: svgAsset("settings/$name.svg")
            ?: runCatching {
                val res = context.packageManager.getResourcesForApplication(pkg)
                table[pkg]?.get(name)?.let { g -> drawable(res, pkg, g)?.let { Glyphs.white(Glyphs.render(it)) } }
                    ?.takeIf { hasInk(it) }
                    ?: drawable(res, pkg, name)?.let { extractWhite(Glyphs.render(it)) }
            }.getOrNull()
        glyphCache[key] = bmp
        return bmp
    }

    /** A bundled glyph rendered white on a transparent 512 px canvas, or null when the asset isn't there. */
    private fun svgAsset(path: String): Bitmap? = runCatching {
        val svg = SVG.getFromAsset(context.assets, path)
        val b = Bitmap.createBitmap(Glyphs.RENDER, Glyphs.RENDER, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(b), RenderOptions().viewPort(0f, 0f, Glyphs.RENDER.toFloat(), Glyphs.RENDER.toFloat()))
        Glyphs.white(b).takeIf { hasInk(it) }
    }.getOrNull()

    private fun drawable(res: Resources, pkg: String, name: String) =
        res.getIdentifier(name, "drawable", pkg).takeIf { it != 0 }?.let { runCatching { res.getDrawableForDensity(it, DisplayMetrics.DENSITY_XXXHIGH, null) }.getOrNull() }

    /**
     * Keep only the near-white pixels of a rendered tile: the glyph. Rejects images that aren't a glyph on
     * a coloured tile (little or no white, or white everywhere).
     */
    private fun extractWhite(src: Bitmap): Bitmap? {
        val n = src.width * src.height
        val px = IntArray(n).also { src.getPixels(it, 0, src.width, 0, 0, src.width, src.height) }
        var white = 0; var opaque = 0
        for (i in 0 until n) {
            val c = px[i]
            val a = c ushr 24
            if (a > 128) opaque++
            val w = minOf(Color.red(c), Color.green(c), Color.blue(c))
            val alpha = if (a < 8 || w < 150) 0 else ((w - 150) * 255 / 105).coerceIn(0, 255)
            if (alpha > 128) white++
            px[i] = (alpha shl 24) or 0xFFFFFF
        }
        if (opaque < n / 4 || white < n / 200 || white > opaque / 2) return null
        return Bitmap.createBitmap(px, src.width, src.height, Bitmap.Config.ARGB_8888)
    }

    private fun hasInk(b: Bitmap) = Glyphs.alphaBounds(b) != null

    /** One Settings icon in the theme's style, 120 px like Honor's. */
    fun icon(spec: ThemeSpec, glyph: Bitmap, dark: Boolean): Bitmap = when (spec.settingsIcons) {
        SettingsStyle.TILES -> renderer.settingsTile(spec, glyph)
        else -> renderer.settingsGlyph(glyph, if (dark) Color.WHITE else 0xE6000000.toInt())
    }

    /** The theme part for one app: every tile we could read, light and dark. Null when none. */
    fun part(spec: ThemeSpec, pkg: String): ByteArray? {
        val names = table[pkg] ?: return null
        val icons = names.keys.mapNotNull { n -> glyph(pkg, n)?.let { n to it } }
        if (icons.isEmpty()) return null
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for (d in listOf("res/", "res/drawable/", "res/drawable-xxhdpi/", "night/", "night/res/", "night/res/drawable/", "night/res/drawable-xxhdpi/",
                "res/drawable-night/", "res/drawable-night-xxhdpi/")) {
                z.putNextEntry(ZipEntry(d)); z.closeEntry()
            }
            for ((name, g) in icons) {
                val light = IconRenderer.png(icon(spec, g, dark = false))
                val dark = IconRenderer.png(icon(spec, g, dark = true))
                for (d in LIGHT_DIRS) { z.putNextEntry(ZipEntry("$d/$name.png")); z.write(light); z.closeEntry() }
                for (d in NIGHT_DIRS) { z.putNextEntry(ZipEntry("$d/$name.png")); z.write(dark); z.closeEntry() }
            }
        }
        return bos.toByteArray()
    }

    companion object {
        val LIGHT_DIRS = listOf("res/drawable", "res/drawable-xxhdpi")
        val NIGHT_DIRS = listOf("night/res/drawable", "night/res/drawable-xxhdpi", "res/drawable-night", "res/drawable-night-xxhdpi")
    }
}
