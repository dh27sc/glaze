package dev.glaze.model

import android.graphics.Color
import org.json.JSONObject
import java.util.UUID

enum class TileShape(val label: String) { SQUIRCLE("Squircle"), CIRCLE("Circle"), ROUNDED("Rounded") }

/** Which colour the glyph takes on the tile. */
enum class GlyphTone(val label: String) { AUTO("Auto"), LIGHT("Light"), DARK("Dark"), ACCENT("Accent") }

enum class IconSource(val label: String) { GLYPHS("Glaze glyphs"), PACK("Icon pack") }

/** Settings homepage icons: left alone, redrawn as flat glyphs, or as small tiles like the home screen. */
enum class SettingsStyle(val label: String) { STOCK("Stock"), GLYPHS("Glyphs"), TILES("Tiles") }

/** Quick-settings (control panel) accents: Honor's colours, near-black on the white active tiles, or one colour. */
enum class PanelStyle(val label: String) { STOCK("Stock"), MONO("Monochrome"), ACCENT("Colour") }

/**
 * A per-app choice. kind: si (Simple Icons slug), arc (Arcticons name), mono (app's monochrome layer),
 * monogram (letters, value may be custom text), original (the app's own icon shrunk onto the tile),
 * pack (a drawable name from the chosen icon pack).
 */
data class Override(val kind: String, val value: String = "") {
    override fun toString() = if (value.isEmpty()) kind else "$kind:$value"

    companion object {
        fun parse(s: String): Override = s.split(':', limit = 2).let { Override(it[0], it.getOrElse(1) { "" }) }
    }
}

/** Everything needed to rebuild a theme. The .hnt is output; this is the source. */
data class ThemeSpec(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val shape: TileShape = TileShape.SQUIRCLE,
    val tileColor: Int = INK,
    val gradient: Boolean = true,
    val glyphTone: GlyphTone = GlyphTone.AUTO,
    val accentColor: Int = VERMILION,
    /** 0 = the default for the shape. Otherwise the glyph's content box in px on the 192 px icon. */
    val glyphSize: Int = 0,
    val source: IconSource = IconSource.GLYPHS,
    val iconPack: String? = null,
    /** Icon pack mode: apps the pack doesn't cover get a Glaze glyph on the tile. */
    val fillGaps: Boolean = true,
    val overrides: Map<String, Override> = emptyMap(),
    val liveClock: Boolean = true,
    val settingsIcons: SettingsStyle = SettingsStyle.STOCK,
    val controlPanel: PanelStyle = PanelStyle.STOCK,
    val panelColor: Int = VERMILION,
    /** File names inside the theme's own folder (see ThemeStore.dir); null = not set. */
    val wallpaper: String? = null,
    val lockWallpaper: String? = null,
    val sameLock: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
    val builtAt: Long? = null,
    val builtFile: String? = null,
) {
    val displayName get() = name.ifBlank { "Untitled" }

    fun isLightTile() = luminance(tileColor) > 0.55

    fun glyphColor(): Int = when (glyphTone) {
        GlyphTone.AUTO -> if (isLightTile()) DARK_GLYPH else Color.WHITE
        GlyphTone.LIGHT -> Color.WHITE
        GlyphTone.DARK -> DARK_GLYPH
        GlyphTone.ACCENT -> accentColor
    }

    fun glyphBox(): Int = if (glyphSize > 0) glyphSize else defaultGlyphBox(shape)

    /** Changes to any of these change every rendered icon. */
    fun renderKey() = "$shape|$tileColor|$gradient|$glyphTone|$accentColor|${glyphBox()}|$source|$iconPack|$fillGaps"

    fun tileKey() = "$shape|$tileColor|$gradient"

    fun iconKey(pkg: String) = "${renderKey()}|$pkg|${overrides[pkg] ?: ""}"

    /** Anything beyond icons: those parts only apply from the Themes tab (whole theme or Customise). */
    fun hasExtraParts() = settingsIcons != SettingsStyle.STOCK || controlPanel != PanelStyle.STOCK || wallpaper != null

    fun partNames(): List<String> = buildList {
        add("Icons")
        if (settingsIcons != SettingsStyle.STOCK) add("Settings")
        if (controlPanel != PanelStyle.STOCK) add("Control panel")
        if (wallpaper != null) add("Wallpaper")
    }

    /** Quick-settings icon colour on the white active tiles. */
    fun panelIconColor(): Int = if (controlPanel == PanelStyle.ACCENT) panelColor else 0xE6000000.toInt()

    fun toJson(): String = JSONObject().apply {
        put("id", id); put("name", name); put("shape", shape.name); put("tileColor", tileColor)
        put("gradient", gradient); put("glyphTone", glyphTone.name); put("accentColor", accentColor)
        put("glyphSize", glyphSize); put("source", source.name); put("iconPack", iconPack ?: JSONObject.NULL)
        put("fillGaps", fillGaps); put("liveClock", liveClock); put("updatedAt", updatedAt)
        put("settingsIcons", settingsIcons.name); put("controlPanel", controlPanel.name); put("panelColor", panelColor)
        put("wallpaper", wallpaper ?: JSONObject.NULL); put("lockWallpaper", lockWallpaper ?: JSONObject.NULL); put("sameLock", sameLock)
        put("builtAt", builtAt ?: JSONObject.NULL); put("builtFile", builtFile ?: JSONObject.NULL)
        put("overrides", JSONObject().also { o -> overrides.forEach { (k, v) -> o.put(k, v.toString()) } })
    }.toString(2)

    companion object {
        const val INK = 0xFF1C1C1E.toInt()
        const val DARK_GLYPH = 0xFF1C1C1E.toInt()
        const val VERMILION = 0xFFE0552B.toInt()

        fun defaultGlyphBox(shape: TileShape) = if (shape == TileShape.CIRCLE) 64 else 84

        fun luminance(c: Int) = (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255.0

        fun fromJson(text: String): ThemeSpec {
            val j = JSONObject(text)
            val ov = j.optJSONObject("overrides") ?: JSONObject()
            return ThemeSpec(
                id = j.getString("id"),
                name = j.optString("name", ""),
                shape = runCatching { TileShape.valueOf(j.optString("shape")) }.getOrDefault(TileShape.SQUIRCLE),
                tileColor = j.optInt("tileColor", INK),
                gradient = j.optBoolean("gradient", true),
                glyphTone = runCatching { GlyphTone.valueOf(j.optString("glyphTone")) }.getOrDefault(GlyphTone.AUTO),
                accentColor = j.optInt("accentColor", VERMILION),
                glyphSize = j.optInt("glyphSize", 0),
                source = runCatching { IconSource.valueOf(j.optString("source")) }.getOrDefault(IconSource.GLYPHS),
                iconPack = j.optString("iconPack").takeIf { it.isNotEmpty() && !j.isNull("iconPack") },
                fillGaps = j.optBoolean("fillGaps", true),
                overrides = ov.keys().asSequence().associateWith { Override.parse(ov.getString(it)) },
                liveClock = j.optBoolean("liveClock", true),
                settingsIcons = runCatching { SettingsStyle.valueOf(j.optString("settingsIcons")) }.getOrDefault(SettingsStyle.STOCK),
                controlPanel = runCatching { PanelStyle.valueOf(j.optString("controlPanel")) }.getOrDefault(PanelStyle.STOCK),
                panelColor = j.optInt("panelColor", VERMILION),
                wallpaper = if (j.isNull("wallpaper")) null else j.optString("wallpaper").ifEmpty { null },
                lockWallpaper = if (j.isNull("lockWallpaper")) null else j.optString("lockWallpaper").ifEmpty { null },
                sameLock = j.optBoolean("sameLock", true),
                updatedAt = j.optLong("updatedAt", System.currentTimeMillis()),
                builtAt = if (j.isNull("builtAt")) null else j.optLong("builtAt"),
                builtFile = if (j.isNull("builtFile")) null else j.optString("builtFile"),
            )
        }
    }
}
