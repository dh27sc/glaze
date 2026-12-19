package dev.glaze.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.glaze.model.PanelStyle
import dev.glaze.model.SettingsStyle
import dev.glaze.model.ThemeSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

/**
 * Packs a theme into Honor's .hnt format: a zip with description.xml, preview images and a nested
 * `icons` zip (stored, not deflated) of 192 px `<package>.png` files plus the fallback mask/background
 * and the live clock layers. Folder entries are written on purpose: the Themes app silently ignores
 * a file without them.
 */
class HntWriter(private val renderer: IconRenderer, private val settings: SettingsIcons) {

    data class Built(val file: File, val iconCount: Int, val settingsIcons: Int)

    /**
     * @param themeDir the theme's own folder (wallpaper files live there)
     * @param backdrop what to draw the preview card on when the theme has no wallpaper of its own
     */
    suspend fun build(spec: ThemeSpec, apps: List<AppEntry>, outDir: File, themeDir: File, backdrop: Bitmap?, onProgress: (done: Int, total: Int) -> Unit): Built =
        withContext(Dispatchers.Default) {
            val icons = LinkedHashMap<String, ByteArray?>()   // null = folder entry
            val tile = renderer.tile(spec)
            val tilePng = IconRenderer.png(tile)
            // Fallback for apps not listed: official themes cut them to icon_mask and put icon_background behind.
            icons["icon_mask.png"] = IconRenderer.png(renderer.mask(tile))
            icons["icon_background.png"] = tilePng
            for (legacy in listOf("ic_bg.png", "mask.png", "ic_mask_0.png", "ic_calendar_background.png")) icons[legacy] = tilePng

            icons["dynamic_icons/"] = null
            icons["dynamic_icons/com.android.calendar/"] = null
            icons["dynamic_icons/com.android.calendar/ic_calendar_background.png"] = tilePng
            if (spec.liveClock) {
                val layers = renderer.clockLayers(spec).mapValues { IconRenderer.png(it.value) }
                for (pkg in listOf("com.hihonor.deskclock", "com.huawei.deskclock")) {
                    icons["dynamic_icons/$pkg/"] = null
                    layers.forEach { (name, bytes) -> icons["dynamic_icons/$pkg/$name"] = bytes }
                }
            }

            val previewIcons = ArrayList<Pair<String, Bitmap>>()
            apps.forEachIndexed { i, app ->
                coroutineContext.ensureActive()
                val bmp = renderer.icon(spec, app)
                icons["${app.pkg}.png"] = IconRenderer.png(bmp)
                if (previewIcons.size < 20 && app.pkg in PREVIEW_PRIORITY) previewIcons += app.label to bmp
                onProgress(i + 1, apps.size)
            }
            if (previewIcons.size < 20) {
                apps.filter { it.pkg !in PREVIEW_PRIORITY }.take(20 - previewIcons.size).forEach { app ->
                    previewIcons += app.label to renderer.icon(spec, app)
                }
            }
            val home = spec.wallpaper?.let { File(themeDir, it) }?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            val lock = if (spec.sameLock) home else spec.lockWallpaper?.let { File(themeDir, it) }?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } ?: home
            val preview = renderer.previewJpg(spec, previewIcons.take(20), home ?: backdrop)
            val lockPreview = lock?.let { renderer.coverJpg(it) } ?: preview

            // Settings homepage icons: one part per app that puts tiles on that page
            val settingsParts = if (spec.settingsIcons == SettingsStyle.STOCK) emptyMap()
            else settings.packages().mapNotNull { pkg -> settings.part(spec, pkg)?.let { pkg to it } }.toMap()

            outDir.mkdirs()
            val out = File(outDir, Honor.safeFileName(spec.displayName) + ".hnt")
            val tmp = File(outDir, ".${out.name}.tmp")
            ZipOutputStream(tmp.outputStream().buffered()).use { z ->
                z.putNextEntry(ZipEntry("preview/")); z.closeEntry()
                z.putNextEntry(ZipEntry("description.xml")); z.write(description(spec).toByteArray()); z.closeEntry()
                for (name in listOf("preview/preview_icons_0.jpg", "preview/icon_small.jpg", "preview/cover.jpg")) {
                    z.putNextEntry(ZipEntry(name)); z.write(preview); z.closeEntry()
                }
                z.putNextEntry(ZipEntry("preview/preview_unlock_0.jpg")); z.write(lockPreview); z.closeEntry()
                stored(z, "icons", storedZip(icons))
                z.putNextEntry(ZipEntry("com.hihonor.android.launcher")); z.write(launcherPart(spec)); z.closeEntry()
                for ((pkg, bytes) in settingsParts) { z.putNextEntry(ZipEntry(pkg)); z.write(bytes); z.closeEntry() }
                if (spec.controlPanel != PanelStyle.STOCK) { z.putNextEntry(ZipEntry("com.android.systemui")); z.write(systemUiPart(spec)); z.closeEntry() }
                if (home != null) {
                    z.putNextEntry(ZipEntry("wallpaper/")); z.closeEntry()
                    val homeJpg = renderer.wallpaperJpg(home)
                    val lockJpg = if (lock === home) homeJpg else renderer.wallpaperJpg(lock!!)
                    z.putNextEntry(ZipEntry("wallpaper/home_wallpaper_0.jpg")); z.write(homeJpg); z.closeEntry()
                    z.putNextEntry(ZipEntry("wallpaper/unlock_wallpaper_0.jpg")); z.write(lockJpg); z.closeEntry()
                }
            }
            if (!tmp.renameTo(out)) {
                tmp.copyTo(out, overwrite = true); tmp.delete()
            }
            Built(out, apps.size, settingsParts.values.size)
        }

    private fun description(spec: ThemeSpec): String {
        val title = spec.displayName.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return """<?xml version="1.0" encoding="UTF-8"?><HwTheme>
<title>$title</title>
<title-cn>$title</title-cn>
<author>Glaze</author>
<designer>Glaze</designer>
<version>12</version>
<font>Default</font>
<font-cn>Default</font-cn>
</HwTheme>
"""
    }

    /** The launcher draws the live calendar's date itself; give it the glyph colour. */
    private fun launcherPart(spec: ThemeSpec): ByteArray {
        val c = spec.glyphColor()
        val hex = "#%08x".format(c)
        val xml = """<?xml version="1.0" encoding="UTF-8"?><resources>
    <color name="calendar_dynamic_date">$hex</color>
    <color name="calendar_dynamic">$hex</color>
    <color name="calendar_dynamic_shadow">#00000000</color>
</resources>
"""
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            z.putNextEntry(ZipEntry("theme.xml")); z.write(xml.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("night/")); z.closeEntry()
            z.putNextEntry(ZipEntry("night/theme.xml")); z.write(xml.toByteArray()); z.closeEntry()
        }
        return bos.toByteArray()
    }

    /**
     * Quick settings: Honor paints active tiles as a white circle with a blue icon, and colours some
     * tiles green/yellow; the brightness and volume sliders get the same accent. One colour for all of
     * them, written to the light and the dark (night/) theme.xml of a small SystemUI part.
     */
    private fun systemUiPart(spec: ThemeSpec): ByteArray {
        val hex = "#%08x".format(spec.panelIconColor())
        val names = listOf(
            "qs_ornament_tint_on", "qs_ornament_tint_on_control_center",
            "qs_tile_tint_on_color1", "qs_tile_tint_on_color4", "qs_tile_tint_on_color8", "qs_tile_tint_on_color11",
            "hncontroller_brightness_icon_color", "hncontroller_volume_icon_color", "hncontroller_freefrom_volume_icon_color",
        )
        val xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><resources>\n" +
            names.joinToString("") { "    <color name=\"$it\">$hex</color>\n" } + "</resources>\n"
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            z.putNextEntry(ZipEntry("theme.xml")); z.write(xml.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("night/")); z.closeEntry()
            z.putNextEntry(ZipEntry("night/theme.xml")); z.write(xml.toByteArray()); z.closeEntry()
        }
        return bos.toByteArray()
    }

    private fun stored(z: ZipOutputStream, name: String, data: ByteArray) {
        val e = ZipEntry(name)
        e.method = ZipEntry.STORED
        e.size = data.size.toLong()
        e.compressedSize = data.size.toLong()
        e.crc = CRC32().also { it.update(data) }.value
        z.putNextEntry(e)
        z.write(data)
        z.closeEntry()
    }

    private fun storedZip(files: Map<String, ByteArray?>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for ((name, data) in files) {
                if (data == null) {
                    z.putNextEntry(ZipEntry(name)); z.closeEntry()
                } else stored(z, name, data)
            }
        }
        return bos.toByteArray()
    }

    companion object {
        private val PREVIEW_PRIORITY = Apps.PREVIEW_PKGS.toSet()
    }
}
