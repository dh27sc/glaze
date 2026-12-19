package dev.glaze.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.DisplayMetrics
import com.caverock.androidsvg.RenderOptions
import com.caverock.androidsvg.SVG
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * White glyphs on a transparent 512 px canvas, from the bundled libraries (see make_bundle.py):
 * Simple Icons brand logos (matched by app label), Arcticons line icons (matched by package),
 * the app's own monochrome layer, or a monogram.
 */
class Glyphs(private val context: Context) {

    private val siIndex: Map<String, String> by lazy { readIndex("si_index.tsv") }
    private val arcIndex: Map<String, String> by lazy { readIndex("arc_index.tsv") }
    private val siSlugs: List<String> by lazy { siIndex.values.distinct().sorted() }

    private fun readIndex(name: String): Map<String, String> =
        runCatching {
            context.assets.open(name).bufferedReader().useLines { lines ->
                lines.mapNotNull { it.split('\t').takeIf { p -> p.size == 2 }?.let { p -> p[0] to p[1] } }.toMap()
            }
        }.getOrDefault(emptyMap())

    // ---- Simple Icons -------------------------------------------------------------------------

    fun simpleIconSlug(label: String): String? = siIndex[normalise(label)]

    /** Brand logo matching the label; wordmarks (very wide) are skipped as they turn into tiny text. */
    fun simpleIcon(label: String): Bitmap? =
        simpleIconSlug(label)?.let { simpleIconBySlug(it) }?.takeUnless { isWordmark(it) }

    fun simpleIconBySlug(slug: String): Bitmap? = renderAsset("si/$slug.svg")

    fun searchSimpleIcons(query: String, limit: Int = 40): List<String> {
        val q = normalise(query)
        if (q.length < 2) return emptyList()
        val hits = LinkedHashSet<String>()
        siSlugs.filter { it.startsWith(q) }.forEach(hits::add)
        siIndex.entries.filter { it.key.startsWith(q) }.map { it.value }.forEach(hits::add)
        siSlugs.filter { it.contains(q) }.forEach(hits::add)
        siIndex.entries.filter { it.key.contains(q) }.map { it.value }.forEach(hits::add)
        return hits.take(limit)
    }

    private fun isWordmark(b: Bitmap): Boolean {
        val box = alphaBounds(b) ?: return true
        return max(box.width(), box.height()) > MAX_ASPECT * min(box.width(), box.height())
    }

    // ---- Arcticons ----------------------------------------------------------------------------

    fun arcticonName(pkg: String, activity: String): String? = arcIndex["$pkg/$activity"] ?: arcIndex[pkg]

    fun arcticon(pkg: String, activity: String, glyphBox: Float): Bitmap? =
        arcticonName(pkg, activity)?.let { arcticonByName(it, glyphBox) }

    /**
     * Line icon with its strokes scaled so they end up LINE_WIDTH px wide on the finished icon,
     * however much composing shrinks the glyph.
     */
    fun arcticonByName(name: String, glyphBox: Float): Bitmap? = try {
        val text = context.assets.open("arc/$name.svg").bufferedReader().use { it.readText() }
        val first = render(SVG.getFromString(text))
        val box = alphaBounds(first) ?: return first
        val units = Regex("""viewBox="[-\d.]+ [-\d.]+ ([\d.]+)""").find(text)?.groupValues?.get(1)?.toFloat() ?: 48f
        val base = STROKE.find(text)?.groupValues?.get(2)?.toFloat() ?: 1f
        val finalPxPerUnit = glyphScale(box, glyphBox) * RENDER / units
        val k = LINE_WIDTH / (base * finalPxPerUnit)
        render(SVG.getFromString(STROKE.replace(text) { m ->
            m.groupValues[1] + "%.3f".format(java.util.Locale.US, m.groupValues[2].toFloat() * k)
        }))
    } catch (e: Exception) {
        null
    }

    // ---- From the app itself ------------------------------------------------------------------

    /** The app's monochrome (themed icon) layer, straight from its own resources. */
    fun monochrome(pkg: String, activityIcon: Int): Bitmap? = try {
        val pm = context.packageManager
        val ai = pm.getApplicationInfo(pkg, 0)
        val res = pm.getResourcesForApplication(ai)
        listOf(activityIcon, ai.icon).filter { it != 0 }.distinct().firstNotNullOfOrNull { id ->
            val d = res.getDrawableForDensity(id, DisplayMetrics.DENSITY_XXXHIGH, null)
            (d as? AdaptiveIconDrawable)?.monochrome?.let { white(render(it)) }
        }
    } catch (e: Exception) {
        null
    }

    fun monogramText(label: String): String {
        val words = Regex("[A-Za-z0-9]+").findAll(label).map { it.value }.toList()
        return when {
            words.size >= 2 -> "${words[0][0]}${words[1][0]}".uppercase()
            words.isNotEmpty() -> words[0].take(2).replaceFirstChar { it.uppercase() }
            else -> label.take(1).ifEmpty { "?" }
        }
    }

    fun monogram(text: String): Bitmap {
        val b = Bitmap.createBitmap(RENDER, RENDER, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = RENDER * (if (text.length > 2) 0.5f else 0.7f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val bounds = Rect().also { p.getTextBounds(text, 0, text.length, it) }
        Canvas(b).drawText(text, RENDER / 2f, RENDER / 2f - bounds.exactCenterY(), p)
        return b
    }

    // ---- helpers ------------------------------------------------------------------------------

    private fun renderAsset(asset: String): Bitmap? = try {
        render(SVG.getFromAsset(context.assets, asset))
    } catch (e: Exception) {
        null
    }

    private fun render(svg: SVG): Bitmap {
        val b = Bitmap.createBitmap(RENDER, RENDER, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(b), RenderOptions().viewPort(0f, 0f, RENDER.toFloat(), RENDER.toFloat()))
        return b
    }

    companion object {
        const val RENDER = 512
        private const val LINE_WIDTH = 6f   // px on the finished 192 px icon
        private const val MAX_ASPECT = 1.8f
        private val STROKE = Regex("""(stroke-width\s*[:=]\s*"?)([\d.]+)""")

        fun normalise(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")

        fun render(d: Drawable, size: Int = RENDER): Bitmap {
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, size, size)
            d.draw(Canvas(b))
            return b
        }

        /** Keep the shape (alpha), paint it white. */
        fun white(src: Bitmap): Bitmap {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawBitmap(src, 0f, 0f, null)
            c.drawColor(Color.WHITE, PorterDuff.Mode.SRC_IN)
            return out
        }

        /** Scale for a glyph with this content box: sized by area, capped so wide glyphs don't overflow. */
        fun glyphScale(box: Rect, glyphBox: Float): Float {
            val w = box.width().toFloat()
            val h = box.height().toFloat()
            return min(glyphBox / sqrt(w * h), glyphBox * 1.3f / max(w, h))
        }

        fun alphaBounds(b: Bitmap): Rect? {
            val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
            var l = b.width; var t = b.height; var r = -1; var btm = -1
            for (y in 0 until b.height) for (x in 0 until b.width) {
                if ((px[y * b.width + x] ushr 24) > 8) {
                    if (x < l) l = x; if (x > r) r = x
                    if (y < t) t = y; if (y > btm) btm = y
                }
            }
            return if (r < 0) null else Rect(l, t, r + 1, btm + 1)
        }
    }
}
