package com.abezb.thirukuraldaily.rendering

import android.content.Context
import android.graphics.*
import android.util.LruCache
import com.abezb.thirukuraldaily.data.model.KuralModel
import com.abezb.thirukuraldaily.preferences.UserPreferences
import com.abezb.thirukuraldaily.preferences.commentaryById
import com.abezb.thirukuraldaily.preferences.getCommentaryText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Enterprise-grade widget rendering engine.
 *
 * Solves Android's RemoteViews custom-font limitation by rasterizing the entire
 * Kural card — including multiple commentaries stacked vertically — onto a [Bitmap].
 *
 * Design goals:
 *  - Zero clipping: full height is measured before canvas allocation.
 *  - Multi-commentary: renders any number of selected commentaries in order.
 *  - Custom Tamil fonts via [FontManager] LruCache.
 *  - XXHDPI (3×) render density for crisp display on all screens.
 *  - Two-tier cache: in-process [LruCache] → file cache keyed by content hash.
 *  - Background-thread only ([Dispatchers.Default] applied internally).
 */
object WidgetBitmapRenderer {

    // ── Constants ─────────────────────────────────────────────────────────────

    private const val WIDGET_WIDTH_DP  = 320
    private const val DENSITY_SCALE   = 3.0f       // XXHDPI — crisp on all screens
    private const val PADDING_DP      = 20
    private const val CORNER_RADIUS_DP = 22f
    private const val DIVIDER_HEIGHT_DP = 1f
    private const val CACHE_DIR_NAME  = "widget_bitmaps"

    private val memoryCache = LruCache<String, Bitmap>(4)

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Returns a [Bitmap] for the given [kural] and [prefs].
     * Memory cache → file cache → fresh render.
     */
    suspend fun getOrRender(
        context: Context,
        kural: KuralModel,
        prefs: UserPreferences,
        widthDp: Int = WIDGET_WIDTH_DP,
        maxBodyHeightDp: Int = 0,
        includeChrome: Boolean = true
    ): Bitmap = withContext(Dispatchers.Default) {
        val key = buildCacheKey(kural.id, prefs, widthDp, maxBodyHeightDp, includeChrome)

        memoryCache.get(key)?.let { return@withContext it }

        val cacheFile = getCacheFile(context, key)
        if (cacheFile.exists()) {
            BitmapFactory.decodeFile(cacheFile.absolutePath)?.let { bmp ->
                cacheFile.setLastModified(System.currentTimeMillis())
                memoryCache.put(key, bmp)
                return@withContext bmp
            }
        }

        val theme    = ThemeManager.getTheme(prefs.themeId)
        val typeface = FontManager.getTypeface(context, prefs.fontId)
        val bitmap   = renderKuralBitmap(kural, prefs, theme, typeface, widthDp, maxBodyHeightDp, includeChrome)

        memoryCache.put(key, bitmap)
        saveBitmapToFile(bitmap, cacheFile)
        bitmap
    }

    /** Removes all cached bitmaps (call after any preference change). */
    fun invalidateCache(context: Context) {
        memoryCache.evictAll()
        getCacheDir(context).listFiles()?.forEach { it.delete() }
    }

    /** Removes the cached bitmap for a specific kural + prefs combination. */
    fun invalidateEntry(context: Context, kuralId: Int, prefs: UserPreferences) {
        val key = buildCacheKey(kuralId, prefs)
        memoryCache.remove(key)
        getCacheFile(context, key).takeIf { it.exists() }?.delete()
    }

    /**
     * Renders (or retrieves from cache) the full-resolution bitmap and returns its
     * cached [File] so [KuralWidgetProvider] can serve it via FileProvider URI
     * without hitting the 1 MB Binder bitmap limit (zero pixelation at any font size).
     */
    suspend fun getOrRenderFile(
        context: Context,
        kural: KuralModel,
        prefs: UserPreferences,
        widthDp: Int = WIDGET_WIDTH_DP,
        maxBodyHeightDp: Int = 0,
        includeChrome: Boolean = false
    ): File = withContext(Dispatchers.Default) {
        val key = buildCacheKey(kural.id, prefs, widthDp, maxBodyHeightDp, includeChrome)
        val cacheFile = getCacheFile(context, key)
        if (!cacheFile.exists() || cacheFile.length() == 0L) {
            val bitmap = getOrRender(context, kural, prefs, widthDp, maxBodyHeightDp, includeChrome)
            saveBitmapToFile(bitmap, cacheFile)
        } else {
            cacheFile.setLastModified(System.currentTimeMillis())
        }
        cacheFile
    }

    /**
     * Ensures a [Bitmap] fits safely under Android's ~1 MB Binder IPC limit
     * for [android.widget.RemoteViews.setImageViewBitmap] fallback.
     */
    fun scaleForRemoteViews(bitmap: Bitmap, maxBytes: Int = 900_000): Bitmap {
        val currentBytes = bitmap.allocationByteCount
        if (currentBytes <= maxBytes || currentBytes <= 0) return bitmap
        val ratio = kotlin.math.sqrt(maxBytes.toDouble() / currentBytes.toDouble()).toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    // ── Rendering core ────────────────────────────────────────────────────────

    private fun renderKuralBitmap(
        kural: KuralModel,
        prefs: UserPreferences,
        theme: WidgetTheme,
        typeface: Typeface,
        widthDp: Int = WIDGET_WIDTH_DP,
        maxBodyHeightDp: Int = 0,
        includeChrome: Boolean = true
    ): Bitmap {
        val d         = DENSITY_SCALE
        val padPx     = if (includeChrome) (PADDING_DP * d).toInt() else 0
        val widthPx   = ((if (includeChrome) widthDp.coerceAtLeast(WIDGET_WIDTH_DP) else (widthDp - PADDING_DP * 2).coerceAtLeast(260)) * d).toInt()
        val cornerPx  = CORNER_RADIUS_DP * d
        val divPx     = DIVIDER_HEIGHT_DP * d

        // ── Paints ─────────────────────────────────────────────────────────────

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color    = theme.accentColor
            textSize = 12f * d
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        val paalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color    = theme.accentColor
            textSize = 11f * d
            alpha    = 200
        }
        val kuralPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color    = theme.primaryTextColor
            textSize = prefs.fontSize * d
            setTypeface(typeface)
        }
        val commentaryLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color    = theme.accentColor
            textSize = 10f * d
            setTypeface(Typeface.DEFAULT_BOLD)
            alpha    = 200
        }
        val commentaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color    = theme.secondaryTextColor
            textSize = prefs.explanationFontSize * d
            setTypeface(typeface)
        }
        val englishTypeface = when (prefs.englishFontId) {
            "sans_light"  -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            "serif"       -> Typeface.create("serif", Typeface.NORMAL)
            "sans_medium" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "mono"        -> Typeface.MONOSPACE
            "tamil_font"  -> typeface
            else          -> Typeface.DEFAULT
        }
        val englishCommentaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color    = theme.secondaryTextColor
            textSize = prefs.explanationFontSize * d
            setTypeface(englishTypeface)
            letterSpacing = if (prefs.englishFontId in listOf("sans_light", "serif", "sans_medium")) 0.015f else 0f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color       = theme.dividerColor
            strokeWidth = divPx
        }

        // ── Resolve commentaries ───────────────────────────────────────────────

        data class CommentaryBlock(
            val id: String,
            val label: String,
            val lines: List<String>
        )

        val contentWidth = widthPx - 2 * padPx

        // Strictly 2 lines (4 seers on line 1, 3 seers on line 2).
        // For big kurals, scale font size down uniformly so both lines fit cleanly without wrapping.
        val minKuralSizePx = 6f * d
        val line1 = kural.kuralLine1.trim()
        val line2 = kural.kuralLine2.trim()
        while ((kuralPaint.measureText(line1) > contentWidth || kuralPaint.measureText(line2) > contentWidth) &&
            kuralPaint.textSize > minKuralSizePx
        ) {
            kuralPaint.textSize = (kuralPaint.textSize * 0.94f).coerceAtLeast(minKuralSizePx)
        }

        val kuralLines = listOf(line1, line2).filter { it.isNotEmpty() }

        fun paintForCommentary(id: String): Paint =
            if (id == "couplet") englishCommentaryPaint else commentaryPaint

        fun buildCommentaryBlocks(): List<CommentaryBlock> = prefs.selectedCommentaries
            .mapNotNull { id ->
                val text = kural.getCommentaryText(id)
                if (text.isBlank()) null
                else {
                    val label = commentaryById(id)?.label ?: id
                    val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
                    CommentaryBlock(id, label, greedyWrap(words, paintForCommentary(id), contentWidth))
                }
            }

        var commentaryBlocks = buildCommentaryBlocks()

        var blockGap = 12 * d
        var lineGap = 2 * d
        val maxHeightPx = if (maxBodyHeightDp > 0) (maxBodyHeightDp * d).toInt() else Int.MAX_VALUE
        val headerBandH = 44 * d

        fun measureTotalHeight(): Float {
            val lH = kuralPaint.descent() - kuralPaint.ascent()
            val lblH = commentaryLabelPaint.descent() - commentaryLabelPaint.ascent()
            var h = if (includeChrome) headerBandH + divPx + 10 * d else (4 * d)
            h += kuralLines.size * (lH + lineGap)
            for ((i, block) in commentaryBlocks.withIndex()) {
                val p = paintForCommentary(block.id)
                val cLH = p.descent() - p.ascent()
                h += blockGap
                h += lblH + 4 * d
                h += block.lines.size * (cLH + lineGap)
                if (i < commentaryBlocks.lastIndex) {
                    h += 8 * d + divPx
                }
            }
            if (includeChrome) h += 14 * d
            return h
        }

        // Fit vertically into the launcher's widget height so ImageView NEVER shrinks width
        val minCommentaryPx = 8.5f * d
        var totalHeight = measureTotalHeight()
        while (totalHeight > maxHeightPx && commentaryPaint.textSize > minCommentaryPx) {
            commentaryPaint.textSize = (commentaryPaint.textSize * 0.90f).coerceAtLeast(minCommentaryPx)
            englishCommentaryPaint.textSize = commentaryPaint.textSize
            commentaryLabelPaint.textSize = (commentaryLabelPaint.textSize * 0.92f).coerceAtLeast(8f * d)
            blockGap = (blockGap * 0.85f).coerceAtLeast(6 * d)
            lineGap = (lineGap * 0.85f).coerceAtLeast(1 * d)
            commentaryBlocks = buildCommentaryBlocks()
            totalHeight = measureTotalHeight()
        }

        val lineH           = kuralPaint.descent() - kuralPaint.ascent()
        val labelH          = commentaryLabelPaint.descent() - commentaryLabelPaint.ascent()

        val heightPx = totalHeight.toInt()
            .coerceAtMost(maxHeightPx)
            .coerceAtLeast(if (includeChrome) 200 else 80)

        // ── Canvas draw ────────────────────────────────────────────────────────

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        var y = if (includeChrome) padPx.toFloat() else 0f

        if (includeChrome) {
            // Background card
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ThemeManager.themedBackground(theme)
            }
            canvas.drawRoundRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), cornerPx, cornerPx, bgPaint)

            // Header: "குறள் 42"  +  "அறத்துப்பால்" — vertically centered in 44dp header band
            val headerBaseline = (headerBandH - headerPaint.ascent() - headerPaint.descent()) / 2f
            canvas.drawText("குறள் ${kural.id}", padPx.toFloat(), headerBaseline, headerPaint)
            val paalX = padPx + headerPaint.measureText("குறள் ${kural.id}") + 12 * d
            val paalBaseline = (headerBandH - paalPaint.ascent() - paalPaint.descent()) / 2f
            canvas.drawText(kural.headerString(), paalX, paalBaseline, paalPaint)

            // Main divider
            y = headerBandH
            canvas.drawLine(padPx.toFloat(), y, (widthPx - padPx).toFloat(), y, dividerPaint)
            y += divPx + 10 * d
        }

        // Kural couplet (custom Tamil font)
        y -= kuralPaint.ascent()
        for (line in kuralLines) {
            canvas.drawText(line, padPx.toFloat(), y, kuralPaint)
            y += lineH + 2 * d
        }
        y += kuralPaint.ascent()

        // Commentaries stacked vertically
        for ((i, block) in commentaryBlocks.withIndex()) {
            y += blockGap     // gap before this block
            if (y + labelH > heightPx) break

            // Always show commentary/author header label (e.g. "கலைஞர் உரை:" / "English Couplet:")
            y -= commentaryLabelPaint.ascent()
            canvas.drawText(block.label + ":", padPx.toFloat(), y, commentaryLabelPaint)
            y += labelH + 4 * d
            y += commentaryLabelPaint.ascent()

            // Commentary text (justified except the last line of the block)
            val cPaint = paintForCommentary(block.id)
            val cLineH = cPaint.descent() - cPaint.ascent()
            y -= cPaint.ascent()
            for ((lineIdx, line) in block.lines.withIndex()) {
                if (y + cPaint.descent() > heightPx) break
                val isLastLine = lineIdx == block.lines.lastIndex
                if (isLastLine) {
                    canvas.drawText(line, padPx.toFloat(), y, cPaint)
                } else {
                    drawJustifiedLine(canvas, line, padPx.toFloat(), y, contentWidth.toFloat(), cPaint)
                }
                y += cLineH + lineGap
            }
            y += cPaint.ascent()

            // Thin separator between commentaries (but not after the last one)
            if (i < commentaryBlocks.lastIndex && y + 8 * d + divPx < heightPx) {
                y += 8 * d
                canvas.drawLine(
                    (padPx + 20 * d), y,
                    (widthPx - padPx - 20 * d).toFloat(), y,
                    dividerPaint.also { it.alpha = 80 }
                )
                y += divPx
            }
        }

        return bitmap
    }

    // ── Text wrapping & justification ─────────────────────────────────────────

    private fun drawJustifiedLine(
        canvas: Canvas,
        line: String,
        startX: Float,
        y: Float,
        maxWidth: Float,
        paint: Paint
    ) {
        val words = line.trim().split(" ").filter { it.isNotEmpty() }
        if (words.size <= 1) {
            canvas.drawText(line, startX, y, paint)
            return
        }
        val wordsWidth = words.sumOf { paint.measureText(it).toDouble() }.toFloat()
        val extraSpace = maxWidth - wordsWidth
        if (extraSpace <= 0f || extraSpace > maxWidth * 0.35f) {
            canvas.drawText(line, startX, y, paint)
            return
        }
        val gap = extraSpace / (words.size - 1)
        var x = startX
        for (word in words) {
            canvas.drawText(word, x, y, paint)
            x += paint.measureText(word) + gap
        }
    }

    private fun balanceWrapText(text: String, paint: Paint, maxWidthPx: Int): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.split(" ").filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        if (words.size == 1) return words

        // Check if fits in one line
        if (paint.measureText(text) <= maxWidthPx) return listOf(text)

        // Try 2 lines
        val best2Lines = findBalancedLines(words, paint, maxWidthPx, 2)
        if (best2Lines != null) return best2Lines

        // Try 3 lines
        val best3Lines = findBalancedLines(words, paint, maxWidthPx, 3)
        if (best3Lines != null) return best3Lines

        // Fallback to greedy
        return greedyWrap(words, paint, maxWidthPx)
    }

    private fun findBalancedLines(words: List<String>, paint: Paint, maxWidthPx: Int, numLines: Int): List<String>? {
        if (numLines == 2) {
            var bestVariance = Float.MAX_VALUE
            var bestSplit: List<String>? = null
            for (i in 1 until words.size) {
                val line1 = words.take(i).joinToString(" ")
                val line2 = words.drop(i).joinToString(" ")
                val w1 = paint.measureText(line1)
                val w2 = paint.measureText(line2)

                if (w1 <= maxWidthPx && w2 <= maxWidthPx) {
                    val variance = Math.abs(w1 - w2)
                    if (variance < bestVariance) {
                        bestVariance = variance
                        bestSplit = listOf(line1, line2)
                    }
                }
            }
            return bestSplit
        }
        if (numLines == 3 && words.size >= 3) {
            var bestVariance = Float.MAX_VALUE
            var bestSplit: List<String>? = null
            for (i in 1 until words.size - 1) {
                for (j in i + 1 until words.size) {
                    val line1 = words.take(i).joinToString(" ")
                    val line2 = words.subList(i, j).joinToString(" ")
                    val line3 = words.drop(j).joinToString(" ")
                    val w1 = paint.measureText(line1)
                    val w2 = paint.measureText(line2)
                    val w3 = paint.measureText(line3)

                    if (w1 <= maxWidthPx && w2 <= maxWidthPx && w3 <= maxWidthPx) {
                        val mean = (w1 + w2 + w3) / 3
                        val variance = Math.abs(w1 - mean) + Math.abs(w2 - mean) + Math.abs(w3 - mean)
                        if (variance < bestVariance) {
                            bestVariance = variance
                            bestSplit = listOf(line1, line2, line3)
                        }
                    }
                }
            }
            return bestSplit
        }
        return null
    }

    private fun greedyWrap(words: List<String>, paint: Paint, maxWidthPx: Int): List<String> {
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val test = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(test) <= maxWidthPx) {
                current = StringBuilder(test)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines.ifEmpty { listOf(words.joinToString(" ")) }
    }

    // ── Cache helpers ─────────────────────────────────────────────────────────

    private fun buildCacheKey(
        kuralId: Int,
        prefs: UserPreferences,
        widthDp: Int = WIDGET_WIDTH_DP,
        maxBodyHeightDp: Int = 0,
        includeChrome: Boolean = true
    ): String {
        val commentaryKey = prefs.selectedCommentaries.joinToString("-")
        val chromeTag = if (includeChrome) "full" else "body"
        return "${kuralId}_${chromeTag}_${widthDp}_${maxBodyHeightDp}_${prefs.fontId}_${prefs.englishFontId}_${prefs.themeId}_${prefs.fontSize.toInt()}" +
               "_${prefs.explanationFontSize.toInt()}_${(prefs.widgetOpacity * 100).toInt()}_$commentaryKey"
    }

    private fun getCacheDir(context: Context): File =
        File(context.cacheDir, CACHE_DIR_NAME).also { it.mkdirs() }

    private fun getCacheFile(context: Context, key: String): File =
        File(getCacheDir(context), "$key.png")

    private fun saveBitmapToFile(bitmap: Bitmap, file: File) {
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            pruneCache(file.parentFile, keepFileName = file.name, maxFiles = 8)
        } catch (e: Exception) {
            android.util.Log.w("BitmapRenderer", "Cache write failed: ${e.message}")
        }
    }

    /** Keeps only the newest [maxFiles] cached bitmaps so cache never grows unboundedly. */
    private fun pruneCache(cacheDir: File?, keepFileName: String, maxFiles: Int) {
        val files = cacheDir?.listFiles { f -> f.isFile && f.name.endsWith(".png") } ?: return
        if (files.size <= maxFiles) return
        files
            .filter { it.name != keepFileName }
            .sortedByDescending { it.lastModified() }
            .drop((maxFiles - 1).coerceAtLeast(0))
            .forEach { it.delete() }
    }
}
