package dev.glaze.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.DisplayMetrics
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Third-party icon packs (the ones made for Nova, Lawnchair, ADW…): found by the intents they
 * advertise, read through their appfilter.xml, drawn from their resources.
 */
class IconPacks(private val context: Context) {

    data class Pack(val pkg: String, val label: String, val icon: Drawable?)

    class Loaded(
        val pkg: String,
        val res: Resources,
        /** "pkg/activity" and bare "pkg" -> drawable name */
        val filter: Map<String, String>,
        val backs: List<String>,
        val mask: String?,
        val upon: String?,
        val scale: Float,
    ) {
        val drawableCount get() = filter.values.toSet().size
        fun drawableFor(c: ComponentName): String? = filter["${c.packageName}/${c.className}"] ?: filter[c.packageName]
    }

    private val loaded = ConcurrentHashMap<String, Loaded>()

    fun installed(): List<Pack> {
        val pm = context.packageManager
        val seen = LinkedHashMap<String, Pack>()
        for (action in ACTIONS) {
            val intent = Intent(action)
            for (ri in pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)) {
                val pkg = ri.activityInfo.packageName
                if (pkg == context.packageName || pkg in seen) continue
                val ai = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
                seen[pkg] = Pack(pkg, pm.getApplicationLabel(ai).toString(), runCatching { pm.getApplicationIcon(ai) }.getOrNull())
            }
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }

    fun load(pkg: String): Loaded? = loaded[pkg] ?: runCatching { parse(pkg) }.getOrNull()?.also { loaded[pkg] = it }

    private fun parse(pkg: String): Loaded {
        val res = context.packageManager.getResourcesForApplication(pkg)
        val parser: XmlPullParser = res.getIdentifier("appfilter", "xml", pkg).takeIf { it != 0 }?.let { res.getXml(it) }
            ?: XmlPullParserFactory.newInstance().newPullParser().also {
                it.setInput(res.assets.open("appfilter.xml"), "UTF-8")
            }
        val filter = HashMap<String, String>()
        val backs = ArrayList<String>()
        var mask: String? = null
        var upon: String? = null
        var scale = 1f
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "item" -> {
                        val comp = parser.attr("component")
                        val drawable = parser.attr("drawable")
                        if (comp != null && drawable != null) {
                            COMPONENT.find(comp)?.let { m ->
                                val p = m.groupValues[1]
                                var a = m.groupValues[2]
                                if (a.startsWith(".")) a = p + a
                                filter.putIfAbsent("$p/$a", drawable)
                                filter.putIfAbsent(p, drawable)
                            }
                        }
                    }
                    "iconback" -> backs += parser.imgAttrs()
                    "iconmask" -> mask = parser.imgAttrs().firstOrNull()
                    "iconupon" -> upon = parser.imgAttrs().firstOrNull()
                    "scale" -> scale = parser.attr("factor")?.toFloatOrNull() ?: 1f
                }
            }
            event = parser.next()
        }
        return Loaded(pkg, res, filter, backs, mask, upon, scale)
    }

    private fun XmlPullParser.attr(name: String): String? = getAttributeValue(null, name)
    private fun XmlPullParser.imgAttrs(): List<String> =
        (0 until attributeCount).filter { getAttributeName(it).startsWith("img") }.map { getAttributeValue(it) }

    fun drawable(pack: Loaded, name: String): Drawable? {
        val id = pack.res.getIdentifier(name, "drawable", pack.pkg)
        if (id == 0) return null
        return runCatching { pack.res.getDrawableForDensity(id, DisplayMetrics.DENSITY_XXXHIGH, null) }.getOrNull()
    }

    /** The pack's icon for this app, fitted onto the 192 px canvas, or null when the pack has none. */
    fun icon(pack: Loaded, component: ComponentName, size: Int): Bitmap? =
        pack.drawableFor(component)?.let { drawable(pack, it) }?.let { fit(it, size) }

    /** Packs' own way of covering apps they don't know: back + shrunken original icon, masked, plus an overlay. */
    fun fallback(pack: Loaded, original: Drawable, size: Int): Bitmap? {
        val back = pack.backs.firstOrNull()?.let { drawable(pack, it) } ?: return null
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        back.setBounds(0, 0, size, size); back.draw(c)
        val inner = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val ic = Canvas(inner)
        val s = (size * pack.scale).toInt()
        val off = (size - s) / 2
        original.setBounds(off, off, off + s, off + s); original.draw(ic)
        pack.mask?.let { drawable(pack, it) }?.let { m ->
            val mb = Glyphs.render(m, size)
            ic.drawBitmap(mb, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
        }
        c.drawBitmap(inner, 0f, 0f, null)
        pack.upon?.let { drawable(pack, it) }?.let { u -> u.setBounds(0, 0, size, size); u.draw(c) }
        return out
    }

    companion object {
        private val ACTIONS = listOf(
            "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.anddoes.launcher.THEME",
            "com.teslacoilsw.launcher.THEME", "com.gau.go.launcherex.theme", "com.fede.launcher.THEME_ICONPACK",
            "ch.deletescape.lawnchair.ICONPACK", "net.oneplus.launcher.icons.ACTION_PICK_ICON",
            "org.adw.ActivityStarter.THEMES", "com.dlto.atom.launcher.THEME",
        )
        private val COMPONENT = Regex("""ComponentInfo\{([^/}]+)/([^}]+)\}""")

        /** Draw a drawable centred on a square canvas, keeping its aspect ratio. */
        fun fit(d: Drawable, size: Int): Bitmap {
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val w = d.intrinsicWidth.takeIf { it > 0 } ?: size
            val h = d.intrinsicHeight.takeIf { it > 0 } ?: size
            val k = minOf(size.toFloat() / w, size.toFloat() / h)
            val dw = (w * k).toInt(); val dh = (h * k).toInt()
            val r = Rect((size - dw) / 2, (size - dh) / 2, (size + dw) / 2, (size + dh) / 2)
            d.bounds = r
            d.draw(Canvas(out))
            return out
        }
    }
}
