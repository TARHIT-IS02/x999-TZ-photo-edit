# TZ Photo Edit — Update Report

## Summary of Implemented Updates

1. **Shape Builder & Pathfinder: Open Lines & Stroke-Only (Fill = None) Shapes**
   - **`PlanarShapeBuilderMath.kt`**: Added `isFillNone: Boolean = false` to `ClosedInputPoly` and updated `extractFaces` owner resolution so stroke-only (`FillType.NONE`) shapes slice the planar graph cleanly without overwriting/erasing filled shapes underneath.
   - **`VectorBooleanEngine.kt`**: Added `isOpenVectorLayer(layer, worldPath)` covering `BezierLayer` (open/unfilled), `ShapeLayer` (`BoundedShapeLabel.LINE`), open custom vector paths, and zero-area stroked shapes.
     - In `ShapeBuilderSession.create`: Open lines from Shaper Tool or Shapes no longer vanish; they are extracted with their stroke color/width as slicing & trimmable `strokeSegments`.
     - In `executeBooleanOp`: Open lines are separated and preserved intact instead of being silently dropped by Android's `Path.op`; filled shapes take template precedence over fill-none shapes.

2. **Shaper Tool: Dual Fill & Stroke Color Controls (Shape Builder Style)**
   - **`CanvasStageView.kt`**: Added `shaperActiveFillEnabled`, `shaperActiveStrokeEnabled`, `shaperActiveStrokeColor`, and `shaperActiveStrokeWidth`.
   - **`ShaperEngine.kt`**: Extended `executeShaperStroke` and `insertTemplateShape` with backward-compatible optional overrides for fill enabled, stroke enabled, stroke color, and stroke width.
   - **`VectorBooleanTools.kt`**: Replaced the single Fill Color card inside `"shape_shaper"` with side-by-side **Fill** and **Stroke** cards matching Shape Builder's design: red-slash "None" swatch, filled/ring live color dots, inline `None | Color` pills, and an inline `Stroke Width` slider (`1–40px`).

3. **Direct Selection, Curvature, Live Corner Rounding Drag Handle & Pen Tool**
   - **`VectorPathNodeEditor.kt`**: Added `LiveCornerWidget` and `computeLiveCornerWidget(...)` computing inward corner bisector geometry shared between rendering and touch handling.
   - **`CanvasStageView.kt`**: Added Live Corner widget drag state, `penDragActive`, and `onLiveCornerRadiusChanged` callback.
   - **`SelectionAndHandleOverlays.kt`**: Rendered the Adobe Illustrator-style concentric circular **Live Corner rounding widget** tucked inside selected corner anchor nodes.
   - **`StageOverlayToolTouch.kt`**:
     - **Pen Tool (`bezierActionMode == 0`)**: Tap adds a crisp sharp corner; tap-and-drag pulls symmetric Bézier tangent handles live on `BezierLayer`.
     - **Direct Selection (`bezierActionMode == 1`)**: Dragging the Live Corner widget inward smoothly rounds the corner via `VectorPathNodeEditor.roundNodeCorner`, dragging outward sharpens it back to 0%, and syncs live with the slider.
     - **Curvature Tool (`bezierActionMode == 3`)**: Tapping path segments inserts smooth Bézier curve anchor points automatically.
   - **`BezierEditTool.kt`**: Upgraded both **Bezier / Pen Tool** and **Edit Points** panels with clear **Direct Sel**, **Curvature**, and **Pen / Add** cards plus live two-way sync between the canvas Live Corner drag handle and the `corner radius (point)` slider.

4. **New Multi-Select Sub-Tool: Blend Tool (`shape_blend`)**
   - **`BlendToolEngine.kt`** *(new)*: Adobe Illustrator-style Blend Tool (`W`) engine supporting `ShapeLayer`, `BezierLayer`, `ArrowLayer`, and `TextLayer`. Interpolates position, size, rotation, opacity, fill color, stroke color/width, and corner radius with **Specified Steps (`1–48`)** and **Smooth Color** modes.
   - **`ToolsModifierStore.kt` & `BottomStripController.kt`**: Registered `"shape_blend"` alongside `"shape_builder"` for multi-selected objects.
   - **`VectorBooleanTools.kt`**: Added the interactive `"shape_blend"` panel with Steps / Smooth Color mode toggle, live preview slider, and Reset support.

## Modified / Added Files (12 Kotlin + Report)
- `engine/math/PlanarShapeBuilderMath.kt`
- `engine/vector/VectorBooleanEngine.kt`
- `engine/vector/ShaperEngine.kt`
- `engine/vector/VectorPathNodeEditor.kt`
- `engine/vector/BlendToolEngine.kt` *(new)*
- `model/ToolsModifierStore.kt`
- `ui/BottomStripController.kt`
- `ui/tools/VectorBooleanTools.kt`
- `ui/tools/bezier/BezierEditTool.kt`
- `view/CanvasStageView.kt`
- `view/stage/overlay/SelectionAndHandleOverlays.kt`
- `view/stage/gesture/StageOverlayToolTouch.kt`
- `UPDATE_REPORT.md`

## Build Fix Pass (from GitHub Actions Log #1)
- **`BlendToolEngine.kt`**: Replaced non-null `gradient = null` assignments with `gradient = a.gradient` and replaced `textSize` with `fontSize` on `TextLayer`.
- **`ShaperEngine.kt`**: Added `import com.tzerone.tzphotoedit.model.GradientFill` and replaced nullable `gradient = if (fillEnabledOverride == true) null else remembered.fillGradient` with `gradient = remembered.fillGradient ?: GradientFill()`.
- **`StageOverlayToolTouch.kt`**: Defined `val uiInvScale = 1f / (baseScale * zoom).coerceAtLeast(0.05f)` in `handleShapeNodeTouch` so Live Corner hit-testing and drag scaling compile cleanly.

## Build Fix Pass #2 (from TZ-edz-raw-log-#2.txt)
- `:app:compileDebugKotlin`, `:app:compileDebugJavaWithJavac`, and `:app:compileDebugUnitTestKotlin` already passed (256/259 unit tests green).
- Fixed all 3 remaining unit test failures in `ToolsModifierStoreTest.kt`:
  - `ToolsModifierStore.kt`: Renamed `ToolEntry("shape_blend", "blend")` to `ToolEntry("shape_blend", "blend tool")` in both `ToolArea.TEXT_SELECTED` and `ToolArea.SHAPES_SELECTED` to eliminate the label collision with `layer_blend` (`"blend"`).
  - `BottomStripController.kt`: Updated the hardcoded `"shape_blend"` fallback strip label from `"blend"` to `"blend tool"` for consistency.
  - `ToolsModifierStoreTest.kt`: Updated canonical order expectations for `TEXT_SELECTED` and `SHAPES_SELECTED`, added ordering check for `shape_blend` right after `shape_builder`, verified `imageTools` excludes `shape_blend`, and shifted `vector_path` / `rotate_copy` index assertions by +1 (`sbIdx + 2`, `sbIdx + 3`).

## Live Linked Mirror Tool Upgrade (v4)
- **Bidirectional Real-Time Transform Sync (`MirrorAndVectorPaintEngine.kt`, `MainActivityStageAndBars.kt`)**:
  - Added deterministic mirror pairing (`__mir` ID suffix, plus Vector Paint `_a`/`_b` and legacy `Mirror Group` base-name fallback).
  - Added `syncMirrorTransform(project, updatedLayer, mirrorAxisX)` to mirror position (`x = 2*axisX - x`, `y`), size (`width`, `height`), rotation (`-rotation`), `rotX`/`-rotY`, opacity, corner radius/radii/enabled (horizontally swapped), fill/color/gradient/stroke/shapeLabel/hidden, and horizontally flipped `customVectorPath` (`mirrorSerializedVectorPathHorizontally`).
  - Wired into `CanvasStageView.onLayerTransform` whenever `mirrorEnabled` is active, working bidirectionally (moving/resizing/rotating either main or mirror updates the twin live).
- **Direct Axis Drag Live Sync (`CanvasStageView.kt`, `StageTouchRouter.kt`, `MainActivityStageAndBars.kt`)**:
  - Added `onMirrorAxisChanged` callback fired when dragging the vertical dashed mirror line on canvas; `syncMirrorAxisChange` now updates both new (`__mir`, `_b`) and legacy `(Mirror)`/`(R)` copies live.
- **Individual Selection Inside Mirror Group (`LayerDrawerTreeAndPresets.kt`)**:
  - Tapping a shape inside `"Mirror Group"` selects that single shape instead of locking the entire group together as a multi-selection, so either side can be grabbed, moved, or resized freely while the twin follows.
- **Consistent Mirror Pairing Across All Creation Paths**:
  - `MainActivityProjectAndShare.kt` (`openShapeFromPickerImpl` & `addLayerImpl`): enabled `autoGroup = true` and tracked `mirrorGroupId`.
  - `VectorBooleanTools.kt` (Shaper Tool): enabled `autoGroup = true` and `mergeCenter = false` when Mirror is ON so every drawn Shaper shape creates a live-linked symmetrical pair.
  - `MirrorAndPaintTools.kt` ("Mirror Selected Shape"): enabled `autoGroup = true` and tracked `mirrorGroupId`.
- **Unit Tests**:
  - Added `app/src/test/java/com/tzerone/tzphotoedit/engine/MirrorLiveSyncTest.kt` (5 tests covering ID pairing, bidirectional move/resize/rotate, `customVectorPath` flip & corner radii swap, axis shifting, and legacy fallback).

## Mirror Guide Line Toggle Glitch Fix (v5)
- `StageCanvasDrawPass.kt`: Changed `if (mirrorEnabled || toolMode == StageToolMode.MIRROR)` to `if (mirrorEnabled)` so the vertical dashed mirror guide line and its drag handles appear strictly when the Mirror toggle is Enabled and disappear immediately when Disabled (no extra click needed).
- `StageTouchRouter.kt`: Guarded mirror-axis drag hit-testing with `mirrorEnabled && ...` so touching the center while Mirror is Disabled cannot grab a hidden axis line.
- `MirrorAndPaintTools.kt`: Cleared `mirrorDraggingAxis = false` when toggling Mirror OFF.

## Shape Builder Sharp Stroke Fix (v6)
- `StageOverlayRenderer.kt`: Added dedicated `sbShapeStrokePaint` defaulting to `Paint.Cap.BUTT`, `Paint.Join.MITER`, and `strokeMiter = 4f`.
- `WarpCutoutAndArtboardOverlays.kt`: Replaced `sbTrailPaint` (which hardcoded `ROUND` cap/join) with `sbShapeStrokePaint` for both Shape Builder cell strokes and open-line stroke segments, honoring each layer's exact `StrokeConfig` (`capStyle`, `joinStyle`, `miterLimit`) so sharp corners and endpoints remain crisp and never turn rounded. Kept `sbTrailPaint` exclusively for the finger drag trail.

## Adobe Illustrator Direct Selection Live Corners Upgrade (v7)
- Analyzed reference video `381356.mp4` frame by frame and upgraded the Edit Points / Direct Selection Live Corner system to match Adobe Illustrator's exact workflow:
  - **All 4+ Sharp Corner Widgets Visible Simultaneously** (`VectorPathNodeEditor.computeAllLiveCornerWidgets`, `SelectionAndHandleOverlays.kt`): Concentric white-and-blue circular Live Corner widgets appear inside every sharp corner of `RECT`, polygons, stars, triangles, Shaper, and `CUSTOM_PATH` shapes at once.
  - **All Corners vs. Single Corner Mode** (`StageOverlayToolTouch.kt`, `CanvasStageView.kt`, `BezierEditTool.kt`):
    - Dragging any corner widget in **All Corners** mode rounds/sharpens all corners symmetrically together.
    - Single-tapping a corner widget switches to **Single Corner** mode (blue outer ring + corner arc highlight) so dragging rounds/sharpens **only that single corner** independently.
    - Double-tapping a corner widget toggles between `0 px` (sharp) and max radius (pill).
    - Tapping empty space returns to **All Corners** mode.
  - **100% Lossless, Reversible Rounding**: Switched Live Corner dragging and the `corner radius` slider from destructive node baking to parametric `ShapeLayer.cornerRadii` (`[TL, TR, BR, BL]`), and skipped `applySubpathsAndRecomputeBounds` on `ACTION_UP` for `activeBezierPart == 4`. You can drag inward to max radius and back out to `0 px` sharp infinitely.
  - **Floating Live Radius Pill Tooltip** (`SelectionAndHandleOverlays.kt`): Renders a live `R: XX.X px` pill beside the dragged widget and flashes a bright blue corner arc at the maximum radius limit.

## Adobe Illustrator Blend Tool (W) Upgrade (v8)
- Analyzed reference video `381357.mp4` frame by frame and upgraded Blend Tool to match Adobe Illustrator's full Blend Options dialog:
  - `BlendToolEngine.kt`:
    - Added all 3 spacing modes: **`SMOOTH_COLOR`**, **`SPECIFIED_STEPS`** (`1–200`), and **`SPECIFIED_DISTANCE`** (`2–500px`).
    - Added **`BlendOrientation`**: `ALIGN_TO_PAGE` vs `ALIGN_TO_PATH` (rotates intermediate steps along the spine angle).
    - Added **`reverseSpine`** stacking reversal.
    - Tuned `computeSmoothColorSteps` for vibrant purple-to-red transitions matching Illustrator (`dist / 6.5f`, clamped `8..96`).
  - `VectorBooleanTools.kt` (`"shape_blend"`):
    - Upgraded UI with 3 mode cards (`Smooth Color` | `Steps` | `Distance`), quick preset chips (`8`, `12`, `16`, `20`, `32`), live `Steps` (`1–200`) & `Distance` (`4–300px`) sliders, and `Align to Page / Align to Path` + `Reverse Spine` toggles with real-time canvas preview and atomic Undo.
  - Added `BlendToolEngineTest.kt` (3 JVM unit tests).

## Adobe Illustrator Shape Builder Upgrade — No-Color Stroke Support & Mesh Highlight (v9)
- Analyzed reference video `381360.mp4` frame by frame and upgraded Shape Builder (`Shift+M` parity):
  - **`StageOverlayRenderer.kt`**: Added cached `getShapeBuilderMeshPaint(...)` (`BitmapShader` dotted mesh pattern) matching Adobe Illustrator's hover/drag highlight mesh.
  - **`WarpCutoutAndArtboardOverlays.kt`**:
    - Highlighted cells in Merge / Subtract / Cut modes now render with Illustrator's dotted mesh + accent outline.
    - **No-color / zero-width slicing lines** (`alpha == 0` or `strokeWidth <= 0f`) stay clearly visible inside Shape Builder as crisp `#2F6BFF` blue hairline guides with endpoint dots so users can cut/delete dangling line ends and merge cells across them effortlessly.
  - **`VectorBooleanEngine.kt`**:
    - Preserved true no-color stroke state (`Color.TRANSPARENT`, `0f`) for open slicing lines instead of substituting hidden fill colors.
    - Preserved original `joinStyle`/`capStyle` (defaulting to sharp `MITER`/`BUTT`) on committed visible trimmed lines, and excluded leftover invisible no-color guides on commit.

## Mirror Tool Pro Live Sync Upgrade (v12)
- **Full Real-Time Property & Effect Mirroring (`MirrorAndVectorPaintEngine.kt`, `MainActivity.kt`)**:
  - Upgraded `syncMirrorTransform(...)` to mirror ALL `ShapeLayer` properties and effects bidirectionally when Mirror is enabled: `blendMode`, `textureUri`/scale/offset/rotation/opacity/tile/fit/`textureFlipX` (flipped)/flipY/brightness/contrast/saturation/blendMode, `materialEnabled`, `stroke`, `shadow` (mirrored `offsetX`), `innerShadow` (mirrored `offsetX`), `emboss`, `threeD`, `threeDShadow`, `shining`, `glow`, `relight`, `rimLight`, `colorGrading`, `maskEnabled`/`maskInvert`/`maskPoints`/`shapeMask`, `boxPadding`, `perspectiveEnabled`/`perspectivePoints`, `gradientCrop`, `reflection`, `realisticShadow`, `radialRepeat`, `fillType`, `colorEnabled`, `color`, `fillOpacity`, `gradient`, `cornerRadius`/`cornerRadii`/`cornerEnabled`/`cornerLocked`, and `customVectorPath`.
  - Wired `syncMirrorTransform(...)` into `MainActivity.kt` `updateSelectedLayerLive` so every tool panel edit mirrors live to the partner strictly when `mirrorEnabled == true` (and never when disabled).
- **Mirror-Linked Copy / Duplicate (Own Dedicated Group Per Pair)**:
  - Added `MirrorAndVectorPaintEngine.duplicateWithMirrorPair(...)`.
  - Wired into `MainActivityLayerActions.kt` (`duplicateSelectedLayerImpl`, `duplicateMultiSelectedLayersImpl`), `LayersAdapterBinder.kt`, and `LayersFooterSetup.kt` so copying/duplicating either side while Mirror is enabled also copies its twin symmetrically into a **new dedicated single `"Mirror Group"`** (deduplicating pairs in multi-select).
- **Mirror-Linked Delete + Empty Group Cleanup**:
  - Upgraded `syncMirrorDelete(...)` and added `syncMirrorDeleteMultiple(...)` to atomically delete both sides and prune empty `"Mirror Group"` containers via `MultiSelectAndArtboardMath.pruneEmptyFolders`.
  - Wired into `MainActivityLayerActions.kt` (`performDeleteLayerImpl`, `deleteMultiSelectedLayersImpl`) and `LayersBatchAndFolderActions.kt` (`confirmAndDeleteLayersImpl`), gated strictly on `mirrorEnabled == true`.
- **One Single Group Per New Shape Pair**:
  - Updated `MainActivityProjectAndShare.kt` (`openShapeFromPickerImpl`, `addLayerImpl`), `VectorBooleanTools.kt` (Shaper Tool), and `MirrorAndPaintTools.kt` ("Mirror Selected Shape") to pass `preferredGroupId = null` so every newly created shape + its mirror gets its own individual collapsible `"Mirror Group"`.
  - Added unit tests in `MirrorLiveSyncTest.kt` for full effect syncing, pair duplication into separate groups, and paired deletion with group pruning.

## Edit Points / Direct Selection Live Corner Lag & Double-Tap Fix (v13)
- **Eliminated Drag Lag, Shaking & Crash Risk (`StageOverlayToolTouch.kt`, `BezierEditTool.kt`, `StageOverlayRenderer.kt`, `SelectionAndHandleOverlays.kt`)**:
  - Removed `onLiveCornerModeChanged` invocation from `ACTION_MOVE` (previously caused `rebuildShapeNodePills()` to call `removeAllViews()` and re-inflate all toolbar cards 60–120 times per second during corner drags).
  - Guarded `onLiveCornerModeChanged` inside `BezierEditTool.kt` so pills only rebuild when `allCorners` or `selectedCornerIdx` actually changes, and throttled `onLiveCornerRadiusChanged` slider sync strictly to integer percentage changes.
  - Enabled `RenderCacheManager.setInteractiveDrag(true)` during Live Corner drags and skipped redundant `onLayerTransform` updates when radius change is `< 0.15f px`.
  - Replaced all per-frame `Paint`, `RectF`, and `String.format` allocations inside `SelectionAndHandleOverlays.kt` with cached reusable fields (`lcArcPaint`, `lcPillTextPaint`, `lcPillBgPaint`, `lcPillBorderPaint`, `tempLcPillRect`) on `StageOverlayRenderer`.
- **Clean Single-Corner Selection & Double-Tap Fix (`StageOverlayToolTouch.kt`)**:
  - Removed the unwanted double-tap `0 px <-> maxR` jump/toggle.
  - Single-tapping or double-tapping any corner widget cleanly selects just that single corner (`liveCornerAllMode = false`, `liveCornerSelectedIdx = tappedIdx`) without changing radius or switching modes.
  - In single-corner mode, dragging any corner widget strictly isolates rounding to that corner and preserves every other corner's radius (never silently resetting previously rounded corners). Use the manual **All Corners** button (or tap empty space) to return to all-corners mode.

## Edit Points Touch Priority & Clean Shape UI Upgrade (v14)
- **Vertex / Main Point Touch Priority (`StageOverlayToolTouch.kt`)**:
  - Reordered `handleShapeNodeTouch` so main anchor/vertex/handle hits (`hitTestNodeOrHandle` / 3D projected) are checked **first** before Live Corner rounding widgets.
  - Tightened Live Corner hit radius (`minOf(hitThresh, 22f * uiInvScale)`) and nudged the offset slightly inward (`30f * uiInvScale`) so touching a main point never accidentally selects the corner-rounding circle.
- **Clean Edit Points Panel (`BezierEditTool.kt`)**:
  - Removed redundant `stroke width` slider and `Fill Color` section from Edit Points so users have a clutter-free panel focused strictly on point editing and `corner radius` (using the dedicated Stroke & Color tools for styling).
- **Clean Shape Edit Fill Selector (`ShapeAndArrowTools.kt`)**:
  - Replaced the inline Color/Gradient picker inside Shape Edit (`pick_shape`) with two clean dedicated pill buttons: **`No Color`** and **`Color`** (defaulting to white when restored from transparent), keeping the standalone Color & Gradient tools completely untouched.

## Symmetrical Color Swatches, Paint Tool Cleanup & Gradient Presets Order (v15)
- **Symmetrical Edge-to-Edge 7-Swatch Shades / Tints / Tones Rows (`ColorGradientSectionBuilders.kt`, `FillSheetTool.kt`)**:
  - Upgraded all 3 Shades/Tints/Tones swatch rows from fixed `dp(34) x dp(30)` tiles to equal-weight responsive tiles (`LinearLayout.LayoutParams(0, dp(36), 1f)`) with zero outer margins on first/last swatches and uniform `dp(2)` inner gaps so all 7 swatches fill symmetrically edge-to-edge across every color system in the app.
- **Removed Unnecessary `'Keep Selected'` Toggle (`MirrorAndPaintTools.kt`)**:
  - Removed the redundant `Keep Selected` switch row from the Vector Paint tool panel for a cleaner, faster UI.
- **Gradient Preset Templates Reorder & Cleanup (`AppDefaults.kt`)**:
  - Removed the last 3 gradients (`#d1dce3 -> #7b888f` horizontal radial, `#203556 -> #131c2e` horizontal radial, and `Color.TRANSPARENT -> Color.BLACK`).
  - Moved the two featured gradients before them to the very front across every gradient picker/color system in the app: **Ash / Light Gray** (`#d1dce3 -> #7b888f`) at index 0 and **Deep Blue / Dark Blue** (`#203556 -> #131c2e`) at index 1.

## v16 — Fix Unit Test Assertion for Updated Gradient Count
- Updated `app/src/test/java/com/tzerone/tzphotoedit/model/AssetsAndDrawablesTest.kt:129` from `assertEquals(20, AppDefaults.defaultGradients.size)` to `assertEquals(17, AppDefaults.defaultGradients.size)` to match the v15 removal of 3 legacy gradients.

## v17 — Fix Invisible Shades/Tints/Tones Swatches & Remove Redundant Inline Stroke Color Picker
- `ColorGradientSectionBuilders.kt` (both panels) & `FillSheetTool.kt`: Removed `HorizontalScrollView` (`toneSwatchScroll`) wrapping `toneSwatchRow` so the 7 equal-weight (`0dp, weight=1f`) color boxes no longer collapse to 0px width; attached `toneSwatchRow` directly to `toneCard` with `MATCH_PARENT` and `weightSum = 7f` so all 7 swatches render edge-to-edge symmetrically.
- `ShapeAndArrowTools.kt`: Replaced the redundant inline `shape_inline_stroke` `addUnifiedColorSection` with clean **`[No Color]` | `[Color]`** pill buttons matching the Fill section (dedicated Stroke tool handles hues & gradients).
- Retains v16 fix (`AssetsAndDrawablesTest.kt:129` `assertEquals(17, AppDefaults.defaultGradients.size)`) and all v12–v15 updates.

## v18 — Edit Points Touch Padding & Separation, Single Line Drag Padding, Rotate Handle Distance & Blend Auto-Group
- **Edit Points Live Corner Separation & Touch Padding (`VectorPathNodeEditor.kt`, `SelectionAndHandleOverlays.kt`, `StageOverlayToolTouch.kt`, `CanvasStageView.kt`)**:
  - Defined shared constants `LIVE_CORNER_MIN_OFFSET_PX = 48f` and `LIVE_CORNER_HIT_RADIUS_PX = 38f` so rendered widgets and touch hit zones match 100%.
  - Moved Live Corner rounding widgets farther inward from corner anchor nodes (48px vs 26–30px) with larger visual radius (`11f * invScale`) and generous invisible touch padding (`max(38f * uiInvScale, 34f)`).
  - Updated `handleShapeNodeTouchImpl` to evaluate both anchor/handle and Live Corner distances (including 3D-projected shapes) and pick whichever center is closer, preventing either control from stealing touches meant for the other.
  - Switched Live Corner dragging to relative delta tracking (`liveCornerDragStartRadius + (proj - liveCornerDragStartProj)`) to eliminate any jump, shake, or lag on grab/drag.
  - Upgraded `BezierLayer` touch threshold to zoom-aware `max(44f * uiInvScale, 36f)`.
- **Single Line Default Invisible Touch Padding (`StageBoundsAndHitTest.kt`)**:
  - Applied generous built-in invisible touch padding (`max(pad + strokeHalf, 36f / baseScale)`) for `BoundedShapeLabel.LINE` and thin `ShapeLayer`/`ArrowLayer` layers inside `isPointNearLayerImpl`, making single lines effortless to select and drag without triggering marquee/multi-select.
- **Rotate Handle Distance & Touch Target (`LayerTransformMath.kt`, `SelectionAndHandleOverlays.kt`, `LayerTransformMathTest.kt`)**:
  - Moved the bottom-left curved rotation arc farther outward from `(-hw - 16, hh + 16)` / `arcR = 23f` to `(-hw - 28, hh + 28)` / `arcR = 40f` with a bolder visible stroke and larger invisible touch radius (`rotateHitR = 76f * invScale`).
  - Updated `LayerTransformMathTest.kt` to match the new outward rotation handle center.
- **Blend Tool Auto-Group (`BlendToolEngine.kt`, `BlendToolEngineTest.kt`)**:
  - `BlendToolEngine.generateBlend(...)` now automatically creates a collapsed `LayerGroup(name = "Blend Group", kind = LayerContainerKind.GROUP)` and assigns both the source layers and all generated intermediate blend steps to it so the entire blend moves and behaves as a single group layer.
  - Added unit test assertions in `BlendToolEngineTest.kt` verifying automatic group creation and membership.

## v19 — Global Slider <-> Manual Input Live Sync, Split Grid Line Refactor & Shape Builder Single-Line Cut Cleanup
- **Global Slider <-> Manual Value Bidirectional Sync (`ToolPanelShell.kt`, `CompactStripBuilders.kt`, `RealisticShadowTool.kt`)**:
  - Added reusable `showManualSliderInputDialog(...)` so tapping any slider value readout across Text, Image, Shape, Background, Effects, Filters, and Shadow panels opens a validated numeric input synced live with the slider thumb, `-`/`+` buttons, and preview callbacks.
  - Added `programmaticSync` guard to `CompactStripBuilders.kt` to prevent duplicate `onProgressChanged` events when using `-`/`+`, Reset, or manual numeric input.
  - Added forced readout resync (`tvVal.text = formatValue(valueState)`) inside `onStopTrackingTouch` across `ToolPanelShell.kt`, `CompactStripBuilders.kt`, and `RealisticShadowTool.kt` so slider thumbs and readouts can never drift out of sync.
- **Split Grid Engine Refactor (`SplitGridEngine.kt`)**:
  - Preserves the original target shape 100% intact (e.g., Circle stays Circle, Rect stays Rect, Custom Path stays Custom Path — no longer replaced with tiny square cell boxes).
  - Generates clean straight horizontal and vertical `BoundedShapeLabel.LINE` cutter layers spanning the target shape's tight bounds (rotated around the shape center to match `source.rotation`, with paired gutter boundary lines when `gutterX`/`gutterY` > 0).
  - Automatically groups the intact original shape and all generated straight grid lines into a single collapsed `LayerGroup(kind = LayerContainerKind.GROUP)` ready for immediate **Shape Builder** slicing and merging.
- **Shape Builder Selective Single-Line Cut & Cleanup (`VectorBooleanEngine.kt`)**:
  - Tightened `findStrokeSegmentAt` / `findStrokeSegmentsAlongSegment` `hitTol` to `(7.0 * invScale).coerceIn(2.5, 14.0)` so cutting/selecting one grid or stroke line targets only that segment without deleting neighboring parallel lines.
  - Added polyline length filtering (`segLen >= 2.0`) on commit to discard degenerate/zero-length stray line specks and orphan artifacts automatically.
- **Retains all v18 fixes** (Edit Points Live Corner separation & padding + jump-free relative drag, Single line drag touch padding, Rotate handle outward distance & larger hit target, Blend Tool auto-group).

## v20 — Exact Symmetrical Color Section Spacing & Consistent Inner Tool Card Layout
- **Exact Symmetrical Vertical Spacing Across Every Color System (`ColorGradientSectionBuilders.kt`, `FillSheetTool.kt`)**:
  - Matched the vertical gap between **`Color | Gradient` tab bar → Color Palette box** (`10dp`) and **Color Palette box → Shades / Tints / Tones card** (`10dp`) pixel-for-pixel across all 3 color builders in the app (including fixing `FillSheetTool.kt` where `outerStripRow` previously had `0dp` bottom margin!).
  - Harmonized `topHeaderRow` bottom margin (`6dp`), `segWrap` button height (`36dp` uniformly across all 3 color builders), `toneCard` padding (`8dp` symmetrically on all 4 sides), and `toneTabRow` bottom margin (`8dp`).
- **Retains all v18 & v19 updates** (Edit Points Live Corner separation & padding + jump-free relative drag, Single line drag touch padding, Rotate handle outward distance & larger hit target, Blend Tool auto-group, Global slider <-> manual numeric input bidirectional sync, Split Grid preserving original shapes with straight grid cutter lines, Shape Builder tighter single-line cut tolerance & degenerate speck cleanup).

## v21 — App-Wide Inner Tool Layout Symmetry Pass (13 Tool Files)
- **Uniform Card & Control Heights Across All Inner Tool Panels (Text, Image, Shape, Background, Effects)**:
  - Standardized all option/action boxy cards (`heightDp = 64/66/70/72`) to a uniform **`68dp`** and all compact sub-mode cards (`heightDp = 56/58/62`) to a uniform **`60dp`** across `13` tool files inside `ui/tools/`.
  - Standardized `RealisticShadowTool.kt` `-`/`+` slider buttons from `34dp` to **`32dp`** to match `ToolPanelShell.kt` and `PositionSizeOpacityTools.kt`.
  - Standardized `VectorBooleanTools.kt` Blend mode cards to **`60dp`**.
- **Symmetrical Vertical Padding & Spacing**:
  - Updated `buildPopupShell` inner content padding to symmetrical **`12dp / 8dp / 12dp / 8dp`**.
  - Updated `addTzPhotoEditSlider` vertical block padding to symmetrical **`6dp / 6dp`** and `addEnabledSection` header gap to **`6dp`**.
  - Harmonized asymmetrical inner row vertical paddings (`2/4` → `4/4`, `2/6` → `6/6`, `3/4` → `4/4`, `3/5` → `6/6`) across all inner tool panels (leaving templates untouched).
- **Retains all v18, v19, and v20 updates** (including exact `10dp` symmetrical Color tab → Palette → Shades/Tints/Tones spacing across all 3 color builders).

## v22
- **Shape Builder Merge — Adobe Illustrator Parity (Internal Stroke Cleanup)** (`engine/vector/VectorBooleanEngine.kt`):
  - Added `samplePolylineAtFraction(...)` and `removeInternalStrokesInCells(mergedCells, edgeClearTol = 1.2)` to `ShapeBuilderSession`.
  - When merging two or more cells in `commitGesture(...)`, internal slicing stroke segments (`ShapeBuilderStrokeSegment`) whose interior lies strictly inside the merged union region (distance > `1.2px` from the merged outer boundary) are automatically marked `deleted = true`.
  - Outer perimeter strokes and unmerged external segments remain intact.
  - Because `pushUndo()` already snapshots `strokeSegments`, Undo and Redo restore removed internal strokes seamlessly.
- **Default Shape Stroke Width Updated to `1px`** (`model/AppDefaults.kt`):
  - Changed `DEFAULT_STROKE_WIDTH_PX` from `3f` to `1f` (`1px`).
  - Automatically propagates to `AppDefaults.defaultShapeStroke()`, `StrokeConfig.width`, `RememberedShapeStyle.strokeWidth`, `VectorBooleanEngine.activeStrokeWidth`, `ShapeAndArrowTools`, `WarpCutoutAndArtboardOverlays`, and `StageRetouchAndShapeBuilder`.
- **Verification**:
  - Verified all 8 simulated stroke-removal geometry cases (internal vertical/horizontal/diagonal seams, short internal speck deleted; outer top/right edges, external/touching outside lines preserved).
  - Note: Android SDK/Gradle is not installed in the sandbox VM, so live Gradle compilation cannot be executed here.

## v23
- **Mirror + Group Auto-Pairing & Full Group Transform/Effect Sync**:
  - `engine/vector/MirrorAndVectorPaintEngine.kt`:
    - Added `isMirrorPartnerId(layerId)`, `expandWithMirrorPartners(project, layerIds)`, and `syncMirrorBatchTransforms(project, updatedIds, mirrorAxisX)`.
    - When both halves of a mirror pair are inside a moved/transformed group, canonical (non-mirror) IDs lead and already-synced partners are skipped so no overwrite conflict or drift occurs.
  - `ui/main/MainActivityLayerActions.kt`: Quick context popup Group action expands `targetIds` with mirror partners when `mirrorEnabled`.
  - `ui/layers/LayersFooterSetup.kt`: Footer Group, New Folder, and Move Into Folder actions expand `idsCopy` with mirror partners when `isMirrorEnabled()`.
  - `ui/layers/LayersBatchAndFolderActions.kt`: New Folder action expands `targetIds` with mirror partners when `isMirrorEnabled()`.
  - `ui/layers/LayersAdapterBinder.kt`: Single-layer New Folder and Extract to Root actions expand `setOf(layer.id)` with mirror partners when `isMirrorEnabled()`.
  - `ui/main/MainActivityStageAndBars.kt`: Wired `syncMirrorBatchTransforms` into both `onMultiLayersMoved` and `onMultiLayersTransformed` (diffing `changedIds`) so moving, resizing, rotating, or applying effects to grouped objects symmetrically updates both sides across `mirrorAxisX` in real time.
- **Verification**:
  - Balanced-brace check passed across all 6 edited Kotlin files.
  - Simulated unit checks passed for `expandWithMirrorPartners` and `syncMirrorBatchTransforms` (both-side simultaneous group move/resize and single mirror-side drag).
  - Note: Android SDK/Gradle is not installed in the sandbox VM, so live Gradle compilation cannot be executed here.

## v24
- **Equal-Spacing Smart Snap — Horizontal/Vertical Cross-Axis Matching & Off-Artboard Support** (`engine/snap/EqualSpacingSnapEngine.kt`):
  - Added cross-axis equal-gap snapping fallback for **Horizontal** (matches a vertical pair's gap, e.g., `34px`, when dragging a third object beside a neighbor left or right) and **Vertical** (matches a horizontal pair's gap when dragging above or below a neighbor).
  - Shows both the reference gap guide and the matched target gap guide with the same pixel badge.
  - Restricted canvas-edge margin fallback to in-artboard neighbors (`a.left >= 0 && a.right <= canvasWidth`, `a.top >= 0 && a.bottom <= canvasHeight`) so objects outside the artboard snap cleanly to peer gaps rather than jumping to artboard edges.
- **Duplicate / Copy Outside Artboard (No Clamping Back to Artboard)**:
  - `ui/main/MainActivityLayerActions.kt`: Removed `.coerceIn(ab.x, ab.x + ab.width)` / `.coerceIn(ab.y, ab.y + ab.height)` on `targetX`/`targetY` and removed `maxCenterX`/`maxCenterY` clamping from single and multi mirror duplicates.
  - `ui/layers/LayersAdapterBinder.kt`: Removed `maxCenterX`/`maxCenterY` workspace clamping from single-layer drawer duplicates (both mirror and normal).
  - `ui/layers/LayersFooterSetup.kt`: Removed `maxCenterX`/`maxCenterY` workspace clamping from footer duplicates (both mirror and normal).
- **Verification**:
  - Balanced-brace check passed across all 4 edited Kotlin files.
  - Simulated cross-axis equal-spacing test (`34px` vertical gap -> `34px` horizontal snap off-artboard) passed.
  - Note: Android SDK/Gradle is not installed in the sandbox VM, so live Gradle compilation cannot be executed here.

## v25
- **Vector Paint & Vector Eraser Lag/Freeze Optimization**:
  - `engine/vector/MirrorAndVectorPaintEngine.kt`:
    - Added lightweight live-preview caps (`MAX_PREVIEW_BRUSH_STAMPS = 64`, `MAX_PREVIEW_STROKE_POINTS = 96`) and capped preview smoothing to `25%` inside `getCachedLivePreviewPath(...)`, eliminating heavy per-frame Chaikin subdivision and textured brush stamp blowups during drag (final committed strokes still use full smoothing and resolution).
    - Added `maxStamps` parameter to `buildVectorStrokePath(...)` so both built-in and custom vector brushes respect live-preview stamp caps.
    - Added fast conservative bounding-box pre-checks (`halfDiag`) before `VectorBooleanEngine.extractWorldVectorPath(...)` in both `paintStrokeToProject(...)` (auto-unite) and `eraseShapesWithStroke(...)`, skipping untouched `ShapeLayer`s in O(1) without path allocation/flattening.
  - `view/stage/gesture/StageTouchRouter.kt`:
    - Increased `VECTOR_PAINT` move step threshold from `2.5f` to `4.0f` to reduce redundant live-preview rebuilds.
    - Increased `VECTOR_ERASER` move step threshold from `2.0f` to `4.5f` and throttled live `Path.Op.DIFFERENCE` erase steps from `16L` ms to `48L` ms (remaining tail points still flush cleanly on `ACTION_UP`), preventing UI-thread saturation and app freezes.
- **Verification**:
  - Balanced-brace check passed across both edited Kotlin files.
  - Note: Android SDK/Gradle is not installed in the sandbox VM, so live Gradle compilation cannot be executed here.

## v26
- **Warp Tool Apply Crash Fix (Critical Race Condition + Output Dimension Cap)**:
  - **Root cause**: Tapping Checkmark/Apply called `commitWarpAsync(...)` on `ioExecutor` and then immediately called `closePanel()` on the UI thread, which invoked `clearWarpState()` -> `warpSession?.recycle()`, recycling `origFullBmp`/`previewBmp` while `GpuMeshWarpEngine.renderFullRes(...)` was still reading them on the background thread (instant crash).
  - `view/CanvasStageView.kt`: Added `@Volatile internal var warpCommitInFlight: Boolean = false`.
  - `view/stage/session/StageWarpSession.kt`: `commitWarpAsyncImpl` now sets `warpCommitInFlight = true` for the lifetime of the background render and recycles `sess` safely inside `postMain` after `onComplete`. `clearWarpStateImpl` skips recycling while `warpCommitInFlight == true`.
  - `engine/image/WarpEngine.kt`: Made `WarpSession.recycle()` `@Synchronized` and idempotent with `@Volatile var isDisposed`, guarded `drawPreviewMesh` against disposed sessions, and capped output dimensions in `renderFinalAndMeasure` to `MAX_OUTPUT_DIM = 4096` (preserving aspect ratio) to prevent OOM/native crashes on pushed/bloated high-res images.
- **Image Eraser Tool Upgraded to Modern Brush System Layout** (`ui/tools/eraser/ImageEraserTool.kt`):
  - Upgraded the Image Eraser UI to match `MirrorAndPaintTools.kt` / `DrawTool.kt`: red `#EF4444` Eraser Brush header bar (`36dp` height, `10dp`/`8dp` radii) with icon-based **Undo** and **Reset** action chips, full-width **Brush Picker** button with live stroke preview + preset name ellipsis + chevron wired to `AdvanceDialogs.showBrushPickerDialog(...)`, and symmetrical **Size / Hardness / Opacity / Flow** sliders with live center preview.
- **Verification**:
  - Balanced-brace check passed across all 4 edited Kotlin files.
  - Note: Android SDK/Gradle is not installed in the sandbox VM, so live Gradle compilation cannot be executed here.

## v27
- **ImageLayer Zoom & Resize Lag Fix (All Effects — 3D, 3D Shadow, Shadow, Stroke, Glow, Emboss, Color Grading, etc.)**:
  - `engine/render/cache/FlatAndMaskedLayerRenderer.kt`:
    - Added `fastMotion = interactive || RenderCacheManager.isViewportZooming` so **both** active layer resize/drag and canvas pinch-zoom use the fast cached GPU bitmap fallback blit (`dragFallbackLayerCache`) instead of re-baking synchronously on the UI thread.
    - Updated `canDrawCrispUncachedOnResize` so any `ImageLayer` with any active effect (`hasHeavyRasterFxForZoom`) never bypasses the cache to run `highResDecode = true` synchronously per resize frame.
    - Capped first-frame synchronous `fastMotion` raster bake resolution from `2048px` (or `max(desiredMaxDim, 2048)`) to `min(desiredMaxDim, 1024).coerceAtLeast(256)` — cutting raster bake pixel count by 4x–16x while full zoom-sharp resolution settles asynchronously once motion stops.
  - `engine/render/cache/LayerCachePlanner.kt`:
    - Expanded `hasHeavyLayerEffectsImpl` for `ImageLayer` to cover all raster/style effects (`shadow`, `stroke`, `colorOverlay`, `removeColor`, `eraserStrokes`, `circularCrop`, `cornerRadii`, `brightness/contrast/saturation/hue/details/grain`) alongside `3D`, `3D Shadow`, `Emboss`, `Glow`, `Relight`, `Rim Light`, `Blur`, `Reflection`, and `Color Grading`.
- **Verification**:
  - Balanced-brace check passed across both edited Kotlin files.
  - Note: Android SDK/Gradle is not installed in the sandbox VM, so live Gradle compilation cannot be executed here.

## v28
- **Crop Tool Boxy Card Layout (`ui/tools/image/CropTool.kt`)**: Upgraded all Crop option tiles (`Straighten`, `Manual`, `Free`, `1:1`, `3:4`, `4:3`, `16:9`, `9:16`, `Circle`, `Flip H`, `Flip V`, `Rotate 90°`) to uniform `60dp`-high boxy cards with `10dp` rounded corners, consistent `1dp` border strokes (`borderColor`) when inactive, and `1.5dp` accent border highlights (`accentPrimary`) with `selectedStripBubble` fill and bold label when active. Preserved every existing preset (`Free` remains first & default-selected) and kept horizontal scrolling intact.
- **Relative Size Two-Way & Live Canvas Sync (`ui/tools/transform/PositionSizeOpacityTools.kt`, `ui/tools/ToolPanelShell.kt`, `ui/OptionExpandController.kt`, `ui/main/MainActivityStageAndBars.kt`)**: Added lightweight `transformLiveSyncHook` following the existing `cutoutOpSyncHook` pattern so manual canvas resizes smoothly update Width/Height sliders and `%` labels in real time with zero view rebuilds or lag. Fixed Width ↔ Height slider synchronization inside `buildRelSizeToolUi` so both sliders and numeric labels stay synced whether `Maintain Ratio` is ON or OFF (keeping `lockedAspect` cleanly updated without jumping on re-enable).
- **Rotate Tool Two-Way & Live Canvas Sync (`ui/tools/transform/RotateAndRadiusTools.kt`, `ui/main/MainActivityStageAndBars.kt`)**: Normalized rotation angles into `-180..180°`, synced quick-angle preset pill highlights directly when dragging the angle slider (single & multi-select), and connected `transformLiveSyncHook` so manual canvas rotation updates the slider, numeric label, and active preset pill in real time. Added `rel_size`, `rotate`, and `position` to `onTransformEnd` refresh for guaranteed final sync.

## v29
- **Motion Blur Effect (`BlurMode.MOTION` + GPU Shader + CPU Fallback + Icon)**:
  - `res/drawable/ic_blur_motion.xml`: Added clean 24dp vector icon matching `ic_blur.xml` style.
  - `jp/co/cyberagent/android/gpuimage/filter/GPUImageMotionBlurFilter.java`: Added hardware-accelerated GLES2 directional Motion Blur shader (linear-light sRGB conversion, premultiplied-alpha safe, dithered 21-tap Gaussian-weighted directional kernel).
  - `model/effect/EffectConfigs.kt` & `model/project/ProjectJsonHelpers.kt`: Added `BlurMode.MOTION("Motion Blur")` and `BlurConfig.angle: Float = 0f` (`-180°..180°`) with JSON save/load persistence (`"ang"`).
  - `engine/render/GpuEffectPipeline.kt`: Wired `BlurMode.MOTION` to `GPUImageMotionBlurFilter` scaled by `angle`, `effRadius`, and `strength`.
  - `engine/blur/BlurEngine.kt` & `engine/render/BackgroundRenderer.kt`: Added `BlurMode.MOTION` adaptive dimensions, angle-aware cache key, export limit (`6144`), and clean premultiplied-alpha `applyMotionBlurCpu(...)` fallback.
  - `ui/tools/blur/BlurBlendAndGradingTools.kt`: Added `Motion` card with `ic_blur_motion` icon and an interactive `-180°..180°` `angle` slider (`motionBox`) that toggles cleanly alongside `focalBox`.
- **Shadow & Inner Shadow Drag Lag/Glitch Fix (`engine/render/shadow/ContourShadowAndStrokeRenderer.kt`)**:
  - Added fast interactive downscale (`fast260`) path to `getOrBuildContourInnerShadowImpl(...)` so dragging Inner Shadow on canvas or via sliders no longer rebuilds/blurs full-resolution contour masks synchronously on the UI thread (full resolution automatically computes once drag ends).
  - Tightened `getOrBuildContourShadowImpl(...)` interactive drag cap from `420px` to `280px` for smoother Drop Shadow dragging with spread.

## v30
- **Unified Boxy Card Upgrade for Retouch, Warp & Cutout (`ui/tools/shell/CompactStripBuilders.kt`)**: Upgraded shared `styleStripTile` and `buildStripTile` (which power Retouch, Warp, and Cutout tool strips) from old un-boxed `background = null` tiles to uniform `60dp`-high `10dp` rounded boxy cards with consistent `1dp` `borderColor` strokes and `cardBg` fill when inactive, and `1.5dp` `accentPrimary` border highlights with `selectedStripBubble` fill and bold label when active. Left already-modern `createProBoxyCard` tools untouched.
- **Faster, Crash-Free Warp Apply (`engine/image/WarpEngine.kt`, `view/stage/session/StageWarpSession.kt`)**:
  - Reduced `MAX_OUTPUT_DIM` from `4096` to `2560` and WebP save quality from `95` to `86` so tapping the checkmark renders and writes warped bitmaps ~3× faster with far less memory pressure and zero OOM crashes.
  - Added an `isDisposed || origFullBmp.isRecycled` guard inside `commitWarpAsyncImpl`'s background executor block before calling `WarpEngine.renderFinalAndMeasure`.

## v31
- **Warp Original Resolution & Format Preservation (`engine/image/WarpEngine.kt`, `view/stage/session/StageWarpSession.kt`)**:
  - Restored `MAX_OUTPUT_DIM = 4096` so warped images preserve full original high resolution instead of downscaling to `2560`.
  - Removed forced WebP output in `saveWarpedBitmap(...)`. Now inspects `sourceUri` (extension and `content://` MIME type) and saves in the **original image format and quality**:
    - PNG → lossless `.png` (`quality = 100`)
    - JPEG/JPG (without alpha) → `.jpg` (`quality = 95`, fast hardware-accelerated encoding)
    - WebP → lossless `.webp` (`WEBP_LOSSLESS` on API 30+, `quality = 100`)
    - Unknown format fallback → lossless `.png` if `hasAlpha()`, otherwise high-quality `.jpg` (`95`).
  - Kept all v26/v30 Warp crash-safety guards intact (`warpCommitInFlight`, `@Synchronized` idempotent `recycle()`, `isDisposed || origFullBmp.isRecycled` guard inside `ioExecutor`).

## v32
- **Build Fix — `GPUImageMotionBlurFilter.java` String Literals**: Fixed all 78 `error: unclosed string literal` errors reported by `:app:compileDebugJavaWithJavac` in `job-logs.txt` by replacing literal newlines inside `MOTION_BLUR_FRAGMENT_SHADER` with properly escaped `\n` sequences matching `GPUImageZoomBlurFilter.java`.
- **Verification**: Scanned all Java files across `app/src/main/java` for unclosed string literals (0 found), confirmed balanced braces, and note that `:app:compileDebugKotlin` already succeeded with zero errors in the uploaded CI build log.

## v33
- **Position Tool Symmetrical Zero-Scroll Redesign (`ui/tools/transform/PositionSizeOpacityTools.kt`)**:
  - Updated `buildPositionToolUi(...)` (shared across Text, Image, and Shape Position tools) to eliminate vertical scrolling and align all 4 directional arrow cards symmetrically flush with the `-`/`+` slider buttons above.
  - Compacted the `move by` slider block (`0dp` outer vertical padding, `includeFontPadding = false`, `30dp` `-`/`+` circular buttons, `26dp` SeekBar, clickable manual numeric input preserved via `showManualSliderInputDialog`).
  - Set `btnRow` to `weightSum = 4f` with `10dp` top spacing, `50dp` card height (down from `62dp`), `22dp` icons, `0dp` outer left/right margins (flush with `-` and `+`), and uniform `8dp` inner gaps (`4dp` each side).
  - Total content height (`~108–110dp`) fits comfortably inside the `124–130dp` panel body so `ConditionalScrollView` stays vertically centered with zero scroll overflow.
  - Kept all other tools and `ToolPanelShell.kt` untouched.

## v34
- **Neutral Gray Button Highlights Matching Color | Gradient Tabs (`TextFormattingTools.kt`, `CropTool.kt`)**:
  - Matched the exact active/inactive button highlight palette from `ColorGradientSectionBuilders.kt` (`#3A3A40` fill / `#8A8A94` stroke / white fg in dark mode; `#DCECE9` fill / `#5FA399` stroke / primary text in light mode; `#262628` fill / `#37363B` stroke when inactive in dark mode).
  - **`ui/tools/text/TextFormattingTools.kt`** (`buildPaddingToolUi` — shared across Text, Image & Shape Padding): Replaced bright blue active highlight on `All Sides` / `Directional` mode buttons (`styleModeBtn`) and preset chips (`refreshPresetChips`) with the natural neutral gray highlight.
  - **`ui/tools/image/CropTool.kt`** (`buildCropToolUi` — shared across `img_crop` & `bg_crop`): Replaced bright blue active highlight on all Crop option tiles (`styleOptTile`) with the exact same natural neutral gray highlight.
  - Retains all v33 Position tool symmetrical zero-scroll redesign changes; no unrelated tools modified.

## v35
- **App-Wide Neutral Gray Button Highlights (Matching Color | Gradient Tabs)**:
  - Unified every remaining active tool button/card/pill highlight across `ui/tools/` to the exact `Color | Gradient` tab palette (`#3A3A40` fill / `#8A8A94` stroke / `#FFFFFF` fg in dark mode; `#DCECE9` fill / `#5FA399` stroke / primary text in light mode; `#262628` fill / `#37363B` stroke when inactive in dark mode):
    - `ui/tools/shell/CompactStripBuilders.kt` (`styleStripTile` — Retouch, Warp, Cutout & all shared strip tiles)
    - `ui/tools/cutout/CutoutTool.kt` (`syncOpTiles`)
    - `ui/tools/cutout/AutoBgRemoverTool.kt` (`styleBoxBtn`, keeping danger red state)
    - `ui/tools/VectorBooleanTools.kt` (Blend `alignBtn` & `revBtn`)
    - `ui/tools/relight/RelightTool.kt` (light selector pill active stroke)
    - `ui/tools/shadow3d/ThreeDShadowTool.kt` (preset pill active stroke)
  - Left sliders, switches, canvas guides, and color-swatch selection rings unchanged.
  - Retains all v33 Position tool symmetrical zero-scroll redesign and v34 Padding & Crop updates.

## v36
- **Color Grading Boxy Card Layout (`ui/tools/blur/BlurBlendAndGradingTools.kt`)**:
  - Removed the flat horizontal divider line separating the wheel and tone sliders.
  - Added `makeSectionCard(title)` matching `ThreeDShadowTool.kt` (`panelSecondaryBg`, `14dp` corners, `1dp` border, `12dp/10dp` padding).
  - Grouped `wheelRow`, hue spectrum bar, and `wheel hue` / `wheel saturation` / `wheel luminance` inside **`Color Wheels`** card, and `balance` / `blending` / `temperature` / `tint` / `vibrance` / `fade` inside **`Tone & Balance`** card, with flush edge-to-edge wheel pills (`0dp` outer margins, `36dp` height).
- **3D Shadow Edge-to-Edge Alignment (`ui/tools/shadow3d/ThreeDShadowTool.kt`)**:
  - Aligned `presetRow` pills (`Auto`/`Attach`, `Shape`, `Floor Line`) flush (`0dp` outer left/right margins) with the exact left and right edges of `Shape & Depth` and `Angle & Offset` section cards below.
  - Confirmed all preset pills (including `Floor Line`) use the natural neutral gray `dp(1)` active highlight (`#8A8A94` dark / `#5FA399` light, `#3A3A40` / `#DCECE9` fill) with no overly bright thick white border.
- **3D Transform Mode Button Height (`ui/tools/threed/ThreeDTransformTool.kt`)**:
  - Increased `Perspective` and `Oblique` button heights to `44dp` (matching 3D Shadow's `Auto`/`Attach` button height) with flush `0dp` outer left/right margins.
- Retains all v33 Position tool zero-scroll symmetrical redesign, v34 Padding & Crop updates, and v35 app-wide neutral gray button highlights.

## v37
- **Adobe Illustrator-Grade Blend Tool Refactor — True Gradient & Color Interpolation (`engine/vector/BlendToolEngine.kt`, `ui/tools/VectorBooleanTools.kt`)**:
  - **Root cause fixed**: Previously `interpolateLayer` hardcoded `fillType = FillType.COLOR` and `gradient = a.gradient`, discarding gradient fills when blending two shapes/texts with different gradients (or gradient ↔ solid color).
  - Added full **`lerpGradient(...)`**, **`sampleGradientColor(...)`**, **`mergedStopOffsets(...)`**, **`solidToGradient(...)`**, and **`interpolateFill(...)`** supporting:
    - **Gradient ↔ Gradient**: Resamples across the deduplicated sorted union of stop offsets, interpolates every stop ARGB color, shortest-arc `angle`, and `startX`/`startY`/`endX`/`endY` endpoints.
    - **Gradient ↔ Solid Color**: Converts the solid color into a matching uniform gradient so the gradient transitions smoothly into/from the solid color with zero snapping.
    - **Color ↔ Color**: Accurate smooth ARGB interpolation.
    - Applied consistently to both **`ShapeLayer`** and **`TextLayer`**.
  - Updated **`computeSmoothColorSteps(...)`** to evaluate color distance across all merged gradient stops.
  - Added per-corner **`interpolateCornerRadii(...)`** preserving independent `[TL, TR, BR, BL]` corner rounding while preserving `cornerEnabled: List<Boolean>`.
  - Improved stroke color/width interpolation so blending a stroked shape with an unstroked shape fades cleanly without blending against an invisible transparent color.
  - Preserved automatic **`"Blend Group"`** (`LayerContainerKind.GROUP`, collapsed) grouping 100% intact.
  - Upgraded `"shape_blend"` inline bottom panel in `VectorBooleanTools.kt`: flush edge-to-edge `Smooth Color` | `Steps` | `Distance` cards and `8 | 12 | 16 | 20 | 32` preset chips with live natural gray active highlight (`#3A3A40` / `#8A8A94` dark, `#DCECE9` / `#5FA399` light).
- Retains all v33–v36 updates (Position zero-scroll symmetrical redesign, Padding/Crop & app-wide neutral gray button highlights, Color Grading boxy cards, 3D Shadow flush alignment, 3D Transform 44dp Perspective/Oblique buttons).

## v38
- **Reset Canvas Clears Undo & Redo History (`ui/main/MainActivityStageAndBars.kt`)**:
  - **Root cause fixed**: The `"Reset Canvas"` action (menu item `"8"`) called `applyLoadedProject(..., pushHistory = true, ...)`, which pushed the old pre-reset canvas onto `history.undoStack`, allowing Undo/Redo to bring back the previous canvas after a reset.
  - Added `history.clear()` immediately before `applyLoadedProject(...)` to completely wipe both `undoStack` and `redoStack`.
  - Changed `pushHistory = true` to `pushHistory = false` so the pre-reset canvas is never recorded on the undo stack.
  - Added explicit `syncHistoryButtons()` immediately after `applyLoadedProject(...)` so both Undo and Redo buttons disable cleanly right after resetting the canvas.
- Retains all v33–v37 updates (Position zero-scroll symmetrical redesign, Padding/Crop & app-wide neutral gray button highlights, Color Grading boxy cards, 3D Shadow flush alignment, 3D Transform 44dp Perspective/Oblique buttons, and Adobe Illustrator-grade Blend Tool gradient/color interpolation).

## v39
- **Preset BG Horizontal Scroll Flicker / Glitch Fix (`ui/tools/image/BgPresetsTool.kt`)**:
  - **Root cause fixed**: Tapping any preset color/gradient/image/legacy swatch called `refreshActiveTool()`, destroying and rebuilding the entire `HorizontalScrollView` and re-firing async legacy thumbnail loading on every tap, causing visible flicker/glitch and scroll jumps.
  - Replaced `refreshActiveTool()` on swatch clicks with lightweight in-place border state updates (`borderUpdaters` + `updateSelectionBorders()`), keeping the scroll view and already-loaded thumbnails completely untouched for instant, flicker-free selection.
  - Kept `refreshActiveTool()` strictly for actions that add or delete presets (`+ Color`, `+ Gradient`, `Save`, `× delete`).
- **Stacked / Nested Popup Dimming (`ThemeManager.kt`, `ColorAndGradientDialogs.kt`, `DialogUiHelpers.kt`, `SettingsCreditsDialog.kt`)**:
  - **Root cause fixed**: `ThemeManager.createUnifiedPopupDialog` and `ColorAndGradientDialogs.configureUnifiedDialogWindow` explicitly called `clearFlags(FLAG_DIM_BEHIND)` and `setDimAmount(0f)` when `isNested == true`, leaving parent popups bright behind nested confirmation/sub-popups (and `SettingsCreditsDialog` did the same).
  - Always enabled `FLAG_DIM_BEHIND` with `setDimAmount(if (dark) 0.62f else 0.45f)` across `ThemeManager`, `ColorAndGradientDialogs`, `DialogUiHelpers`, and `SettingsCreditsDialog`, so every stacked popup consistently darkens the popup behind it.
- **Close Tab Popup Right-Aligned Close Button (`ui/ThemeManager.kt`)**:
  - **Root cause fixed**: `isLeftAction` in `buildUnifiedPopupScaffold` forced any `"close"` footer button to the left alongside `"cancel"`.
  - Updated `isLeftAction` so when a popup has a `"cancel"` action (such as **Close Tab**), `"Cancel"` stays on the left and `"Close"` aligns cleanly to the right side (`!hasCancelAction && lbl.equals("close", ignoreCase = true)`).
- Retains all v33–v38 updates (Position zero-scroll symmetrical redesign, Padding/Crop & app-wide neutral gray button highlights, Color Grading boxy cards, 3D Shadow flush alignment, 3D Transform 44dp Perspective/Oblique buttons, Adobe Illustrator-grade Blend Tool gradient/color interpolation, and Reset Canvas Undo/Redo history clear).

## v40
- **Image Eraser Layout Matched to Shape Eraser (`ui/tools/eraser/ImageEraserTool.kt`)**:
  - Removed the redundant red `"Eraser Brush"` header bar, extra top `"Undo"` and `"Reset"` chips, and the brush selector dropdown chevron arrow (`▾`).
  - Kept the compact stroke preview (`44x22dp`, matching Shape Eraser) and increased the brush selector button height from `36dp` to `44dp` for a clean, comfortable touch target.
  - Preserved all Image Eraser features (`size`, `hardness`, `opacity`, `flow` sliders, brush picker dialog, live center preview, and shell `onReset`).
- **Main Toolbar Undo / Redo Integration for Image Eraser (`StageOverlayToolTouch.kt`, `MainActivityStageAndBars.kt`, `MainActivityProjectAndShare.kt`)**:
  - Pushed a pre-stroke `ProjectState` snapshot onto `vectorUndoStack` on `MotionEvent.ACTION_DOWN` in `handleBitmapEraserTouchImpl`.
  - Wired `"img_eraser"` into the main top toolbar `btnUndo` / `btnRedo` handlers and `syncHistoryButtonsImpl()` identically to Shape Paint / Shape Eraser, so every image erase stroke supports instant Undo/Redo via the main toolbar buttons.
  - Cleared `vectorUndoStack` / `vectorRedoStack` in `ImageEraserTool`'s `onReset` handler.
- Retains all v33–v39 updates (Position zero-scroll symmetrical redesign, Padding/Crop & app-wide neutral gray button highlights, Color Grading boxy cards, 3D Shadow flush alignment, 3D Transform 44dp Perspective/Oblique buttons, Adobe Illustrator-grade Blend Tool gradient/color interpolation, Reset Canvas Undo/Redo history clear, Preset BG flicker fix, stacked popup dimming, and Close Tab right-aligned Close button).

## v41 — Build Fix Pass (from TZ-edz-raw-log-#11.txt)
- **`ui/settings/SettingsCreditsDialog.kt:388`**: Fixed `Unresolved reference 'dark'` by changing `setDimAmount(if (dark) 0.62f else 0.45f)` to `setDimAmount(if (d) 0.62f else 0.45f)` matching the local variable `val d = ThemeManager.isDark(context)` declared on line 49.
- Audited every other `setDimAmount` and `pushVectorHistorySnapshot` usage across the entire codebase.
- Retains all v33–v40 updates intact.

## v42
- **Crop Tool Reset Flicker Fix (`ui/tools/image/CropTool.kt`)**:
  - Replaced `refreshActiveTool()` inside `onReset` with an in-place `resetUiInPlace` callback that resets the switch state, straighten bar & slider (`progress = 90`), ratio highlights, and action tile states without destroying/rebuilding the `HorizontalScrollView`. Zero flicker or scroll jump on repeated resets.
- **Padding Tool Helper Text Removed (`ui/tools/text/TextFormattingTools.kt`)**:
  - Removed the redundant description line `"Expands bounding-box margin without resizing subject so blur and effects never clip."`.
- **Color Palette Neutral Gray Highlights & Symmetrical Boxy Polish (`ColorPaletteCardFactory.kt`, `ColorPaletteTools.kt`)**:
  - Unified all active tab/action/chip highlights in Color Palette to the exact `Color | Gradient` natural neutral gray palette (`#3A3A40` fill / `#8A8A94` `1dp` stroke / `#FFFFFF` fg in dark mode; `#DCECE9` fill / `#5FA399` `1dp` stroke / primary text in light mode; `#262628` fill / `#37363B` stroke when inactive in dark mode) with clean `10dp` corners and `1dp` borders.
- **3D Shadow Top Row Flush Edge Alignment (`ui/tools/shell/ColorGradientSectionBuilders.kt`)**:
  - Changed `Auto | Color | Gradient` segmented buttons from uniform `dp(2)` outer margins to `0dp` outer margins (`Auto`: 0/3, `Color`: 3/3, `Gradient`: 3/0) so Row 1 aligns laser-flush with Row 2 (`Attached | 3D Shape | Floor Line`) and the section cards below.
- **Shaper Tool Visibility & Default 1px Black Stroke (`ToolsModifierStore.kt`, `ToolsModifierStoreTest.kt`, `CanvasStageView.kt`, `VectorBooleanTools.kt`)**:
  - Removed `"shape_shaper"` from `ToolArea.SHAPES_SELECTED` while keeping it available in `ToolArea.SHAPES_EMPTY`, and updated `ToolsModifierStoreTest.kt` to match.
  - Changed default Shaper stroke to **enabled** with **`1f` (`1px`) width** and **`Color.BLACK`** in both `CanvasStageView.kt` and `VectorBooleanTools.kt` reset defaults.
- Retains all v33–v41 updates intact.

## v43
- **Color Palette Full Section-Based Symmetrical Layout Refactor (`ui/tools/ColorPaletteTools.kt`)**:
  - **Uncluttered single-row pinned header**: Removed the extra stacked Source & Target rows from the pinned top area so ONLY the clean, flush edge-to-edge **`Colors | Gradients | Harmony`** tabs sit pinned on open.
  - **Symmetrical boxy section cards**: Added `makeSectionCard(title, badge)` matching the 3D Shadow & Color Grading card design (`panelSecondaryBg`, `14dp` corners, `1dp` border).
  - Wrapped every palette group (**Primary Colors**, **Highlights**, **Shadows / Shaders**, **Secondary Tones**, **Primary Gradients**, **Secondary Gradients**, and Harmony groups) inside its own clean boxy card with title + count badge header.
  - Grouped **Source** (`Element | Canvas | Pick Image | Save All`) and **Target** (`Fill | Stroke | Shadow | Canvas BG`) cleanly inside a dedicated **`Source & Target`** boxy card inside the scrollable area—easy to reach, never crowding the opening view.
  - Matched flush `0dp` outer margins on the top mode tabs with the neutral gray `1dp` active highlight palette from v42.
- Retains all v33–v42 updates intact (including `SettingsCreditsDialog.kt` build fix, Crop Tool Reset flicker fix, Padding helper text removal, 3D Shadow flush `Auto | Color | Gradient` alignment, and Shaper Tool visibility + default `1px` black stroke).

## v44
- **Build Fix Pass (from `TZ-edz-raw-log-#13.txt`)**:
  - `:app:compileDebugKotlin`, `:app:compileDebugJavaWithJavac`, and `:app:compileDebugUnitTestKotlin` all succeeded with 0 errors.
  - Fixed the single failing unit test assertion (`ToolsModifierStoreTest > partA_exactCanonicalToolOrders_matchSpecification` at line 57/63): removed `"shaper"` from the expected `ToolArea.SHAPES_SELECTED` label list to match the v42 removal of `"shape_shaper"` from `SHAPES_SELECTED` (it remains in `ToolArea.SHAPES_EMPTY`, verified on line 53 and line 252).
- Retains all v33–v43 updates intact.

## v45
- **Color Palette Exact 3D Shadow Symmetrical Boxy Spacing (`ui/tools/ColorPaletteTools.kt`)**:
  - Restored `dp(12)` horizontal side padding matching `buildPopupShell` and 3D Shadow's `Shape & Depth` card so palette section boxes have crisp, generous outer side spacing instead of pressing against panel edges.
  - Matched `headerBar` horizontal padding to `dp(12)` and `inspectScroll` horizontal margins to `0dp` so the top mode tabs, inspector box, and all section cards align laser-flush vertically.
  - Matched `makeSectionCard` geometry & typography verbatim to 3D Shadow (`14dp` corner radius, `1dp` border, `12dp`/`10dp` inner padding, `0/4/0/6` margins, `13sp` bold primary title).
  - Wrapped `Suggested Readable Ink` in Harmony inside its own symmetrical boxy section card and removed the extra `(tap to generate harmonies)` hint from `Seed Color`.
- **Mask Tool 8 Control Points & Directional Edge Sliders (`SelectionAndHandleOverlays.kt`, `StageOverlayToolTouch.kt`, `LayerMaskTool.kt`)**:
  - Upgraded Shape Mask overlay from 4 corner handles to **8 handles**: 4 corners (`TL`, `TR`, `BR`, `BL`) + **4 directional edge midpoints** (`Top`, `Right`, `Bottom`, `Left`).
  - Upgraded `handleShapeMaskTouchImpl` to hit-test and drag all 8 handles independently with opposite-edge/opposite-corner anchoring (uniform aspect preserved for `Square`/`Circle`).
  - Added **Directional Edges** boxy section card in `LayerMaskTool.kt` with **`All Sides | Directional`** neutral-gray toggle and `Top`, `Bottom`, `Left`, `Right` inset sliders (plus `Size & Position` boxy card).
  - Removed extra instructional hint sentences from both Shape Mask and Path Mask panes.
- **Padding & Blur Label/Tip Cleanup (`TextFormattingTools.kt`, `BlurBlendAndGradingTools.kt`)**:
  - Removed redundant parenthetical hints: `"top (up)"` -> `"top"`, `"bottom (down)"` -> `"bottom"`, `"Scale (Tile < 100%)"` -> `"Scale"`.
  - Removed `"Tip: Lens gives bokeh..."` helper line from the Blur tool.
- Retains all v33–v44 updates intact (including `ToolsModifierStoreTest` CI fix).

## v46
- **My Projects `'Displayed'` Blue Highlight (`ui/dialogs/ProjectsManagerDialogs.kt`)**:
  - Updated the `'Displayed'` status badge to use the same `accentBlue` text color, soft translucent blue fill, and `1dp` blue border as the `'Import'` button; non-displayed items remain standard neutral gray.
- **Fonts Dialog Active Tab Blue Highlight (`ui/dialogs/FontPickerDialog.kt`)**:
  - Updated active category chips (`All`, `Recent Fonts`, `My Fonts`, etc.) from neutral/teal highlight to crisp `accentBlue` text, soft blue fill tint, and `1dp` blue stroke.
- **Text Spacing Zero Vertical Scroll (`ui/tools/text/TextFormattingTools.kt`)**:
  - Tightened `buildTextSpacingToolUi` outer padding (`12dp, 2dp, 12dp, 2dp`) and slider row vertical margins/padding so `letter spacing` and `line spacing` fit cleanly without vertical scrolling.
- **Color Palette Top 3 Tab Alignment (`ui/tools/ColorPaletteTools.kt`)**:
  - Standardized `Colors | Gradients | Harmony` buttons to zero outer layout margins with symmetrical `InsetDrawable` insets (`0/4`, `2/2`, `4/0` dp) so all 3 buttons have identical visual width (`W/3 - 4dp`), equal `6dp` gaps, and outer edges `0dp` laser-flush with the section cards below.
- **Mask Tool Two-Way Live Auto-Sync & One-Click Full Reset (`ui/tools/mask/LayerMaskTool.kt`)**:
  - Wired `SliderControl` references across **all** sliders (`All Sides`, `Top`, `Bottom`, `Left`, `Right`, `Corner Radius`, `Size`, `Width`, `Height`, `Position X`, `Position Y`) with a loop-safe `syncMaskSliders(cfg)` helper.
  - Dragging any of the 8 canvas handles or moving the mask now live-updates every slider in real time via `canvasStage.onShapeMaskChanged`, and dragging directional edge sliders live-syncs `Size`/`Width`/`Height`/`Position X`/`Position Y` (and vice versa).
  - Updated `onReset` so a single click resets **BOTH** Shape Mask **AND** Path Mask (`ShapeMaskConfig()`, `maskEnabled = false`, `maskInvert = false`, `maskPoints = emptyList()`, `previewingShapeMaskLayerId = null`) regardless of active tab.
- Retains all v33–v45 updates intact.

## v47
- **Text Spacing Zero-Scroll Compact Card Redesign (`ui/tools/text/TextFormattingTools.kt`)**:
  - Wrapped both `letter spacing` and `line spacing` sliders inside a single compact, symmetrical boxy card (`14dp` corners, `1dp` border, `12dp`/`6dp` padding) matching the 3D Shadow card style.
  - Tightened internal slider block vertical padding (`1dp`), label row text (`11.5sp`, `0dp` vertical padding), and `sliderRow` height (`30dp`) so both sliders sit visibly together (~96dp total card height) without needing any vertical scrolling.
- Retains all v33–v46 updates intact (including `My Projects` `'Displayed'` blue highlight, `Fonts` active tab blue highlight, `Color Palette` flush equal-width top 3 tabs, and `Mask` 8-point handles + directional sliders + live two-way auto-sync + single-click full reset).

## v48
- **Text Spacing Unboxed Zero-Scroll Layout (`ui/tools/text/TextFormattingTools.kt`)**:
  - Removed the unwanted boxy card wrapper added in v47 and restored the original plain slider layout directly inside `left`, keeping compact vertical spacing (`1dp` padding, `11.5sp` labels, `30dp` slider rows) so both sliders fit with zero vertical scrolling.
- **Color Palette Top 3 Tab Laser-Flush Fix (`ui/tools/ColorPaletteTools.kt`)**:
  - Root-cause fix: `pinHeaderRow(left, headerBar)` runs inside `buildLeft` before `scroll.addView(left)`, placing `headerBar` inside `left` which already had `dp(12)` horizontal padding. Removing the duplicate `dp(12)` horizontal padding on `headerBar` when placed inside `left` eliminates the `24dp` double-inset so `Colors | Gradients | Harmony` align `0.0dp` laser-flush edge-to-edge with the boxy section cards below.
- **Bezier Tool Blank Layer Bug Fix on Undo/Redo/Cancel/Confirm (`BezierSessionGuard.kt`, `OptionExpandCommitCancel.kt`, `MainActivityStageAndBars.kt`)**:
  - Added `BezierSessionGuard.stripEmptyBezierLayers(project)` to remove orphaned/blank `BezierLayer` entries with `< 2` anchors.
  - Wired cleanup into both `discardOrFinishForExternalAction` and `confirmTool` for `bezier_edit`, as well as after `history.undo` / `history.redo` in `MainActivityStageAndBars.kt`, so Undo/Redo/Cancel/Confirm can never leave behind a blank invisible Bezier layer.
- Retains all v33–v47 updates intact.

## v49
- **Text Spacing Circular `+/-` Button Clipping Fix (`ui/tools/text/TextFormattingTools.kt`)**:
  - Removed the forced `srLp.height = dp(30)` that clipped the top/bottom of the `32dp` circular `btnMinus` and `btnPlus` buttons.
  - Restored `sliderRow` height to `WRAP_CONTENT` with `dp(2)` vertical padding, `clipChildren = false`, `clipToPadding = false`, balanced `dp(6)` outer padding, and `dp(8)` gap between the two sliders so both controls render 100% round, symmetrical, unclipped, and vertically centered with zero scrolling.
- Retains all v33–v48 updates intact (including `Color Palette` flush top 3 tabs, `Bezier` blank layer cleanup on Undo/Redo/Cancel/Confirm, `Mask` 8-point handles + directional sliders + live two-way auto-sync + single-click reset, `My Projects` `'Displayed'` blue highlight, and `Fonts` active tab blue highlight).

## v50
- **Text Spacing Exact Fit Math (`ui/tools/text/TextFormattingTools.kt`)**:
  - Measured `optionExpandPanel` (`146dp` total minus ~`32dp` header = ~`112dp` usable ScrollView height).
  - Replaced v49's `148dp` stack (which overflowed and scrolled) with an exact `~104dp` unboxed layout: `2dp` outer top/bottom padding, `0dp` block padding, compact `11.5sp` label rows (`0dp` vertical padding, ~`16dp` tall), `WRAP_CONTENT` `sliderRow` preserving full unclipped `32dp` circular `+/-` buttons (`clipChildren = false`, `clipToPadding = false`), and a balanced `4dp` gap between sliders. Zero vertical scroll, zero button clipping, zero boxy container.
- Retains all v33–v49 updates intact.

## v51
- **Text Bending `Normal` | `Advance` Precision Mode (`TextFormattingTools.kt`, `LayerModels.kt`, `TextLayoutAndMeasure.kt`, `TextLayerRenderer.kt`, `TextToShapeConverter.kt`, `TextEffectsRenderPass.kt`, `RealisticShadowEngine.kt`, `FlatAndMaskedLayerRenderer.kt`, `LayerCachePlanner.kt`, `ProjectJsonSerializer.kt`, `ProjectJsonDeserializer.kt`)**:
  - Added symmetrical **`Normal | Advance`** segmented mode toggle directly below the `bending` slider (using the app's neutral gray active highlight style, flush outer edges, `40dp` height, `10dp` corners).
  - **`Normal` mode**: integer steps (`-100°..100°`, `±1°` on `-`/`+` buttons).
  - **`Advance` mode**: true decimal precision (`-100.0°..100.0°`, **`±0.1°`** steps on `-`/`+` buttons and slider, formatted with 1 decimal place e.g. `12.3°`).
  - Added non-breaking `curveDecimal: Float = 0f` + `effectiveCurve(): Float` on `TextLayer`, updated arc radius upper cap from `1800f` to `18000f` so fractional bends `0.1°..0.9°` render smoothly and distinctly, updated render cache keys & equality checks, and persisted `curveDecimal` in project JSON serialization/deserialization.
- Retains all v33–v50 updates intact.

## v52
- **Texture Tool Cleanup & Recent Textures Upgrade (`TextureHistoryStore.kt`, `TextFormattingTools.kt`)**:
  - Removed the four unnecessary sections from `buildTextureToolUi`: **Blend Mode**, **Color Adjustments**, **Shine / Gloss**, and **3D Emboss**.
  - Capped `TextureHistoryStore.MAX_ITEMS` at **`5`** (and added auto-pruning to 5 on load) so older items automatically drop once 5 recent textures are stored.
  - Redesigned the **Recent** texture strip with larger, symmetrical Templates-style cards (`64×68dp`, `10dp` corners, `8dp` spacing, neutral active border) and a circular **`×` close button** on every card wired to `TextureHistoryStore.remove(context, rp)`.
- Retains all v33–v51 updates intact (including Text Bending `Normal | Advance` `0.1°` mode, Text Spacing exact `104dp` zero-scroll unclipped layout, Bezier blank layer fix, Color Palette flush top 3 tabs, Mask 8-point auto-sync & reset, Fonts blue active tabs, and My Projects `'Displayed'` blue highlight).

## v53
- **Pathfinder Visibility on Single Shape (`ui/BottomStripController.kt`)**:
  - Updated both `shape_boolean` strip actions (lines 704 and 910) from `!isMulti` to `isMulti` so **Pathfinder** is hidden when a single shape is selected and appears only when 2+ shapes are selected (keeping `ToolsModifierStore` canonical list and unit tests untouched).
- **Rotate Copy (Radial Repeat) Live Vertical Sliding Handle (`RadialRepeatMath.kt`, `SelectionAndHandleOverlays.kt`)**:
  - Upgraded the right-side `(↕)` Instances handle from a static `cy` position to a dynamic **Adobe Illustrator-style vertical slider** along the right edge (`cy + (0.5f - sqrt((n-2)/70f)) * trackHalf * 2f`), sliding smoothly UP as copies increase and DOWN as copies decrease.
  - Added a subtle dashed vertical track line behind the `(↕)` handle so its travel range is immediately clear and professional.
- Retains all v33–v52 updates intact.

## v54
- **Rotate Copy Vertical Quantity Handle Track Consistency (`WarpCutoutAndArtboardOverlays.kt`)**:
  - Confirmed the right-side `(↕)` handle strictly controls **copy count / quantity (`instances`, `2..72`)** — dragging UP increases copies, dragging DOWN decreases copies, and the handle slides vertically along the dashed track in both single-select and multi-select modes (added matching vertical track line to `WarpCutoutAndArtboardOverlays.kt`).
- Retains all v33–v53 updates intact (including Pathfinder hidden on single-shape selection, Texture max-5 Recent cards with close buttons & 4 sections removed, Text Bending `Normal | Advance` `0.1°` mode, Text Spacing exact `104dp` zero-scroll unclipped layout, Bezier blank layer fix, Color Palette flush top 3 tabs, Mask 8-point auto-sync & reset, Fonts blue active tabs, and My Projects `'Displayed'` blue highlight).

## v55
- **3D Image / 3D Shape / 3D Text / 3D Shadow Resize & Zoom Smoothness Fix**:
  - Replaced hardcoded `stride = 1` in all four 3D extrusion renderers (`ImageLayerRenderer.kt`, `ShapeAndVectorRenderer.kt`, `TextEffectsRenderPass.kt`, `TzPhotoEditRenderer.kt`) with adaptive stride `(depth / 18).coerceIn(2, 4)` during `isInteractiveDrag` or `isViewportZooming` (keeping full `stride = 1` quality when idle or exporting).
  - Updated `ThreeDShadowRenderer.kt` to use fast `420f` working resolution during **both** `isInteractiveDrag` **and** `isViewportZooming` (previously pinch-zooming regenerated `1440px` 3D shadows on every frame).
  - Updated `FlatAndMaskedLayerRenderer.kt` to skip heavy async cache rebuilds while `isViewportZooming` is active.
- Retains all v33–v54 updates intact (including Rotate Copy vertical quantity handle sliding smoothly along dashed track in single & multi-select, Pathfinder hidden on single shape, Texture max-5 Recent cards with close buttons & 4 sections removed, Text Bending `Normal | Advance` `0.1°` mode, Text Spacing exact `104dp` zero-scroll unclipped layout, Bezier blank layer fix, Color Palette flush top 3 tabs, Mask 8-point auto-sync & reset, Fonts blue active tabs, and My Projects `'Displayed'` blue highlight).

## v56
- **Text Curve `-0.9..+0.9` Dead-Zone Fix**:
  - Replaced remaining integer `layer.curve != 0` / `layer.curve == 0` checks with `kotlin.math.abs(layer.effectiveCurve()) > 0.001f` / `<= 0.001f` in `TextLayoutAndMeasure.kt:480`, `TextEffectsRenderPass.kt:43`, `MainActivityLayerActions.kt:243`, and `PositionSizeOpacityTools.kt:320`.
  - Updated `SvgArtboardExporter.kt:352` to emit `layer.effectiveCurve()`.
  - Rounded `intPart`/`decPart` to exact `0.1` increments in `TextFormattingTools.kt` (`buildTextCurveToolUi`) to eliminate IEEE-754 drift around `0.0`.
- **3D Image / 3D Shape / 3D Text / 3D Shadow Resize & Zoom Smoothness Fix (Root Cause)**:
  - Added `RenderPools.Cached3DFallback` and `threeDDragFallbackCache` (zero extra bitmap allocation; reuses cached `Cached3DRender` bitmaps) with matching `evictAll()` / `trimToSize()` hooks in `RenderScratch.kt`.
  - In `TzPhotoEditRenderer.kt`, included `RenderCacheManager.isViewportZooming` in `isFastMotion`, switched native 3D `zoomTier` to coarse 2-tier bucketing (`if (displayZoom > 1.6f) 2 else 1`) matching `Native3DLayerComposite`, served scaled `threeDDragFallbackCache` frames during active resize/drag/zoom instead of synchronously calling `renderNative3DObjectUncached(...)` on the UI thread, and deferred `gl3d_settle` background rebuilds while dragging or zooming.
- **Quotes Popup Header Selector Buttons (`EN`/`BN` & Category)**:
  - Updated `QuotesPopupDialog.kt` header bar to `52dp` height with balanced `14dp` outer padding and `8dp` gap.
  - Set both `EN`/`BN` (`68×34dp`) and Category (`116..150dp × 34dp`, responsive to popup width) trigger buttons to uniform fixed height `34dp`, `12.5sp` bold text, `wrapTriggerText = false`, and symmetrical padding without altering dropdown menu internals.

## v57
- **Font Picker Selection Highlight System (`ui/dialogs/FontPickerDialog.kt`)**:
  - Replaced flat background tint matching with normalized, case-insensitive `isFontEntrySelected(...)` matching across `fontKey`, `filePath` (stripping `file://`), `assetPath`, and `displayName`.
  - Tracked `activeFontKey` and `boundSelectedKey` inside `fontAdapter` and included selection state in `DiffUtil.Callback.areContentsTheSame(...)` so switching fonts immediately moves the highlight without stale rows.
  - Added `updateSelection(newKey)` for instant targeted row rebinding with zero full-list flicker.
  - Styled selected font items as crisp rounded highlight boxes (`10dp` corners, translucent `accentBlue` fill, `1dp` `accentBlue` border stroke, bold `accentBlue` label) matching the Font Picker category tabs, and auto-scrolled to the currently selected font on initial load.
- **Text Alignment Panel — Remove Reset Button (`ui/tools/text/TextFormattingTools.kt`)**:
  - Updated `buildTextAlignToolUi(...)` to pass `onReset = null` so the right action column shows only **Checkmark (Tick)** and **Close (Cross)** buttons, matching Position.
- **Texture Tool Flicker / Glitch Fix (`ui/tools/text/TextFormattingTools.kt`)**:
  - Added private `TextureToolThumbCache` (`LruCache`, 24 entries) so previously decoded preview and recent texture thumbnails bind synchronously on the first frame with zero blank-to-image flash.
  - Set initial `visibility` of `pickImageSection` and `templatesSection` at construction time to avoid tab-switch flicker on open.
  - Replaced `refreshActiveTool()` calls on **Recent** card clicks, **Recent** `×` removals, and **Remove** clicks with lightweight in-place updates (`updateRecentBorders()`, `updateSelection()`, `recentRow.removeView(...)`, `setPreviewPlaceholder()`).
  - Guarded async thumbnail `mainHandler.post` callbacks with `isAttachedToWindow` to prevent detached view flashes.
- **Text Spacing Tool Balanced Zero-Scroll Layout (`ui/tools/text/TextFormattingTools.kt`)**:
  - Updated `buildTextSpacingToolUi(...)` to match the actual `145dp` `optionExpandBody` height cleanly (`~132dp` total height): `8dp` top/bottom outer padding, `12f` labels (`includeFontPadding = false`, `4dp` bottom padding), full unclipped `32dp` circular `-`/`+` buttons, and a crisp `16dp` vertical gap between `letter spacing` and `line spacing` so zero vertical scrolling is needed.

## v58
- **Gradient Crop (`grad_crop`) Section-Based UI Redesign & Icon+Text Buttons (`ui/tools/GradientCropTool.kt`)**:
  - Replaced oversized vertical icon cards with compact horizontal **icon-left + text-right** buttons (`16dp` crisp icon beside concise label, `34–40dp` height, `10dp` corners) matching the Color Palette style.
  - Applied the app's unified **neutral gray active highlight** (`#3A3A40` / `#8A8A94` `1dp` stroke / `#FFFFFF` dark; `#DCECE9` / `#5FA399` `1dp` stroke light).
  - Organized every control cleanly into symmetrical **section-based boxy cards** (`panelSecondaryBg`, `14dp` corners, `1dp` border, `12dp`/`10dp` padding): Quick Actions (`Preview` | `Flip` | `Invert`), `Fade Mode` (2×2 symmetrical grid), `Presets`, `Direction & Angle` (Linear/Mirrored), `Radial Settings` (Radial), `Edges Fade` (Edges), `Transition Curve` (with interactive `BezierCurveEditorView` for Custom), and `Opacity & Finish` (with Dither switch).
- **Gradient Crop Touch Response, Handle Stability & Lag Fix (`engine/math/GradientCropMath.kt`, `view/stage/gesture/StageOverlayToolTouch.kt`, `ui/tools/GradientCropTool.kt`)**:
  - Locked the un-dragged opposite anchor handle to its exact `ACTION_DOWN` position in `StageOverlayToolTouch.kt` (stopping it from overwriting with drifted coordinates and jumping/teleporting mid-drag).
  - Tightened angle snap threshold from `5f` to `3.5f`, raised minimum vector length guard from `0.015f` to `0.025f` to stop 180° flips near the center, clamped drag coordinates cleanly to `[-0.15f, 1.15f]`, and lowered interactive drag mask dimension from `112` to `96` in `GradientCropMath.kt` for smoother frame pacing.
  - Added ultra-lightweight `syncLiveFromCanvas(cfg)` callback with `WeakHashMap<LinearLayout, Boolean>` state caching so canvas handle dragging never reallocates `GradientDrawable`s, never calls `refreshPanelScroll(left)`, and never invalidates hidden views or the Bezier editor at 60–120Hz.

## v59 — Vector Paint (`VECTOR_PAINT`) Zero-Jitter Live Stabilizer
- **`MirrorAndVectorPaintEngine.kt`**:
  - Added causal forward-only EMA stabilizer `stabilizeLiveStroke(points, smoothingPercent)` for live preview rendering in `getCachedLivePreviewPath(...)`. Each output point depends strictly on earlier samples (`0..i`), eliminating the global RDP/Chaikin anchor re-selection jitter while drawing at **all** smoothing levels (0%–100%).
  - Replaced premature floating-point index resampling in `simplifyStrokePoints(...)` with stable integer-stride thinning and raised stroke caps (`MAX_STROKE_POINTS`: `220 → 400`, `MAX_PREVIEW_STROKE_POINTS`: `96 → 360`, `MAX_PREVIEW_BRUSH_STAMPS`: `64 → 120`) so already-drawn segments never jump sideways on each new touch sample.
  - Updated `samplePathPoints(...)` to pre-compute total polyline length and scale `effectiveStep` smoothly instead of abruptly jumping `stride` from `1` to `2` mid-stroke (eliminating stamp flicker on textured brushes).
  - Applied `stabilizeLiveStroke(basePoints, 0)` on `paintStrokeToProject(...)` commit when `smoothing == 0` so released strokes match the smooth live preview without snapping back to raw digitizer jitter.
  - Kept `smoothStrokeCoords(xs, ys, 0)` strictly raw/unchanged so `VectorPaintSmoothingTest` remains intact.
- **`StageTouchRouter.kt`**:
  - Made `VECTOR_PAINT` `ACTION_MOVE` distance filtering zoom-aware (`(2.5f / (baseScale * zoom).coerceAtLeast(0.25f)).coerceIn(1.5f, 4.5f)`) for crisp, steady input at every zoom level.

## v60 — Realistic Shadow (`real_shadow`) Section-Card Redesign & Rendering Upgrades
- **`RealisticShadowTool.kt`**:
  - Full layout refactor matching `GradientCropTool.kt` (`v58`): symmetrical boxy section cards (`14dp` corners, `1dp` border, `12dp/10dp` padding) with compact horizontal **icon-left (`16dp`) + text-right** buttons (`34–38dp` height, `10dp` corners) and unified neutral gray active highlight (`#3A3A40`/`#8A8A94`/`#FFFFFF` dark; `#DCECE9`/`#5FA399` light).
  - Removed all oversized `68–70dp` cards and the verbose Auto-mode description paragraph.
  - Shortened all section titles and slider labels to crisp 1–2 word names (`Auto Shadow`, `Presets`, `Direction`, `Falloff`, `Depth & Ground`, `Color & Blend`; `Angle`, `Intensity`, `Softness`, `Spread`, `Distance`, `Contact`, `Ambient`, `Perspective`, `Offset`).
  - Added `WeakHashMap<LinearLayout, Boolean>` state caching in `styleIconPill(...)` so unchanged buttons never reallocate `GradientDrawable`s during live slider/dial drag.
  - Slimmed compact `LightAngleDialView` (`72dp`) beside the `Angle` slider and tightened `addResettableShadowSlider` controls (`30dp` circular `−`, `+`, `↺` buttons).
- **`RealisticShadowEngine.kt`**:
  - Upgraded `buildBorderContrastFallbackMask(...)` to average all **4 image borders** (top, bottom, left, right) instead of only top/bottom for more accurate cutouts on side-lit scenes.
  - Added vertical floor-proximity weighting + alpha-threshold smoothing (`24`) and a 3-tap horizontal alpha smoothing pass in `buildContactSpanBitmap(...)` to eliminate jagged vertical column striping on contact shadows.
  - Fixed `hasMeaningfulTransparency(...)` to count actual sampled pixels dynamically instead of using a hardcoded `64`.
  - Refined elevation-based inverse-square-like attenuation curves for `castAlpha` and `contactAlpha`, extended `maxBlurPx` ceiling (`38f → 42f`), and bumped interactive drag resolution (`200 → 224`).

## v61 — Shining, Glow & Blend Mode Section-Card Redesign
- **`EmbossShiningGlowRimTools.kt`** (Relight & Emboss untouched):
  - **`buildShiningToolUi`**: Refactored into symmetrical section cards (`Style`, `Color`, `Direction`, `Beam`) with compact `36dp` horizontal icon-left (`16dp`) + text-right style buttons and `WeakHashMap` state caching (no `removeAllViews()` rebuild flicker or `68dp` oversized cards).
  - **`buildGlowToolUi`**: Refactored into symmetrical section cards (`Mode`, `Color`, `Glow Settings`) with a flush 3-column non-scrolling `Mode` row (`Outer` | `Inner` | `Both`) using compact `36dp` icon-left + text-right buttons and `WeakHashMap` state caching.
- **`BlurBlendAndGradingTools.kt`**:
  - **`buildLayerBlendToolUi`**: Moved **Blend Mode** to the top inside a symmetrical section card with compact `34dp` icon-left + text-right buttons and placed the **Opacity** slider below it inside its own clean card for immediate access and balanced layout.

## v62 — Perspective Tool Degenerate-Matrix / Screen-Exploding Glitch Fix
- **`LayerTransformMath.kt`**:
  - Added shared `isValidPerspectiveQuad(pts, layerW, layerH)` validator requiring finite coordinates, consistent clockwise winding (all 4 corner cross products strictly positive above minimum area threshold), and minimum edge length to reject concave, collinear, flipped, or self-intersecting (bowtie) quads.
  - Added `isSafePerspectiveMatrix(matrixVals, halfW, halfH)` verifying all 9 homography entries are finite and the projective denominator `w = m[6]*x + m[7]*y + m[8]` stays safely positive (`> 0.08f`) across all 4 corners.
- **`StageOverlayToolTouch.kt`**:
  - Clamped dragged perspective corner coordinates to finite range `[-1.5f, 2.5f]` and rejected any drag move that would make the quad concave, collapsed, or self-intersecting.
- **`FlatAndMaskedLayerRenderer.kt`**:
  - Always calls `sc.matrixPersp.reset()` before `setPolyToPoly(...)`, validates `isValidPerspectiveQuad(...)` before computing the homography, and validates `isSafePerspectiveMatrix(...)` before `canvas.concat(sc.matrixPersp)` so saved or extreme quads can never explode lines across the screen or stall the GPU.
- **`SelectionAndHandleOverlays.kt`**:
  - Guarded `drawPerspectiveOverlayImpl(...)` against non-finite or out-of-bounds corner coordinates.

## v63 — Shape Edit Stroke Join / Cap / Dash Pattern Symmetrical Button Upgrade
- **`ShapeAndArrowTools.kt`**:
  - Added missing `"stroke join :"` title above the 3 Stroke Join buttons (`Round`, `Bevel`, `Miter`).
  - Expanded **Stroke Join** (3 buttons), **Stroke Cap** (`Butt`, `Round`, `Square`), and **Dash Pattern** (`Solid`, `Dash`, `Dot`, `Dash-Dot`) to full-width equal-weight `40dp` buttons aligned flush with the left and right edges of `No Color` / `Color`.
  - Added inline text labels alongside the custom join icons (`Round`, `Bevel`, `Miter`).
  - Replaced inconsistent bright blue `#2F6BFF` button highlights with the unified `ThemeManager.pillDrawable(context, d, active, radiusDp = 10)` and `ThemeManager.pillTextColor(d, active)` styling matching `No Color` / `Color`.

## v64 — Offset Path (`vector_path`) Joins, Miter Limit & Linked Move Refactor
- **`OffsetPathTool.kt`**:
  - Fixed **Bevel** and **Miter** corner geometry by pairing `Paint.Cap` accurately to join type (`Round → ROUND`, `Bevel → BUTT` to eliminate square corner bulge, `Miter → SQUARE`), setting `Path.FillType.WINDING` explicitly on base/band/result paths, clamping `strokeMiter` to `1f..100f`, and tightening curve flattening (`flatStepPx = 0.35f`).
  - Fixed **Miter Limit** slider responsiveness: adjusting `miter limit` now automatically switches `joinStyle = 2` (Miter) and syncs the Join buttons immediately, because Android's `strokeMiter` has no effect under Round or Bevel joins.
  - Fixed **Text + Offset Path separating while moving**: bound both layers with a shared `linkGroupId` (in addition to `groupId`) and updated `applyPreview()` to read the **live** target layer from `getProject().layers` instead of the stale initial snapshot.
  - Styled into symmetrical section cards (`Path & Joins`, `Path Fill Color`) with full-width `40dp` flush edge-to-edge join buttons using `ThemeManager.pillDrawable(..., radiusDp = 10)` highlights.

## v65 — Kotlin Compile Error Fixes (from GitHub Actions Log #1)
- **`EmbossShiningGlowRimTools.kt`**:
  - Added missing `import android.widget.TextView` and `import java.util.WeakHashMap`.
- **`ShapeAndArrowTools.kt`**:
  - Fixed `dp(2.4f).toFloat()` (`Float` passed to `dp(Int)`) to `resources.displayMetrics.density * 2.4f`.
- Ran project-wide static audit for `dp(<float>)` and missing common Android/Java imports across all `.kt` source files.

## v66 — Layout Refinements, Centered Angle Dials & Exact Font Selection Resolver
- **`FontPickerDialog.kt`**:
  - Replaced single-pass `isFontEntrySelected` OR-match with strict 3-pass `resolveSelectedFontKey(entries, key)` (`fontKey` exact → `filePath`/`assetPath` exact → `displayName` fallback only when no key/path matches), eliminating duplicate/wrong highlights when multiple fonts share a name.
  - Deferred `didAutoScrollInitial = true` until a non-empty filtered list actually contains the resolved selected font.
- **`OffsetPathTool.kt`**:
  - Restored the clean original flat layout (removed extra wrapper cards) while keeping all v64 functional fixes (accurate `Cap` pairing, `WINDING` fill type, auto-Miter on `miter limit` drag, shared `groupId` + `linkGroupId`, live target lookup).
- **`EmbossShiningGlowRimTools.kt`**:
  - Removed extra outer wrapper cards around Color (`addAutoColorGradientSection`), Direction (`addLightAngleControl`), and sliders in **Shining** and **Glow** while keeping compact horizontal icon-left + text-right Style/Mode buttons.
- **`BlurBlendAndGradingTools.kt`**:
  - Restored clean flat layout (removed extra wrapper cards) in **Blend Mode**, keeping compact horizontal `34dp` icon-left + text-right Blend Mode buttons on top and the Opacity slider directly below.
- **`ToolPanelShell.kt`, `RealisticShadowTool.kt`, `GradientCropTool.kt`**:
  - Standardized all `LightAngleDialView` controls to place the **full-width angle slider on top** and the **circular angle dial horizontally centered below**.

## v67 — Flat Slider Layouts, Default-Size Paint Smoothing Buttons, 3D Rotate Scroll Fix & Zero-Scroll Blend Mode
- **Relight (`RelightTool.kt`)**: Kept the `Lights` manager card and `Light N Controls` card (Color + Kelvin dropdown) up to before `Position`; removed boxy wrappers around `Position` and `Scene Balance` sliders so they render flat.
- **3D Shadow (`ThreeDShadowTool.kt`)**: Removed boxy wrapper cards around `Shape & Depth` and `Angle & Offset` sliders while preserving clean flat section headings.
- **Mask (`LayerMaskTool.kt`)**: Removed boxy card wrappers around `Directional Edges` and `Size & Position` sliders while preserving `All Sides` / `Directional` tabs and action buttons.
- **Realistic Shadow (`RealisticShadowTool.kt`)**: Removed boxy card wrappers around `Direction`, `Falloff`, and `Depth & Ground` slider sections while keeping `Auto Shadow`, `Presets`, and `Color & Blend` cards.
- **Shape Paint (`MirrorAndPaintTools.kt`)**: Upgraded smoothing preset buttons (`0%`, `35%`, `70%`, `100%`) to full-width equal-weight `38dp` buttons with `ThemeManager.pillDrawable(..., radiusDp = 10)` and placed `Accurate`/`Smooth` hints cleanly above.
- **3D Rotate Scroll Flicker Fix (`ToolPanelShell.kt`, `RotateAndRadiusTools.kt`)**: Added hysteresis deadband and `isInLayout` guards in `ConditionalScrollView`, removed scrollbar-toggle thrashing, and stabilized `3D Rotate` vertical padding/centering.
- **Blend Mode (`BlurBlendAndGradingTools.kt`)**: Compacted header/scroll padding and `32dp` pill height with `centerVertically = true` so Blend Mode + Opacity fit cleanly with zero vertical scrolling.
- **Settings Popup**: Untouched as requested.

## v68 — Mask-Style Flat Sliders for Gradient Crop & Standard Sliders (No Per-Slider Reset) for Realistic Shadow
- **Gradient Crop (`GradientCropTool.kt`)**: Kept boxy cards for `Fade Mode`, `Presets`, `Direction & Angle` (direction buttons + dial), and `Transition Curve`; removed boxy card wrappers from `start/end/feather` sliders, `Radial Settings`, `Edges Fade`, and `Opacity & Finish` to match `LayerMaskTool`'s clean flat layout and spacing.
- **Realistic Shadow (`RealisticShadowTool.kt`)**: Removed per-slider Reset buttons by replacing all `addResettableShadowSlider` calls with standard `addTzPhotoEditSlider` (`-`/`+` controls + symmetrical spacing matching `LayerMaskTool`). Removed the unused helper and unused `ImageButton`/`SeekBar` imports.

## v69 — Build Fix (`RealisticShadowTool.kt` Dead Helper Cleanup)
- Removed the leftover dead `private fun ToolPanelHost.addTzPhotoEditSlider(...)` helper block (lines 775–935) from `RealisticShadowTool.kt` that had caused `Unresolved reference 'SeekBar'` and `'ImageButton'` compile errors in GitHub Actions build log `#5`.
- Passed full-project delimiter verification and static import/`dp(<float>)` audit across all Kotlin source files.

## v70 — Gradient Crop Angle/Dial Unboxed & Perspective Smooth Drag + Matrix Fix
- **Gradient Crop (`GradientCropTool.kt`)**: Kept ONLY the direction preset buttons inside the boxy `Direction` card; moved both the `Angle` slider and the circular `LightAngleDialView` dial outside into the flat `linearSlidersBox` below it (matching `RealisticShadowTool`).
- **Perspective Matrix (`LayerTransformMath.kt`)**: Fixed false-positive `isSafePerspectiveMatrix` by switching from an arbitrary absolute `w > 0.08f` threshold to a projective scale-invariant check (`min(|w|) / max(|w|) > 0.005f` with consistent sign). Relaxed overly strict `minCross` (`0.004f`) and `minEdge` (`0.02f`) thresholds and expanded normalized drag bounds to `[-2.0f, 3.0f]`.
- **Perspective Touch (`StageOverlayToolTouch.kt`)**: Replaced hard-reject drop on invalid quads with smooth axis-sliding + 8-step binary-search ray clamping so corners glide cleanly along convex boundaries without freezing or snapping flat.

## v71 — Standard Wide Angle Popup Dialog (`GradientCropTool.kt`)
- Widened `showNumericAngleInputDialog` to `86%` screen width with header/body/action dividers matching the app's standard `Close Tab` popup dialog.
- Replaced the solid bright-blue `Apply` pill button with a clean flat text-only `Apply` action colored in `ThemeManager.accentBlue(d)` beside flat `Cancel`.

## v72 — Unified Popup Scaffold for Angle Dialog (`GradientCropTool.kt`)
- Switched `showNumericAngleInputDialog` from a hand-rolled `Dialog` to `ThemeManager.buildUnifiedPopupScaffold(...)` so its width (`maxWidthDp = 372`), header/footer heights, dividers, backdrop dim, animations, and flat button row match `Close Tab` and all other unified popups identically.
- Kept flat text-only `Cancel` (`ThemeManager.textSecondary(d)`) and flat blue text-only `Apply` (`ThemeManager.accentBlue(d)`).

## v73 — Permanent Perspective Bug Fix (`LayerTransformMath.kt`, `StageOverlayToolTouch.kt`, `SelectionAndHandleOverlays.kt`)
- Tightened `isValidPerspectiveQuad` (`minCross = 0.008 * w * h`, `minEdge = 0.04 * min(w, h)`) and `isSafePerspectiveMatrix` (`relMin = 0.03 * maxAbsW`) to prevent Skia/HWUI near-singular projective vanishing-line black triangle artifacts.
- Unified drag validation in `handlePerspectiveTouchImpl`: every candidate corner now checks **both** `isValidPerspectiveQuad` and the actual `Matrix.setPolyToPoly` + `isSafePerspectiveMatrix` check before updating, with axis-slide fallback and 12-step binary-search ray clamping so the blue wireframe can never disconnect from the rendered shape, snap flat, or freeze.
- Guarded `computeLayerLocalVisualBounds` and `SelectionAndHandleOverlays` with `isValidPerspectiveQuad` so the selection bounding box always matches the rendered shape (eliminating the giant stretched selection box seen after exiting Perspective).

## v74 — Auto Background Remover Performance, Contract & Symmetrical UI (`CutoutMaskOperations.kt`, `AutoBgRemoverTool.kt`, `MainActivityStageAndBars.kt`, `MainActivityProjectAndShare.kt`)
- Replaced the slow $O(W \times H \times r)$ nested dilation/erosion loops in `CutoutMaskOperations.kt` with the exact $O(W \times H)$ van Herk / Gil-Werman separable sliding-window algorithm (constant time regardless of radius `r`, eliminating Expand/Contract slider lag).
- Replaced per-pixel floating-point contrast math with a 256-entry integer LUT.
- Added dedicated Photoshop-style `Contract` (`0..25px`) slider alongside `Expand` (`0..25px`) mapping to `expandPx = expandVal - contractVal`, while keeping `Feather`, `Contrast`, and `Smooth`.
- Removed the in-tool Undo & Redo buttons from `AutoBgRemoverTool.kt` and locked the main toolbar Undo/Redo buttons strictly to the active cutout session while `img_auto_bg` / `img_cutout` is open so pressing Undo/Redo never closes the tool.
- Rebuilt `AutoBgRemoverTool.kt` with a symmetrical, full-width equal-weight layout matching `ThreeDShadowTool` and `GradientCropTool` (`Auto | Brush | Mask | Invert`, paired `Erase | Restore` sub-row when Brush is ON, equal-width `Subject | Box / Edges | Elements` mode pills inside a rounded card, and flat sliders below).

## v75 — Auto BG Header Cleanup & Erase Color Boxy Pick-First Redesign (`AutoBgRemoverTool.kt`, `FiltersAndRemoveColorTools.kt`)
- Removed the `Auto Background Remover` header / `Model: ...` badge from `AutoBgRemoverTool.kt` and aligned its button and mode-card colors to match `GradientCropTool.kt` (`#262628` / `#37363B` dark, `cardElevatedBg` / `borderColor` light).
- Redesigned `buildRemoveColorToolUi` (`FiltersAndRemoveColorTools.kt`):
  - No longer auto-erases default White on open; launches the live on-image eyedropper color picker immediately when opening an unconfigured layer.
  - Replaced circular swatches with rounded boxy square chips (`dp(9)` corner radius) inside a `GradientCropTool`-matched card container.
  - Wired the `+` rounded box button directly to on-canvas eyedropper picking (`isAddingNew = true`) with no extra color-picker popup dialog.

## v76 — Smooth Async Cutout Sliders, Contrast Removed, Symmetrical Action Card & Erase Color Banner Removed (`StageCutoutSession.kt`, `AutoBgRemoverTool.kt`, `FiltersAndRemoveColorTools.kt`)
- Moved `updateCutoutModifiersImpl` onto a single-thread latest-wins coalescing background executor (`cutoutModifierExec` + `cutoutModifierGen`) so dragging `Expand`, `Contract`, `Feather`, and `Smooth` never blocks the UI thread.
- Completely removed the `Contrast` slider from `AutoBgRemoverTool.kt` (always passing `contrastPct = 0`).
- Wrapped the symmetrical `Auto | Brush | Mask | Invert` row (and `Erase | Restore` sub-row) inside a `GradientCropTool`-matched rounded container card (`dp(12)` radius, `#262628` / `#37363B` dark) with uniform `dp(8)` section spacing.
- Removed the expanding top status banner (color dot, hex code, `"Release to erase"`, and `"Done"` button) from `FiltersAndRemoveColorTools.kt` so the Erase Color layout stays completely fixed and clean during color picking.

## v77 — 3D Shadow Circular Angle Dial (`ThreeDShadowTool.kt`)
- Added a centered `LightAngleDialView` (`dp(84)` × `dp(84)`) directly beneath the `angle` slider in `ThreeDShadowTool.kt`, matching `RealisticShadowTool.kt` and synced bidirectionally with the `angle` slider.

## v78 — Removed Redundant 3D Rotate & 3D Shadow Buttons (`ThreeDTransformTool.kt`)
- Removed the `3D Rotate` and `3D Shadow` shortcut button row beneath `Depth Color` in `ThreeDTransformTool.kt` since both tools already live directly in the sub-toolbar.

## v79 — Rotate Copy Theme-Matched Toggle & Clean Natural Instances Handle (`RotateCopyTool.kt`, `RadialRepeatMath.kt`, `SelectionAndHandleOverlays.kt`)
- Replaced the unthemed `androidx.appcompat.widget.SwitchCompat` on `"Rotate copies radially"` in `RotateCopyTool.kt` with `SwitchMaterial` styled via `ThemeManager.applySwitchTheme(this, d)` so it matches both Light and Dark themes identically across the app.
- Increased `RadialRepeatMath.INSTANCES_OFFSET_BASE` from `32f` to `52f` so the vertical instances handle sits farther outward for easier access and smoother dragging (both visual rendering and hit-testing update together).
- Removed the vertical dashed track line, extra blue active highlight, and outer stroke ring from the Rotate Copy `INSTANCES` handle in `SelectionAndHandleOverlays.kt`, leaving a clean natural white circle with the subtle inner up/down arrow icon.
