package com.tzerone.tzphotoedit.ui.tools

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.tzerone.tzphotoedit.engine.VectorBooleanEngine
import com.tzerone.tzphotoedit.model.BoundedShapeLabel
import com.tzerone.tzphotoedit.model.CanvasLayer
import com.tzerone.tzphotoedit.model.FillType
import com.tzerone.tzphotoedit.model.LayerContainerKind
import com.tzerone.tzphotoedit.model.LayerGroup
import com.tzerone.tzphotoedit.model.MediaImportHelper
import com.tzerone.tzphotoedit.model.ProjectState
import com.tzerone.tzphotoedit.model.ShapeLayer
import com.tzerone.tzphotoedit.model.StrokeConfig
import com.tzerone.tzphotoedit.model.TextLayer
import com.tzerone.tzphotoedit.ui.ThemeManager
import kotlin.math.abs

/**
 * Adobe Illustrator-grade Offset Path tool (Object -> Path -> Offset Path).
 * Generates a TRUE solid filled vector ShapeLayer (NOT a stroked outline):
 *  - Accurate Round, Bevel, and Miter joins (with proper Cap pairing & auto-Miter on Miter Limit drag).
 *  - Shared groupId AND linkGroupId so Text/Shape and its Offset Path always move together immediately.
 *  - Always reads live target layer coordinates so dragging never snaps back to the initial snapshot.
 */
internal fun ToolPanelHost.buildOffsetPathToolUi(body: LinearLayout, sel: CanvasLayer?): Boolean {
    val initialTarget = sel ?: getSelectedLayer()
    if (initialTarget !is TextLayer && initialTarget !is ShapeLayer) {
        buildPopupShell(body = body, centerVertically = true, onReset = null) { left ->
            left.addView(TextView(context).apply {
                text = "Select a Text or Shape layer to use Offset Path."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(ThemeManager.textSecondary(isDark()))
                setPadding(dp(12), dp(16), dp(12), dp(16))
            })
        }
        return true
    }

    val baseSnapshot: ProjectState = snapshotBeforeEdit ?: getProject()
    val targetId = initialTarget.id
    val sessionTs = System.currentTimeMillis()
    val autoGroupId = initialTarget.groupId ?: "grp_offset_${sessionTs}_${MediaImportHelper.nextSequenceId()}"
    val autoLinkId = initialTarget.linkGroupId ?: "lnk_offset_${sessionTs}_${MediaImportHelper.nextSequenceId()}"
    val needsNewGroup = initialTarget.groupId == null
    val createdIds = mutableSetOf<String>()

    var offsetEnabled = true
    var offsetPx = 20
    var joinStyle = 0 // 0=Round (default), 1=Bevel, 2=Miter
    var miterLimit = 4
    var offsetColor = Color.BLACK

    fun currentTarget(): CanvasLayer =
        getProject().layers.firstOrNull { it.id == targetId }
            ?: baseSnapshot.layers.firstOrNull { it.id == targetId }
            ?: initialTarget

    fun buildTrueOffsetShapeLayer(
        src: CanvasLayer,
        off: Int,
        join: Int,
        miter: Int,
        col: Int,
        groupId: String,
        linkId: String
    ): ShapeLayer? {
        if (off == 0) return null
        val basePath = VectorBooleanEngine.extractWorldVectorPath(context, src)
        if (basePath.isEmpty) return null

        val absOff = abs(off).toFloat()
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = absOff * 2f
            strokeJoin = when (join) {
                0 -> Paint.Join.ROUND
                1 -> Paint.Join.BEVEL
                else -> Paint.Join.MITER
            }
            // Match stroke cap accurately to join so Bevel stays flat and Miter stays sharp
            strokeCap = when (join) {
                0 -> Paint.Cap.ROUND
                1 -> Paint.Cap.BUTT
                else -> Paint.Cap.SQUARE
            }
            strokeMiter = miter.toFloat().coerceIn(1f, 100f)
        }

        val bandPath = Path()
        strokePaint.getFillPath(basePath, bandPath)
        bandPath.fillType = Path.FillType.WINDING
        basePath.fillType = Path.FillType.WINDING

        val resultPath = Path()
        val opSucceeded = if (off > 0) {
            resultPath.op(basePath, bandPath, Path.Op.UNION)
        } else {
            resultPath.op(basePath, bandPath, Path.Op.DIFFERENCE)
        }
        if (!opSucceeded || resultPath.isEmpty) return null
        resultPath.fillType = Path.FillType.WINDING

        val bounds = RectF()
        resultPath.computeBounds(bounds, true)
        if (bounds.width() < 2f || bounds.height() < 2f) return null
        if (!VectorBooleanEngine.hasNonEmptyArea(resultPath)) return null

        val cvp = VectorBooleanEngine.serializePathToNormalizedCvp(
            worldPath = resultPath,
            bounds = bounds,
            flatStepPx = 0.35f
        ) ?: return null

        val newId = "offset_path_${System.currentTimeMillis()}_${MediaImportHelper.nextSequenceId()}"
        return ShapeLayer(
            id = newId,
            name = "${src.name} Offset",
            x = bounds.centerX(),
            y = bounds.centerY(),
            width = bounds.width(),
            height = bounds.height(),
            rotation = 0f,
            rotX = 0f,
            rotY = 0f,
            opacity = src.opacity,
            locked = false,
            hidden = src.hidden,
            groupId = groupId,
            linkGroupId = linkId,
            blendMode = src.blendMode,
            shapeLabel = BoundedShapeLabel.CUSTOM_PATH,
            cornerRadius = 0,
            cornerRadii = null,
            fillType = FillType.COLOR,
            colorEnabled = true,
            color = col,
            fillOpacity = 100,
            stroke = StrokeConfig(enabled = false),
            maskEnabled = false,
            perspectiveEnabled = false,
            customVectorPath = cvp
        )
    }

    fun applyPreview() {
        val liveProj = getProject()
        val liveTarget = currentTarget()
        val baseLayers = baseSnapshot.layers.filterNot { it.id in createdIds }
        createdIds.clear()

        if (!offsetEnabled || offsetPx == 0) {
            val restored = baseLayers.map { if (it.id == targetId) liveTarget else it }
            updateProjectLive(liveProj.copy(layers = restored))
            return
        }
        val origIndex = baseLayers.indexOfFirst { it.id == targetId }
        if (origIndex < 0) return

        val offsetLayer = buildTrueOffsetShapeLayer(
            src = liveTarget,
            off = offsetPx,
            join = joinStyle,
            miter = miterLimit,
            col = offsetColor,
            groupId = autoGroupId,
            linkId = autoLinkId
        )
        if (offsetLayer == null) {
            val restored = baseLayers.map { if (it.id == targetId) liveTarget else it }
            updateProjectLive(liveProj.copy(layers = restored))
            return
        }
        createdIds.add(offsetLayer.id)

        // Bind both layers via groupId AND linkGroupId so they always move together immediately
        val groupedTarget = if (liveTarget.groupId == autoGroupId && liveTarget.linkGroupId == autoLinkId) {
            liveTarget
        } else {
            liveTarget.copyBase(groupId = autoGroupId, linkGroupId = autoLinkId)
        }
        val updatedGroups = if (needsNewGroup && liveProj.layerGroups.none { it.id == autoGroupId }) {
            liveProj.layerGroups + LayerGroup(
                id = autoGroupId,
                name = "${liveTarget.name} Group",
                parentGroupId = null,
                expanded = true,
                hidden = false,
                locked = false,
                kind = LayerContainerKind.GROUP
            )
        } else {
            liveProj.layerGroups
        }

        val merged = ArrayList<CanvasLayer>(baseLayers.size + 1)
        merged.addAll(baseLayers.subList(0, origIndex))
        merged.add(offsetLayer)
        merged.add(groupedTarget)
        if (origIndex + 1 < baseLayers.size) {
            merged.addAll(baseLayers.subList(origIndex + 1, baseLayers.size))
        }
        updateProjectLive(liveProj.copy(layers = merged, layerGroups = updatedGroups))
    }

    buildPopupShell(
        body = body,
        centerVertically = false,
        onReset = {
            offsetEnabled = false
            offsetPx = 0
            joinStyle = 0
            miterLimit = 4
            applyPreview()
            refreshActiveTool()
        }
    ) { left ->
        val d = isDark()

        fun sectionCard(title: String): LinearLayout {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(ThemeManager.panelSecondaryBg(d))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), ThemeManager.borderColor(d))
                }
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(4)
                    bottomMargin = dp(6)
                }
            }
            card.addView(TextView(context).apply {
                text = title
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ThemeManager.textPrimary(d))
                includeFontPadding = false
                setPadding(dp(2), 0, dp(2), dp(8))
            })
            return card
        }

        val contentBox = addEnabledSection(left, initialEnabled = offsetEnabled) { checked ->
            offsetEnabled = checked
            applyPreview()
        }

        // 1. Offset & Joins Section Card
        val geomCard = sectionCard("Path & Joins")
        addTzPhotoEditSlider(geomCard, "offset", -80, 120, offsetPx, { "${if (it > 0) "+" else ""}${it}px" }) { v ->
            offsetPx = v
            applyPreview()
        }

        geomCard.addView(TextView(context).apply {
            text = "Joins"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.textSecondary(d))
            includeFontPadding = false
            setPadding(dp(2), dp(6), dp(2), dp(4))
        })
        val joinRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        val joinLabels = listOf("Round" to 0, "Bevel" to 1, "Miter" to 2)
        val joinBtns = ArrayList<TextView>(3)
        fun syncJoins() {
            for (i in joinLabels.indices) {
                val act = joinLabels[i].second == joinStyle
                joinBtns[i].background = ThemeManager.pillDrawable(context, d, active = act, radiusDp = 10)
                joinBtns[i].setTextColor(ThemeManager.pillTextColor(d, act))
            }
        }
        for ((idx, pair) in joinLabels.withIndex()) {
            val (label, modeVal) = pair
            val btn = TextView(context).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                isSingleLine = true
                includeFontPadding = false
                gravity = Gravity.CENTER
                minimumHeight = dp(40)
                layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                    if (idx < joinLabels.lastIndex) marginEnd = dp(6)
                }
                setOnClickListener {
                    joinStyle = modeVal
                    syncJoins()
                    applyPreview()
                }
            }
            joinBtns.add(btn)
            joinRow.addView(btn)
        }
        syncJoins()
        geomCard.addView(joinRow)

        // Adjusting Miter Limit automatically switches join mode to Miter so the slider always works immediately
        addTzPhotoEditSlider(geomCard, "miter limit", 1, 20, miterLimit, { "$it" }) { v ->
            miterLimit = v
            if (joinStyle != 2) {
                joinStyle = 2
                syncJoins()
            }
            applyPreview()
        }
        contentBox.addView(geomCard)

        // 2. Fill Color Section Card
        val colorCard = sectionCard("Path Fill Color")
        addUnifiedColorSection(
            parent = colorCard,
            sectionKey = "offset_path_fill",
            showEnableToggle = false,
            title = "Fill Color",
            supportsGradient = false,
            currentColor = { offsetColor },
            onPickColor = { chosen ->
                offsetColor = chosen
                applyPreview()
            }
        )
        contentBox.addView(colorCard)
    }

    // Show immediately when the tool opens
    applyPreview()
    return true
}
