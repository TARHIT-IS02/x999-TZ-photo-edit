package com.tzerone.tzphotoedit.engine

import android.content.Context
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.graphics.path.PathIterator
import androidx.graphics.path.PathSegment
import com.tzerone.tzphotoedit.engine.MultiSelectAndArtboardMath.PathToken
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.FillType
import com.tzerone.tzphotoedit.model.MediaImportHelper
import com.tzerone.tzphotoedit.model.ProjectState
import com.tzerone.tzphotoedit.model.SerializedVectorPath
import com.tzerone.tzphotoedit.model.ShapeLayer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

enum class PathfinderOp(val label: String) {
    UNITE("Unite"),
    MINUS_FRONT("Minus Front"),
    INTERSECT("Intersect"),
    EXCLUDE("Exclude"),
    DIVIDE("Divide"),
    TRIM("Trim"),
    MERGE("Merge"),
    CROP("Crop"),
    OUTLINE("Outline"),
    MINUS_BACK("Minus Back")
}

/** One segment: x0,y0 .. xn,yn (4 floats = line, 6 = quad, 8 = cubic). */
private typealias Seg = FloatArray

/**
 * Curve-preserving Pathfinder. Booleans are done by Skia (Path.op) on the real curves;
 * results are read back as lines/quads/cubics (no flattening) with holes oriented so they
 * render the same under even-odd and non-zero fill rules.
 */
object PathfinderEngine {

    private class Contour(val segs: List<Seg>) {
        val poly: List<FloatArray> = flatten(segs)
        val area: Double = signedArea(poly)
        fun reversed() = Contour(segs.asReversed().map { s ->
            FloatArray(s.size) { i -> s[s.size - 2 - (i / 2) * 2 + (i % 2)] }
        })
    }

    /** An outer contour together with its holes. */
    private class Piece(val contours: List<Contour>)

    private class Operand(val layer: CanvasLayer, val path: Path)

    private class Face(val path: Path, val style: CanvasLayer)

    private class OpFailed : RuntimeException()

    /** Returns null if nothing could be done safely; the project is then left untouched. */
    fun execute(
        context: Context,
        project: ProjectState,
        selectedIds: Set<String>,
        op: PathfinderOp
    ): Pair<ProjectState, Set<String>>? {
        val ordered = project.layers.filter {
            it.id in selectedIds && VectorBooleanEngine.isBooleanSupported(it)
        }
        if (ordered.size < 2) return null
        return try {
            // Bottom-most first (project Z-order). Open lines are never consumed.
            val operands = ordered
                .filter { !VectorBooleanEngine.isOpenVectorLayer(it) }
                .mapNotNull { layer ->
                    val wp = worldPath(context, layer)
                    val clean = if (wp.isEmpty) {
                        wp
                    } else if (layer is ShapeLayer && layer.shapeLabel != com.tzerone.tzphotoedit.model.BoundedShapeLabel.CUSTOM_PATH) {
                        // Preserve exact original conic/rounded-corner curves without unnecessary pre-UNION re-tessellation
                        wp
                    } else {
                        combine(wp, Path(), Path.Op.UNION)
                    }
                    if (isEmptyArea(clean)) null else Operand(layer, clean)
                }
            if (operands.size < 2) return project to emptySet<String>()

            val results = build(operands, op)
            if (results.isEmpty()) return project to emptySet<String>()

            val consumed = operands.mapTo(HashSet()) { it.layer.id }
            val insertAt = project.layers.indexOfLast { it.id in consumed }
            val layers = ArrayList<CanvasLayer>(project.layers.size + results.size)
            project.layers.forEachIndexed { i, layer ->
                if (i == insertAt) layers.addAll(results)
                if (layer.id !in consumed) layers.add(layer)
            }
            project.copy(layers = layers) to results.mapTo(LinkedHashSet()) { it.id }
        } catch (e: OpFailed) {
            null
        }
    }

    private fun build(items: List<Operand>, op: PathfinderOp): List<ShapeLayer> {
        val bottom = items.first()
        val top = items.last()
        return when (op) {
            // Illustrator appearance rules: front object's style, except Minus Front.
            PathfinderOp.UNITE ->
                single(fold(items.map { it.path }, Path.Op.UNION), top.layer, "Merged Shape")
            PathfinderOp.INTERSECT ->
                single(fold(items.map { it.path }, Path.Op.INTERSECT), top.layer, "Intersected Shape")
            PathfinderOp.EXCLUDE ->
                single(fold(items.map { it.path }, Path.Op.XOR), top.layer, "Excluded Shape")
            PathfinderOp.MINUS_FRONT ->
                single(fold(items.map { it.path }, Path.Op.DIFFERENCE), bottom.layer, "Subtracted Shape")
            PathfinderOp.MINUS_BACK -> single(
                fold(listOf(top.path) + items.dropLast(1).map { it.path }, Path.Op.DIFFERENCE),
                top.layer, "Subtracted Shape"
            )
            PathfinderOp.DIVIDE -> split(divide(items), "Divided")
            PathfinderOp.OUTLINE -> split(divide(items), "Outline").map { outline(it) }
            PathfinderOp.TRIM -> split(trim(items), "Trimmed").map { noStroke(it) }
            PathfinderOp.MERGE -> merge(trim(items))
            PathfinderOp.CROP -> {
                val kept = trim(items.dropLast(1)).map {
                    Face(combine(it.path, top.path, Path.Op.INTERSECT), it.style)
                }
                split(kept, "Cropped").map { noStroke(it) }
            }
        }
    }

    // ---------- operations ----------

    private fun fold(paths: List<Path>, op: Path.Op): Path =
        paths.drop(1).fold(paths.first()) { acc, next -> combine(acc, next, op) }

    /** Visible part of every object: itself minus everything in front of it. */
    private fun trim(items: List<Operand>): List<Face> {
        var cover = Path()
        val faces = ArrayList<Face>()
        for (item in items.asReversed()) {
            val visible = combine(item.path, cover, Path.Op.DIFFERENCE)
            if (!isEmptyArea(visible)) faces.add(0, Face(visible, item.layer))
            cover = combine(cover, item.path, Path.Op.UNION)
        }
        return faces
    }

    private fun divide(items: List<Operand>): List<Face> {
        var faces = ArrayList<Face>()
        var covered = Path()
        for (item in items) {
            val next = ArrayList<Face>()
            for (face in faces) {
                val inside = combine(face.path, item.path, Path.Op.INTERSECT)
                val outside = combine(face.path, item.path, Path.Op.DIFFERENCE)
                if (!isEmptyArea(outside)) next.add(Face(outside, face.style))
                if (!isEmptyArea(inside)) next.add(Face(inside, item.layer))
            }
            val fresh = combine(item.path, covered, Path.Op.DIFFERENCE)
            if (!isEmptyArea(fresh)) next.add(Face(fresh, item.layer))
            covered = combine(covered, item.path, Path.Op.UNION)
            faces = next
        }
        return faces
    }

    /** Unites trimmed pieces that share the same fill. */
    private fun merge(faces: List<Face>): List<ShapeLayer> {
        val groups = faces.groupBy { face ->
            val probe = VectorBooleanEngine.createStyledShapeFromTemplate(
                face.style, "probe", "probe", 0f, 0f, 1f, 1f, SerializedVectorPath(true, "")
            )
            listOf(
                probe.effectiveFillType(), probe.effectiveFillColor(),
                probe.gradient, probe.textureUri, probe.opacity
            )
        }
        return groups.values.flatMap { group ->
            val union = fold(group.map { it.path }, Path.Op.UNION)
            split(listOf(Face(union, group.last().style)), "Merged").map { noStroke(it) }
        }
    }

    private fun noStroke(s: ShapeLayer) = s.copy(stroke = s.stroke.copy(enabled = false))

    private fun outline(s: ShapeLayer): ShapeLayer {
        val color = if (s.effectiveFillType() != FillType.NONE) s.effectiveFillColor() else s.stroke.color
        return s.copy(
            fillType = FillType.NONE,
            stroke = s.stroke.copy(
                enabled = true,
                color = color,
                width = if (s.stroke.width > 0f) s.stroke.width else 2f,
                fillType = FillType.COLOR
            )
        )
    }

    // ---------- geometry ----------

    private fun worldPath(context: Context, layer: CanvasLayer): Path {
        val path = VectorBooleanEngine.extractWorldVectorPath(context, layer)
        if (layer is ShapeLayer && layer.customVectorPath?.fillEvenOdd == true) {
            path.fillType = Path.FillType.EVEN_ODD
        }
        return path
    }

    /** Path.op with retries for near-coincident edges. The result keeps Skia's own fill type. */
    private fun combine(a: Path, b: Path, op: Path.Op): Path {
        val out = Path()
        if (out.op(a, b, op)) return out
        val box = RectF()
        val other = RectF()
        a.computeBounds(box, true)
        b.computeBounds(other, true)
        box.union(other)
        for ((scale, nudge) in listOf(4f to 0f, 1f to 0.01f, 8f to 0.03f)) {
            val m = Matrix().apply {
                postTranslate(-box.left, -box.top)
                postScale(scale, scale)
            }
            val shifted = Matrix(m).apply { postTranslate(nudge, nudge) }
            val a2 = Path(a).apply { transform(m) }
            val b2 = Path(b).apply { transform(shifted) }
            val retry = Path()
            if (retry.op(a2, b2, op)) {
                val inverse = Matrix()
                m.invert(inverse)
                retry.transform(inverse)
                return retry
            }
        }
        throw OpFailed()
    }

    private fun isEmptyArea(path: Path) = path.isEmpty || contoursOf(path).isEmpty()

    private fun contoursOf(path: Path): List<Contour> {
        val result = ArrayList<Contour>()
        var segs = ArrayList<Seg>()

        fun flush() {
            if (segs.isNotEmpty()) {
                val first = segs.first()
                val last = segs.last()
                val sx = first[0]
                val sy = first[1]
                val ex = last[last.size - 2]
                val ey = last[last.size - 1]
                if (hypot(ex - sx, ey - sy) > 0.001f) segs.add(floatArrayOf(ex, ey, sx, sy))
                val c = Contour(mergeCollinear(segs))
                val length = c.poly.indices.sumOf { i ->
                    val p = c.poly[i]
                    val q = c.poly[(i + 1) % c.poly.size]
                    hypot(q[0] - p[0], q[1] - p[1]).toDouble()
                }
                // Drop only true slivers left by coincident edges.
                if (length > 0.0 && abs(c.area) > 0.25 && 2 * abs(c.area) / length > 0.02) result.add(c)
            }
            segs = ArrayList()
        }

        val iterator = PathIterator(path, PathIterator.ConicEvaluation.AsQuadratics, 0.01f)
        while (iterator.hasNext()) {
            val segment = iterator.next()
            val count = when (segment.type) {
                PathSegment.Type.Line -> 2
                PathSegment.Type.Quadratic -> 3
                PathSegment.Type.Cubic -> 4
                PathSegment.Type.Move, PathSegment.Type.Close -> {
                    flush()
                    0
                }
                else -> 0
            }
            if (count > 0) {
                val pts = segment.points
                val s = FloatArray(count * 2) { i -> if (i % 2 == 0) pts[i / 2].x else pts[i / 2].y }
                val degenerate = (1 until count).all { hypot(s[it * 2] - s[0], s[it * 2 + 1] - s[1]) < 0.001f }
                if (!degenerate) segs.add(s)
            }
        }
        flush()
        return result
    }

    private fun mergeCollinear(segs: List<Seg>): List<Seg> {
        val out = ArrayList<Seg>(segs.size)
        for (s in segs) {
            val p = out.lastOrNull()
            if (p != null && p.size == 4 && s.size == 4) {
                val ax = p[2] - p[0]
                val ay = p[3] - p[1]
                val bx = s[2] - s[0]
                val by = s[3] - s[1]
                val cross = abs(ax * by - ay * bx)
                if (ax * bx + ay * by > 0f && cross <= 0.0001f * hypot(ax, ay) * hypot(bx, by)) {
                    out[out.lastIndex] = floatArrayOf(p[0], p[1], s[2], s[3])
                    continue
                }
            }
            out.add(s)
        }
        return out
    }

    private fun at(s: Seg, axis: Int, t: Float): Float {
        val v = FloatArray(s.size / 2) { s[it * 2 + axis] }
        for (n in v.size - 1 downTo 1) {
            for (i in 0 until n) v[i] += (v[i + 1] - v[i]) * t
        }
        return v[0]
    }

    private fun flatten(segs: List<Seg>): List<FloatArray> {
        val pts = ArrayList<FloatArray>()
        for (s in segs) {
            val steps = if (s.size == 4) 1 else 24
            for (i in 0 until steps) {
                val t = i.toFloat() / steps
                pts.add(floatArrayOf(at(s, 0, t), at(s, 1, t)))
            }
        }
        return pts
    }

    private fun signedArea(p: List<FloatArray>): Double {
        var sum = 0.0
        for (i in p.indices) {
            val a = p[i]
            val b = p[(i + 1) % p.size]
            sum += (a[0] - p[0][0]).toDouble() * (b[1] - p[0][1]) -
                (b[0] - p[0][0]).toDouble() * (a[1] - p[0][1])
        }
        return sum / 2
    }

    private fun inside(x: Float, y: Float, poly: List<FloatArray>): Boolean {
        var hit = false
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            if ((a[1] > y) != (b[1] > y) && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0]) {
                hit = !hit
            }
        }
        return hit
    }

    private fun contains(outer: Contour, inner: Contour): Boolean {
        if (abs(outer.area) <= abs(inner.area)) return false
        val samples = listOf(0, inner.segs.size / 3, inner.segs.size * 2 / 3).map { inner.segs[it] }
        return samples.count { inside(at(it, 0, 0.5f), at(it, 1, 0.5f), outer.poly) } >= 2
    }

    /** Groups contours into outer+holes and fixes winding directions. */
    private fun pieces(path: Path): List<Piece> {
        val all = contoursOf(path)
        val parents = all.map { c ->
            all.indices.filter { contains(all[it], c) }.minByOrNull { abs(all[it].area) } ?: -1
        }
        fun depth(i: Int): Int = if (parents[i] < 0) 0 else 1 + depth(parents[i])
        val oriented = all.mapIndexed { i, c ->
            if ((c.area > 0) == (depth(i) % 2 == 0)) c else c.reversed()
        }
        return all.indices.filter { depth(it) % 2 == 0 }.map { o ->
            Piece(listOf(oriented[o]) + all.indices.filter { parents[it] == o }.map { oriented[it] })
        }
    }

    /** Exact bounds of the curves themselves (not of their control points). */
    private fun tightBounds(contours: List<Contour>): RectF {
        val min = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE)
        val max = floatArrayOf(-Float.MAX_VALUE, -Float.MAX_VALUE)
        for (c in contours) for (s in c.segs) for (axis in 0..1) {
            val ts = arrayListOf(0f, 1f)
            val p0 = s[axis]
            if (s.size == 6) {
                val d = p0 - 2 * s[2 + axis] + s[4 + axis]
                if (abs(d) > 1e-6f) ts.add((p0 - s[2 + axis]) / d)
            } else if (s.size == 8) {
                val a = -p0 + 3 * s[2 + axis] - 3 * s[4 + axis] + s[6 + axis]
                val b = 2 * (p0 - 2 * s[2 + axis] + s[4 + axis])
                val k = s[2 + axis] - p0
                if (abs(a) < 1e-6f) {
                    if (abs(b) > 1e-6f) ts.add(-k / b)
                } else {
                    val disc = b * b - 4 * a * k
                    if (disc >= 0f) {
                        ts.add((-b + sqrt(disc)) / (2 * a))
                        ts.add((-b - sqrt(disc)) / (2 * a))
                    }
                }
            }
            for (t in ts) {
                if (t < 0f || t > 1f) continue
                val v = at(s, axis, t)
                if (v < min[axis]) min[axis] = v
                if (v > max[axis]) max[axis] = v
            }
        }
        return RectF(min[0], min[1], max[0], max[1])
    }

    // ---------- output ----------

    private fun shape(contours: List<Contour>, style: CanvasLayer, name: String): ShapeLayer {
        val b = tightBounds(contours)
        val w = b.width().coerceAtLeast(1f)
        val h = b.height().coerceAtLeast(1f)
        fun nx(x: Float) = (x - b.centerX()) / w
        fun ny(y: Float) = (y - b.centerY()) / h

        val tokens = ArrayList<PathToken>()
        for (c in contours) {
            val start = c.segs.first()
            tokens.add(PathToken.MoveTo(nx(start[0]), ny(start[1])))
            c.segs.forEachIndexed { i, s ->
                when (s.size) {
                    // A final straight edge is drawn by Close (avoids a duplicate node).
                    4 -> if (i != c.segs.lastIndex) tokens.add(PathToken.LineTo(nx(s[2]), ny(s[3])))
                    6 -> tokens.add(PathToken.QuadTo(nx(s[2]), ny(s[3]), nx(s[4]), ny(s[5])))
                    else -> tokens.add(
                        PathToken.CubicTo(nx(s[2]), ny(s[3]), nx(s[4]), ny(s[5]), nx(s[6]), ny(s[7]))
                    )
                }
            }
            tokens.add(PathToken.Close)
        }
        return VectorBooleanEngine.createStyledShapeFromTemplate(
            template = style,
            id = "shp_bool_${System.currentTimeMillis()}_${MediaImportHelper.nextSequenceId()}",
            name = name,
            cx = b.centerX(),
            cy = b.centerY(),
            w = w,
            h = h,
            cvp = SerializedVectorPath(
                fillEvenOdd = true,
                commands = MultiSelectAndArtboardMath.formatPathCommands(tokens)
            )
        )
    }

    /** Shape-mode result: one compound shape. */
    private fun single(path: Path, style: CanvasLayer, name: String): List<ShapeLayer> {
        val contours = pieces(path).flatMap { it.contours }
        return if (contours.isEmpty()) emptyList() else listOf(shape(contours, style, name))
    }

    /** Divide-style result: every separate area becomes its own layer. */
    private fun split(faces: List<Face>, name: String): List<ShapeLayer> {
        var n = 0
        return faces.flatMap { face ->
            pieces(face.path).map { shape(it.contours, face.style, "$name ${++n}") }
        }
    }
}
