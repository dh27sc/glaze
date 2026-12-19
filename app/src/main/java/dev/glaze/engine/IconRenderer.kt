package dev.glaze.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import dev.glaze.model.IconSource
import dev.glaze.model.Override
import dev.glaze.model.ThemeSpec
import dev.glaze.model.TileShape
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** Draws the 192 px icons, tiles, live-clock layers and preview images a theme is made of. */
class IconRenderer(private val apps: Apps, private val glyphs: Glyphs, private val packs: IconPacks) {

    data class Candidate(val label: String, val detail: String, val override: Override?, val bitmap: Bitmap)

    private val tiles = ConcurrentHashMap<String, Bitmap>()

    // ---- tiles --------------------------------------------------------------------------------

    fun tile(spec: ThemeSpec): Bitmap = tiles.getOrPut(spec.tileKey()) { drawTile(spec.shape, spec.tileColor, spec.gradient) }

    fun shapePath(shape: TileShape, size: Float = SIZE.toFloat(), inset: Float = TILE_INSET): Path {
        val p = Path()
        val r = (size - 2 * inset) / 2f
        val cx = size / 2f
        when (shape) {
            TileShape.CIRCLE -> p.addCircle(cx, cx, r, Path.Direction.CW)
            TileShape.ROUNDED -> p.addRoundRect(RectF(inset, inset, size - inset, size - inset), r * 0.46f, r * 0.46f, Path.Direction.CW)
            TileShape.SQUIRCLE -> {
                // superellipse |x|^n + |y|^n = 1, the continuous-corner look of Honor's own tiles
                val n = 4.6
                val steps = 720
                for (i in 0..steps) {
                    val t = 2 * Math.PI * i / steps
                    val c = cos(t); val s = sin(t)
                    val x = sign(c) * abs(c).pow(2 / n) * r + cx
                    val y = sign(s) * abs(s).pow(2 / n) * r + cx
                    if (i == 0) p.moveTo(x.toFloat(), y.toFloat()) else p.lineTo(x.toFloat(), y.toFloat())
                }
                p.close()
            }
        }
        return p
    }

    private fun drawTile(shape: TileShape, color: Int, gradient: Boolean): Bitmap {
        val scale = 4
        val big = Bitmap.createBitmap(SIZE * scale, SIZE * scale, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (gradient) {
                shader = LinearGradient(0f, 0f, 0f, big.height.toFloat(), blend(color, Color.WHITE, 0.09f), blend(color, Color.BLACK, 0.10f), Shader.TileMode.CLAMP)
            } else this.color = color
        }
        Canvas(big).drawPath(shapePath(shape, big.width.toFloat(), TILE_INSET * scale), paint)
        return Bitmap.createScaledBitmap(big, SIZE, SIZE, true)
    }

    /** Opaque where the tile is: Honor cuts unmapped apps' icons to this shape. */
    fun mask(tile: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(tile.width, tile.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(tile, 0f, 0f, null)
        c.drawColor(Color.BLACK, PorterDuff.Mode.SRC_IN)
        return out
    }

    // ---- icons --------------------------------------------------------------------------------

    fun icon(spec: ThemeSpec, app: AppEntry): Bitmap {
        val ov = spec.overrides[app.pkg]
        val box = spec.glyphBox().toFloat()
        return when (ov?.kind) {
            "si" -> glyphs.simpleIconBySlug(ov.value)?.let { onTile(spec, it) }
            "arc" -> glyphs.arcticonByName(ov.value, box)?.let { onTile(spec, it) }
            "mono" -> glyphs.monochrome(app.pkg, app.iconRes)?.let { onTile(spec, it) }
            "monogram" -> onTile(spec, glyphs.monogram(ov.value.ifBlank { glyphs.monogramText(app.label) }))
            "original" -> originalOnTile(spec, app)
            "pack" -> spec.iconPack?.let { packs.load(it) }?.let { p -> packs.drawable(p, ov.value)?.let { IconPacks.fit(it, SIZE) } }
            else -> null
        } ?: automatic(spec, app).second
    }

    /** What the app gets with no override, and a short name for where it came from. */
    fun automatic(spec: ThemeSpec, app: AppEntry): Pair<String, Bitmap> {
        if (spec.source == IconSource.PACK && spec.iconPack != null) {
            packs.load(spec.iconPack)?.let { pack ->
                packs.icon(pack, app.component, SIZE)?.let { return "Icon pack" to it }
                if (!spec.fillGaps) packs.fallback(pack, apps.originalIcon(app), SIZE)?.let { return "Icon pack fallback" to it }
            }
        }
        return glyphFor(spec, app).let { (how, g) -> how to onTile(spec, g) }
    }

    private fun glyphFor(spec: ThemeSpec, app: AppEntry): Pair<String, Bitmap> {
        val box = spec.glyphBox().toFloat()
        glyphs.simpleIcon(app.label)?.let { return "Brand logo" to it }
        glyphs.monochrome(app.pkg, app.iconRes)?.let { return "Monochrome" to it }
        glyphs.arcticon(app.pkg, app.activity, box)?.let { return "Arcticons" to it }
        return "Monogram" to glyphs.monogram(glyphs.monogramText(app.label))
    }

    fun onTile(spec: ThemeSpec, glyph: Bitmap): Bitmap = compose(tile(spec), glyph, spec.glyphColor(), spec.glyphBox().toFloat())

    private fun originalOnTile(spec: ThemeSpec, app: AppEntry): Bitmap {
        val out = tile(spec).copy(Bitmap.Config.ARGB_8888, true)
        val d = apps.originalIcon(app)
        val s = (SIZE * 0.56f).roundToInt()
        val off = (SIZE - s) / 2
        d.setBounds(off, off, off + s, off + s)
        d.draw(Canvas(out))
        return out
    }

    /** Every option the override sheet offers for an app, rendered. */
    fun candidates(spec: ThemeSpec, app: AppEntry): List<Candidate> {
        val box = spec.glyphBox().toFloat()
        val out = ArrayList<Candidate>()
        val (autoHow, autoBmp) = automatic(spec, app)
        out += Candidate("Automatic", autoHow, null, autoBmp)
        spec.iconPack?.let { packs.load(it) }?.let { pack ->
            pack.drawableFor(app.component)?.let { name ->
                packs.drawable(pack, name)?.let { out += Candidate("Icon pack", name, Override("pack", name), IconPacks.fit(it, SIZE)) }
            }
        }
        glyphs.simpleIconSlug(app.label)?.let { slug ->
            glyphs.simpleIconBySlug(slug)?.let { out += Candidate("Brand logo", slug, Override("si", slug), onTile(spec, it)) }
        }
        glyphs.monochrome(app.pkg, app.iconRes)?.let { out += Candidate("Monochrome", "from the app", Override("mono"), onTile(spec, it)) }
        glyphs.arcticonName(app.pkg, app.activity)?.let { name ->
            glyphs.arcticonByName(name, box)?.let { out += Candidate("Arcticons", name, Override("arc", name), onTile(spec, it)) }
        }
        val letters = glyphs.monogramText(app.label)
        out += Candidate("Monogram", letters, Override("monogram"), onTile(spec, glyphs.monogram(letters)))
        out += Candidate("Original", "on the tile", Override("original"), originalOnTile(spec, app))
        return out
    }

    /** Crop the (white) glyph to its content, size it by area and centre it on the tile in `color`. */
    fun compose(tile: Bitmap, glyph: Bitmap, color: Int, glyphBox: Float): Bitmap {
        val out = tile.copy(Bitmap.Config.ARGB_8888, true)
        val box = Glyphs.alphaBounds(glyph) ?: return out
        val scale = Glyphs.glyphScale(box, glyphBox)
        val dw = (box.width() * scale).roundToInt().coerceAtLeast(1)
        val dh = (box.height() * scale).roundToInt().coerceAtLeast(1)
        val left = (SIZE - dw) / 2
        val top = (SIZE - dh) / 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        }
        Canvas(out).drawBitmap(glyph, box, Rect(left, top, left + dw, top + dh), paint)
        return out
    }

    // ---- Settings homepage icons (120 px canvas, like Honor's) ----------------------------------

    /** Flat glyph, 60 px box, in one colour. */
    fun settingsGlyph(glyph: Bitmap, color: Int): Bitmap {
        val out = Bitmap.createBitmap(SETTINGS, SETTINGS, Bitmap.Config.ARGB_8888)
        drawGlyph(out, glyph, color, SETTINGS_GLYPH)
        return out
    }

    /** A small version of the theme's tile with the glyph on it, so Settings matches the home screen. */
    fun settingsTile(spec: ThemeSpec, glyph: Bitmap): Bitmap {
        val scale = 4
        val big = Bitmap.createBitmap(SETTINGS * scale, SETTINGS * scale, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (spec.gradient) shader = LinearGradient(0f, 0f, 0f, big.height.toFloat(), blend(spec.tileColor, Color.WHITE, 0.09f), blend(spec.tileColor, Color.BLACK, 0.10f), Shader.TileMode.CLAMP)
            else color = spec.tileColor
        }
        Canvas(big).drawPath(shapePath(spec.shape, big.width.toFloat(), 4f * scale), paint)
        val out = Bitmap.createScaledBitmap(big, SETTINGS, SETTINGS, true).copy(Bitmap.Config.ARGB_8888, true)
        drawGlyph(out, glyph, spec.glyphColor(), SETTINGS_TILE_GLYPH)
        return out
    }

    /** Fit the glyph's content into a square box (longest side = box) and centre it. */
    private fun drawGlyph(out: Bitmap, glyph: Bitmap, color: Int, boxPx: Float) {
        val box = Glyphs.alphaBounds(glyph) ?: return
        val k = boxPx / maxOf(box.width(), box.height())
        val dw = (box.width() * k).roundToInt().coerceAtLeast(1)
        val dh = (box.height() * k).roundToInt().coerceAtLeast(1)
        val left = (out.width - dw) / 2
        val top = (out.height - dh) / 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) }
        Canvas(out).drawBitmap(glyph, box, Rect(left, top, left + dw, top + dh), paint)
    }

    // ---- live clock ---------------------------------------------------------------------------

    /**
     * Layers for MagicOS's live clock (dynamic_icons/<clock pkg>/): the tile, a dial of hour marks, and
     * hour/minute/second hands pointing at 12 that the launcher rotates about the centre. Geometry
     * follows Honor's own clock layers (hands 12/8/3 px wide, 44/59/47 px long).
     */
    fun clockLayers(spec: ThemeSpec): Map<String, Bitmap> {
        val glyph = spec.glyphColor()
        val accent = spec.accentColor
        val c = SIZE / 2f
        fun layer(draw: Canvas.(Paint) -> Unit): Bitmap {
            val b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            Canvas(b).draw(Paint(Paint.ANTI_ALIAS_FLAG))
            return b
        }
        val dial = layer { p ->
            for (i in 0 until 12) {
                val a = Math.PI * 2 * i / 12
                val big = i % 3 == 0
                p.color = withAlpha(glyph, if (big) 0.55f else 0.3f)
                drawCircle(c + (62 * sin(a)).toFloat(), c - (62 * cos(a)).toFloat(), if (big) 3f else 2f, p)
            }
        }
        val hour = layer { p ->
            p.color = glyph
            drawRoundRect(RectF(c - 6f, c - 44f, c + 6f, c + 3f), 6f, 6f, p)
        }
        val minute = layer { p ->
            p.color = withAlpha(glyph, 0.78f)
            drawRoundRect(RectF(c - 4f, c - 59f, c + 4f, c + 2f), 4f, 4f, p)
        }
        val second = layer { p ->
            p.color = accent
            drawRoundRect(RectF(c - 1.5f, c - 56f, c + 1.5f, c + 10f), 1.5f, 1.5f, p)
            drawCircle(c, c, 5f, p)
            p.color = tileCentre(spec)
            drawCircle(c, c, 2.2f, p)
        }
        return mapOf(
            "ic_deskclock_background.png" to tile(spec),
            "ic_deskclock_dial.png" to dial,
            "ic_deskclock_hour.png" to hour,
            "ic_deskclock_minute.png" to minute,
            "ic_deskclock_second.png" to second,
        )
    }

    private fun tileCentre(spec: ThemeSpec) = tile(spec).getPixel(SIZE / 2, SIZE / 2)

    // ---- previews -----------------------------------------------------------------------------

    /**
     * The card the Themes app shows: a home screen's worth of this theme's icons, with labels, on the
     * phone's wallpaper (or a plain canvas when the wallpaper can't be read).
     */
    fun previewJpg(spec: ThemeSpec, icons: List<Pair<String, Bitmap>>, backdrop: Bitmap?, width: Int = 720, height: Int = 1560): ByteArray {
        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        if (backdrop != null) {
            val k = maxOf(width.toFloat() / backdrop.width, height.toFloat() / backdrop.height)
            val dw = (backdrop.width * k).roundToInt(); val dh = (backdrop.height * k).roundToInt()
            c.drawBitmap(backdrop, null, Rect((width - dw) / 2, (height - dh) / 2, (width + dw) / 2, (height + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            c.drawColor(Color.argb(60, 0, 0, 0))
        } else {
            c.drawColor(if (spec.isLightTile()) 0xFFF2F2F4.toInt() else 0xFF0E0E10.toInt())
        }
        val cols = 4
        val cell = width / (cols + 1)
        val icon = (cell * 0.66f).toInt()
        val rowH = (cell * 1.25f).toInt()
        val rows = (icons.size + cols - 1) / cols
        val top = (height - rows * rowH) / 2
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (backdrop != null || !spec.isLightTile()) Color.WHITE else 0xFF1C1C1E.toInt()
            textSize = cell * 0.13f
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            if (backdrop != null) setShadowLayer(6f, 0f, 1f, Color.argb(150, 0, 0, 0))
        }
        icons.forEachIndexed { i, (name, ic) ->
            val x = cell / 2 + (i % cols) * cell + (cell - icon) / 2
            val y = top + (i / cols) * rowH
            c.drawBitmap(ic, null, Rect(x, y, x + icon, y + icon), paint)
            val text = if (name.length > 11) name.take(10) + "…" else name
            c.drawText(text, x + icon / 2f, y + icon + cell * 0.2f, label)
        }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }

    /** A wallpaper as the theme carries it: JPEG, no larger than 2400 px on the long side. */
    fun wallpaperJpg(src: Bitmap): ByteArray {
        val k = minOf(1f, 2400f / maxOf(src.width, src.height))
        val b = if (k < 1f) Bitmap.createScaledBitmap(src, (src.width * k).roundToInt(), (src.height * k).roundToInt(), true) else src
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
    }

    /** Centre-cropped 720×1560 card of an image, for the lock-screen preview. */
    fun coverJpg(src: Bitmap, width: Int = 720, height: Int = 1560): ByteArray {
        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val k = maxOf(width.toFloat() / src.width, height.toFloat() / src.height)
        val dw = (src.width * k).roundToInt(); val dh = (src.height * k).roundToInt()
        Canvas(b).drawBitmap(src, null, Rect((width - dw) / 2, (height - dh) / 2, (width + dw) / 2, (height + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }

    companion object {
        const val SIZE = 192
        const val TILE_INSET = 8f   // 176 px tile on the 192 px canvas, like Honor's
        const val SETTINGS = 120            // Honor's Settings homepage icon canvas
        const val SETTINGS_GLYPH = 60f      // flat glyph box on it (Dark Winds' geometry)
        const val SETTINGS_TILE_GLYPH = 54f // glyph box when drawn on a small tile

        fun blend(a: Int, b: Int, t: Float): Int = Color.argb(
            255,
            (Color.red(a) + (Color.red(b) - Color.red(a)) * t).roundToInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * t).roundToInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).roundToInt(),
        )

        fun withAlpha(c: Int, a: Float) = Color.argb((a * 255).roundToInt(), Color.red(c), Color.green(c), Color.blue(c))

        fun png(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}
