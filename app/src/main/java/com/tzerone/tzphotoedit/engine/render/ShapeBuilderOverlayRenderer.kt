package com.tzerone.tzphotoedit.engine.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/**
 * Shape Builder highlight and drag trail.
 * Draw with the canvas in WORLD coordinates. [viewScale] = screen pixels per world unit,
 * so the net and the line widths keep the same size on screen at every zoom.
 */
object ShapeBuilderOverlayRenderer {

    enum class Pattern { NET, DOTS }

    private const val RED = 0xFFEF4444.toInt()
    private const val SLATE = 0xFF475569.toInt()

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

    private fun tile(color: Int, pattern: Pattern, density: Float): BitmapShader =
        tiles.getOrPut("$color|$pattern|$density") {
            val size = (6f * density).toInt().coerceAtLeast(8)
            val s = size.toFloat()
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bitmap)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                strokeWidth = 0.7f * density
            }
            if (pattern == Pattern.NET) {
                c.drawLine(0f, 0f, s, s, p)
                c.drawLine(0f, s, s, 0f, p)
            } else {
                c.drawCircle(s * 0.25f, s * 0.25f, 0.8f * density, p)
                c.drawCircle(s * 0.75f, s * 0.75f, 0.8f * density, p)
            }
            BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }

    fun drawSelection(
        canvas: Canvas,
        path: Path,
        viewScale: Float,
        density: Float,
        subtract: Boolean,
        pattern: Pattern = Pattern.NET
    ) {
        val scale = viewScale.coerceAtLeast(0.01f)
        val accent = if (subtract) RED else SLATE

        fill.color = if (subtract) Color.argb(70, 239, 68, 68) else Color.argb(70, 255, 255, 255)
        canvas.drawPath(path, fill)

        val shader = tile(accent, pattern, density)
        matrix.setScale(1f / scale, 1f / scale)
        shader.setLocalMatrix(matrix)
        mesh.shader = shader
        canvas.drawPath(path, mesh)

        stroke.color = Color.WHITE
        stroke.strokeWidth = 3.2f * density / scale
        canvas.drawPath(path, stroke)
        stroke.color = accent
        stroke.strokeWidth = 1.6f * density / scale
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
        stroke.color = Color.WHITE
        stroke.strokeWidth = 4f * density / scale
        canvas.drawPath(trail, stroke)
        stroke.color = if (subtract) RED else SLATE
        stroke.strokeWidth = 2f * density / scale
        canvas.drawPath(trail, stroke)
    }
}
