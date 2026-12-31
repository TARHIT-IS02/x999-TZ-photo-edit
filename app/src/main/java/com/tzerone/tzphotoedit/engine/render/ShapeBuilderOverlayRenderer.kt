package com.tzerone.tzphotoedit.engine.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/**
 * Adobe Illustrator-exact Shape Builder highlight & drag trail renderer.
 * Draws in WORLD coordinates while scaling the BitmapShader and stroke widths by [viewScale]
 * so the ultra-fine micro-dot stipple, crisp red selection outline, and dashed trail stay
 * identically tiny and sharp at EVERY zoom level.
 */
object ShapeBuilderOverlayRenderer {

    enum class Pattern { DOTS, NET }

    private const val ILLUSTRATOR_RED = 0xFFE11D48.toInt()
    private const val SUBTRACT_RED = 0xFFEF4444.toInt()
    private const val MERGE_DOT_COLOR = 0xB8334155.toInt()
    private const val SUBTRACT_DOT_COLOR = 0xCCDC2626.toInt()
    private const val TRAIL_DARK = 0xE61E293B.toInt()

    private val tiles = HashMap<String, BitmapShader>()
    private val matrix = Matrix()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mesh = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val trail = Path()

    private fun tile(color: Int, pattern: Pattern, density: Float): BitmapShader {
        // Quantize density slightly so tiles remain compact and crisp across zoom levels
        val d = density.coerceIn(1f, 3.5f)
        val key = "$color|$pattern|${(d * 10).toInt()}"
        return tiles.getOrPut(key) {
            if (pattern == Pattern.DOTS) {
                // Tight Adobe Illustrator checkerboard micro-dot stipple (constant screen size)
                val step = (3.0f * d).toInt().coerceIn(4, 9)
                val size = step * 2
                val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bitmap)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    style = Paint.Style.FILL
                }
                val r = (0.55f * d).coerceIn(0.8f, 1.8f)
                c.drawCircle(step * 0.5f, step * 0.5f, r, p)
                c.drawCircle(step * 1.5f, step * 1.5f, r, p)
                BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            } else {
                val size = (6f * d).toInt().coerceAtLeast(8)
                val s = size.toFloat()
                val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(bitmap)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    strokeWidth = 0.65f * d
                }
                c.drawLine(0f, 0f, s, s, p)
                c.drawLine(0f, s, s, 0f, p)
                BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            }
        }
    }

    fun drawSelection(
        canvas: Canvas,
        path: Path,
        viewScale: Float,
        density: Float,
        subtract: Boolean,
        pattern: Pattern = Pattern.DOTS
    ) {
        val scale = viewScale.coerceAtLeast(0.01f)
        val dotColor = if (subtract) SUBTRACT_DOT_COLOR else MERGE_DOT_COLOR
        val outlineColor = if (subtract) SUBTRACT_RED else ILLUSTRATOR_RED

        // Subtle translucent wash so shapes behind remain clearly visible
        fill.color = if (subtract) Color.argb(38, 239, 68, 68) else Color.argb(26, 100, 116, 139)
        canvas.drawPath(path, fill)

        // Screen-space constant micro-dot stipple grid (stays tiny even when zoomed way in)
        val shader = tile(dotColor, pattern, density)
        matrix.setScale(1f / scale, 1f / scale)
        shader.setLocalMatrix(matrix)
        mesh.shader = shader
        canvas.drawPath(path, mesh)

        // Clean Illustrator coral-red outline (crisp hairline, no chunky halo)
        stroke.pathEffect = null
        stroke.color = outlineColor
        stroke.strokeWidth = 1.45f * density / scale
        canvas.drawPath(path, stroke)
    }

    fun drawTrail(
        canvas: Canvas,
        points: List<Pair<Float, Float>>,
        viewScale: Float,
        density: Float,
        subtract: Boolean
    ) {
        if (points.size < 2) return
        val scale = viewScale.coerceAtLeast(0.01f)
        trail.rewind()
        trail.moveTo(points[0].first, points[0].second)
        for (i in 1 until points.size) trail.lineTo(points[i].first, points[i].second)

        val dashLen = 3.2f * density / scale
        val gapLen = 2.6f * density / scale

        // Crisp subtle white backing + fine dashed Illustrator drag hairline
        stroke.pathEffect = null
        stroke.color = Color.argb(170, 255, 255, 255)
        stroke.strokeWidth = 2.0f * density / scale
        canvas.drawPath(trail, stroke)

        stroke.pathEffect = DashPathEffect(floatArrayOf(dashLen, gapLen), 0f)
        stroke.color = if (subtract) SUBTRACT_RED else TRAIL_DARK
        stroke.strokeWidth = 1.15f * density / scale
        canvas.drawPath(trail, stroke)
        stroke.pathEffect = null
    }
}
