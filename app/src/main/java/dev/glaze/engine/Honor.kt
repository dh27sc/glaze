package dev.glaze.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import java.io.File
import java.util.zip.ZipFile

/** Where MagicOS keeps user themes and how to get to the Themes app. */
object Honor {
    const val THEMES_PKG = "com.hihonor.android.thememanager"
    val themesDir: File get() = File(Environment.getExternalStorageDirectory(), "Honor/Themes")

    fun hasFileAccess() = Environment.isExternalStorageManager()

    fun fileAccessIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))

    /**
     * Themes app on Downloads → Icons. Applying from there swaps only the icons; a full theme apply would
     * reset the lock screen, AOD and wallpaper. Only system apps may apply a theme directly, so this
     * deep link is the closest an ordinary app gets (remoteType 1006 = downloads, resType 91 = Icons).
     */
    fun themesIconsIntent(context: Context): Intent? = themesIntent(context, 91)

    /** Downloads → Themes, where a whole theme (icons plus Settings, control panel, wallpaper) is applied or customised. */
    fun themesTabIntent(context: Context): Intent? = themesIntent(context, 1)

    private fun themesIntent(context: Context, resType: Int): Intent? {
        val deepLink = Intent(Intent.ACTION_VIEW, Uri.parse("hnt://www.honor.com/theme?remoteType=1006&resType=$resType&from=glaze"))
            .setPackage(THEMES_PKG)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (deepLink.resolveActivity(context.packageManager) != null) return deepLink
        return context.packageManager.getLaunchIntentForPackage(THEMES_PKG)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    data class Installed(val file: File, val title: String, val author: String)

    /** Every .hnt on the phone, with the title from its description.xml. */
    fun installedThemes(): List<Installed> {
        if (!hasFileAccess()) return emptyList()
        val files = themesDir.listFiles { f -> f.isFile && f.name.endsWith(".hnt") } ?: return emptyList()
        return files.sortedBy { it.name.lowercase() }.map { f ->
            val desc = runCatching {
                ZipFile(f).use { z -> z.getEntry("description.xml")?.let { z.getInputStream(it).bufferedReader().readText() } }
            }.getOrNull() ?: ""
            fun tag(name: String) = Regex("<$name>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(desc)?.groupValues?.get(1)?.trim()
            Installed(f, tag("title") ?: f.nameWithoutExtension, tag("author") ?: "")
        }
    }

    fun safeFileName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9 _.-]"), "").trim().replace(Regex("\\s+"), " ").ifEmpty { "Glaze" }
}
