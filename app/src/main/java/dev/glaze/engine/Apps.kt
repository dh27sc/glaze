package dev.glaze.engine

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.DisplayMetrics

data class AppEntry(val pkg: String, val activity: String, val label: String, val iconRes: Int, val info: LauncherActivityInfo) {
    val component: ComponentName get() = info.componentName
}

/** The apps on the home screen / drawer, one entry per package (first launcher activity). */
class Apps(private val context: Context) {
    @Volatile private var cache: List<AppEntry>? = null

    fun all(refresh: Boolean = false): List<AppEntry> {
        cache?.takeUnless { refresh }?.let { return it }
        val la = context.getSystemService(LauncherApps::class.java)
        val list = la.getActivityList(null, Process.myUserHandle())
            .groupBy { it.componentName.packageName }
            .map { (pkg, acts) ->
                val a = acts.first()
                AppEntry(pkg, a.componentName.className, a.label?.toString()?.trim().orEmpty().ifEmpty { pkg },
                    a.activityInfo.iconResource, a)
            }
            .sortedBy { it.label.lowercase() }
        cache = list
        return list
    }

    fun byPackage(pkg: String): AppEntry? = all().firstOrNull { it.pkg == pkg }

    /** The app's icon as the launcher would show it (adaptive, full-bleed). */
    fun originalIcon(app: AppEntry): Drawable = app.info.getIcon(DisplayMetrics.DENSITY_XXXHIGH)

    /** Apps that look best in a preview, in a stable order, falling back to whatever is installed. */
    fun forPreview(count: Int): List<AppEntry> {
        val apps = all()
        val preferred = PREVIEW_PKGS.mapNotNull { p -> apps.firstOrNull { it.pkg == p } }
        return (preferred + apps.filter { it !in preferred }).take(count)
    }

    companion object {
        val PREVIEW_PKGS = listOf(
            "com.android.settings", "com.hihonor.camera", "com.hihonor.photos", "com.hihonor.contacts",
            "com.android.mms", "com.hihonor.android.thememanager", "com.hihonor.deskclock", "com.android.calendar",
            "com.android.chrome", "com.spotify.music", "com.whatsapp", "org.telegram.messenger",
            "com.google.android.youtube", "com.google.android.apps.maps", "com.google.android.gm", "com.hihonor.calculator",
            "com.android.calculator2", "com.hihonor.filemanager", "com.hihonor.notepad", "com.hihonor.appmarket",
        )
    }
}
