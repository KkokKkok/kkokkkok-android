package com.kkokkkok.android.ui.snscheck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.kkokkkok.android.R
import com.kkokkkok.android.location.GeoPoint
import com.kkokkkok.android.snscheck.RadiusZone
import com.kkokkkok.android.snscheck.SnsExposureResult
import com.kkokkkok.android.snscheck.SnsPlaceOption
import com.kkokkkok.android.snscheck.groupViews
import com.kkokkkok.android.snscheck.radiusZone
import com.kkokkkok.android.ui.design.KkokColors
import com.kkokkkok.android.ui.design.KkokText
import com.kkokkkok.android.ui.design.KkokTypography
import com.kkokkkok.android.ui.map.KkokMapBackdrop
import com.kkokkkok.android.ui.map.MapScale
import com.kkokkkok.android.ui.map.kakaoMapAvailable
import com.kkokkkok.android.ui.map.metersFrom
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** One group as the exposure map draws it. */
internal data class MapGroup(
    val id: String,
    val label: String,
    val photoCount: Int,
    val center: GeoPoint,
    val photos: List<GeoPoint>,
    val radiusMeters: Int,
    val distanceMeters: Int,
    val zone: RadiusZone,
)

/** Groups farther than this stay off the overview map, so one far group does not shrink the rest to dots. */
internal const val OVERVIEW_MAX_METERS = 3_000

/** The groups the run gave a position for, in display order (G1, G2 …). Empty outside login mode. */
internal fun mapGroups(result: SnsExposureResult, place: SnsPlaceOption?): List<MapGroup> {
    val radius = place?.radiusMeters ?: return emptyList()
    return groupViews(result).mapNotNull { view ->
        val map = view.group.map ?: return@mapNotNull null
        MapGroup(view.group.id, view.label, view.group.photoCount, map.center, map.photos, view.group.radiusMeters,
            map.distanceMeters, radiusZone(map.distanceMeters, view.group.radiusMeters, radius))
    }
}

/** The groups [mapExtentMeters] fits: the selected one in a group's detail, else those near enough for the overview. */
internal fun fittedGroups(groups: List<MapGroup>, selectedGroupId: String?): List<MapGroup> =
    groups.firstOrNull { it.id == selectedGroupId }?.let(::listOf) ?: groups.filter { it.distanceMeters <= OVERVIEW_MAX_METERS }

/** Metres the map shows each way from the place: the protection radius and each of [fitted] whole, with a margin. */
internal fun mapExtentMeters(placeRadiusMeters: Int, fitted: List<MapGroup>): Double =
    1.12 * max(placeRadiusMeters, fitted.maxOfOrNull { it.distanceMeters + it.radiusMeters } ?: 0)

/** The scale without map tiles: the place in the middle and the extent reaching the nearer edge. */
internal fun plainScale(widthPx: Float, heightPx: Float, extentMeters: Double) =
    MapScale(Offset(widthPx / 2, heightPx / 2), (min(widthPx, heightPx) / 2 / extentMeters).toFloat())

/** Where [point] is drawn, given where [origin] is drawn. North is up. */
internal fun MapScale.toPx(origin: GeoPoint, point: GeoPoint): Offset {
    val (east, north) = metersFrom(origin, point)
    return Offset(centerPx.x + (east * pxPerMeter).toFloat(), centerPx.y - (north * pxPerMeter).toFloat())
}

/**
 * The top-left of each group's label, null for a group whose centre is off the map. A label goes just
 * outside its circle on the side away from the place; when that spot is taken (by the place's marker or a
 * label already placed) it turns round the circle, then moves further out. Groups near one another are the
 * usual case: photos of one neighbourhood.
 * @param circles each group's centre and radius in pixels
 * @param sizes each label's width and height in pixels
 * @param covered parts of the map something else is drawn on (the place chip)
 */
internal fun placeLabels(home: Offset, homeRadius: Float, circles: List<Pair<Offset, Float>>, sizes: List<Pair<Int, Int>>,
                         width: Float, height: Float, gap: Float, covered: List<Rect> = emptyList()): List<Offset?> {
    val taken = (covered + Rect(home.x - homeRadius, home.y - homeRadius, home.x + homeRadius, home.y + homeRadius)).toMutableList()
    return circles.mapIndexed { index, (center, radius) ->
        if (center.x !in 0f..width || center.y !in 0f..height) return@mapIndexed null
        val (labelWidth, labelHeight) = sizes[index]
        val away = center - home
        // Straight up when the group is on the place itself.
        val heading = if (away.getDistance() < 1f) -Math.PI / 2 else atan2(away.y.toDouble(), away.x.toDouble())
        fun spot(turnDegrees: Int, steps: Int): Rect {
            val angle = heading + Math.toRadians(turnDegrees.toDouble())
            val reach = radius + gap + (abs(cos(angle)) * labelWidth / 2 + abs(sin(angle)) * labelHeight / 2).toFloat() + steps * labelHeight
            val left = (center.x + (cos(angle) * reach).toFloat() - labelWidth / 2f).coerceIn(0f, max(0f, width - labelWidth))
            val top = (center.y + (sin(angle) * reach).toFloat() - labelHeight / 2f).coerceIn(0f, max(0f, height - labelHeight))
            return Rect(left, top, left + labelWidth, top + labelHeight)
        }
        val free = (0..3).firstNotNullOfOrNull { steps ->
            listOf(0, 45, -45, 90, -90, 135, -135, 180).firstNotNullOfOrNull { turn ->
                spot(turn, steps).takeIf { rect -> taken.none { it.inflate(gap).overlaps(rect) } }
            }
        } ?: spot(0, 0)
        taken += free
        free.topLeft
    }
}

internal fun RadiusZone.color(): Color = when (this) {
    RadiusZone.INSIDE -> KkokColors.High
    RadiusZone.EDGE -> KkokColors.Point
    RadiusZone.OUTSIDE -> KkokColors.Safe
}

internal fun hasExposureMap(result: SnsExposureResult, place: SnsPlaceOption?): Boolean =
    place?.center != null && mapGroups(result, place).isNotEmpty()

/**
 * Figma 3-5·3-7 노출 지도: the place with its protection radius, and each group as a circle with its photos,
 * coloured by where it lies against the radius. With [selectedGroupId] the map fits that group and fades the
 * others. Without map tiles (no app key, an x86 emulator, a map error) the same drawing stands on a plain
 * background. Draws nothing when the run gave no positions.
 */
@Composable
internal fun ExposureMap(
    result: SnsExposureResult,
    place: SnsPlaceOption?,
    modifier: Modifier = Modifier,
    selectedGroupId: String? = null,
    chip: String? = null,
) {
    val origin = place?.center ?: return
    val groups = remember(result, place) { mapGroups(result, place) }
    if (groups.isEmpty()) return
    val extent = mapExtentMeters(place.radiusMeters, fittedGroups(groups, selectedGroupId))
    var tiles by remember { mutableStateOf(kakaoMapAvailable()) }
    // The scale the tiles last reported is for the extent they were asked to show.
    var tileScale by remember(origin, extent) { mutableStateOf<MapScale?>(null) }
    // Where the labels were placed, for the lines that tie each to its circle.
    var labelRects by remember { mutableStateOf<List<Rect?>>(emptyList()) }
    val summary = "노출 지도, 보호 반경 ${radiusLabel(place.radiusMeters)}. " + RadiusZone.entries.mapNotNull { zone ->
        groups.filter { it.zone == zone }.takeIf { it.isNotEmpty() }?.let { "${zone.label} ${it.joinToString(", ") { g -> g.label }}" }
    }.joinToString(". ")

    BoxWithConstraints(modifier.clip(RoundedCornerShape(20.dp)).background(KkokColors.Gray100).testTag("exposure-map")
        .semantics { contentDescription = summary }) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        if (tiles) KkokMapBackdrop(origin, extent, Modifier.fillMaxSize(), onScale = { tileScale = it }, onFailed = { tiles = false })
        val scale = if (tiles) tileScale else plainScale(width, height, extent)
        if (scale != null) {
            val home = scale.toPx(origin, origin)
            val radiusPx = place.radiusMeters * scale.pxPerMeter
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(KkokColors.Primary.copy(alpha = .10f), radiusPx, home)
                drawCircle(KkokColors.Primary, radiusPx, home, style = Stroke(2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))))
                groups.forEach { group ->
                    val strength = if (selectedGroupId != null && group.id != selectedGroupId) .35f else 1f
                    val color = group.zone.color()
                    val center = scale.toPx(origin, group.center)
                    val radius = max(group.radiusMeters * scale.pxPerMeter, 12.dp.toPx())
                    drawCircle(color.copy(alpha = .28f * strength), radius, center)
                    drawCircle(color.copy(alpha = strength), radius, center, style = Stroke(2.dp.toPx()))
                    group.photos.forEach { photo ->
                        val dot = scale.toPx(origin, photo)
                        drawCircle(KkokColors.White.copy(alpha = strength), 5.dp.toPx(), dot)
                        drawCircle(color.copy(alpha = strength), 3.5.dp.toPx(), dot)
                    }
                }
            }
            val homeRadius = 15.dp.px()
            val gap = 4.dp.px()
            // The chip lies along the top, from the start.
            val covered = if (chip != null) listOf(Rect(0f, 0f, width * .8f, 48.dp.px())) else emptyList()
            val circles = groups.map { scale.toPx(origin, it.center) to max(it.radiusMeters * scale.pxPerMeter, 12.dp.px()) }
            fun strength(group: MapGroup) = if (selectedGroupId != null && group.id != selectedGroupId) .45f else 1f
            Canvas(Modifier.fillMaxSize()) {
                groups.forEachIndexed { index, group ->
                    val label = labelRects.getOrNull(index) ?: return@forEachIndexed
                    val (center, radius) = circles[index]
                    val reach = (label.center - center).getDistance()
                    // From the circle's edge to the label; nothing to tie when the label sits on the circle.
                    if (reach > radius + gap * 2) drawLine(group.zone.color().copy(alpha = strength(group)),
                        center + (label.center - center) * (radius / reach), label.center, strokeWidth = 1.5.dp.toPx())
                }
            }
            KkokText(radiusLabel(place.radiusMeters), Modifier.placedAt(home.x + radiusPx - 6.dp.px(), home.y, 1f, .5f, width, height),
                KkokTypography.LabelSmall, KkokColors.Primary)
            Layout(content = { groups.forEach { GroupLabel(it, Modifier.alpha(strength(it))) } }, modifier = Modifier.fillMaxSize()) { measurables, _ ->
                val placeables = measurables.map { it.measure(Constraints()) }
                val spots = placeLabels(home, homeRadius, circles, placeables.map { it.width to it.height }, width, height, gap, covered)
                val rects = spots.mapIndexed { index, spot -> spot?.let { Rect(it.x, it.y, it.x + placeables[index].width, it.y + placeables[index].height) } }
                if (rects != labelRects) labelRects = rects
                layout(width.roundToInt(), height.roundToInt()) {
                    placeables.forEachIndexed { index, placeable -> spots[index]?.let { placeable.place(it.x.roundToInt(), it.y.roundToInt()) } }
                }
            }
            Box(Modifier.placedAt(home.x, home.y, .5f, .5f, width, height).size(30.dp).background(KkokColors.White, CircleShape)
                .padding(2.dp).background(KkokColors.Primary, CircleShape), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.figma_sns_result_home), contentDescription = null, Modifier.size(15.dp),
                    colorFilter = ColorFilter.tint(KkokColors.White))
            }
        }
        if (chip != null) Row(Modifier.align(Alignment.TopStart).padding(10.dp).background(KkokColors.White, CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(R.drawable.figma_sns_result_home), contentDescription = null, Modifier.size(16.dp))
            KkokText(chip, style = KkokTypography.LabelLarge)
        }
        if (!tiles) KkokText("지도 배경 없이 위치 관계만 보여 드려요", Modifier.align(Alignment.BottomCenter).padding(8.dp),
            KkokTypography.LabelSmall, KkokColors.Gray500)
    }
}

@Composable
private fun androidx.compose.ui.unit.Dp.px(): Float = with(androidx.compose.ui.platform.LocalDensity.current) { toPx() }

/** "G1 5장" beside the group's circle. */
@Composable
private fun GroupLabel(group: MapGroup, modifier: Modifier) {
    Row(modifier.background(KkokColors.White, CircleShape).border(1.5.dp, group.zone.color(), CircleShape)
        .padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        KkokText(group.label, style = KkokTypography.TitleMedium.copy(fontSize = KkokTypography.LabelLarge.fontSize, lineHeight = KkokTypography.LabelLarge.lineHeight))
        KkokText("${group.photoCount}장", style = KkokTypography.LabelSmall, color = KkokColors.Gray500)
    }
}

/**
 * Places the content so that the point ([anchorX], [anchorY]) of it (0 start/top … 1 end/bottom) is at
 * ([x], [y]) of the parent, kept inside the parent's [width] × [height].
 */
private fun Modifier.placedAt(x: Float, y: Float, anchorX: Float, anchorY: Float, width: Float, height: Float) = layout { measurable, _ ->
    val placeable = measurable.measure(Constraints())
    val left = (x - placeable.width * anchorX).coerceIn(0f, max(0f, width - placeable.width))
    val top = (y - placeable.height * anchorY).coerceIn(0f, max(0f, height - placeable.height))
    layout(0, 0) { placeable.place(left.roundToInt(), top.roundToInt()) }
}

/** Figma 3-5 범례: 반경 안 · 경계 · 반경 밖 · 보호 반경. [offMap] groups are too far for the overview. */
@Composable
internal fun ExposureMapLegend(offMap: Int = 0) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RadiusZone.entries.forEach { zone ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(9.dp).background(zone.color(), CircleShape))
                KkokText(zone.label, style = KkokTypography.BodySmall, color = KkokColors.Gray600)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.size(width = 18.dp, height = 2.dp)) {
                drawLine(KkokColors.Primary, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
            }
            KkokText("보호 반경", style = KkokTypography.BodySmall, color = KkokColors.Gray600)
        }
    }
    if (offMap > 0) KkokText("${OVERVIEW_MAX_METERS / 1_000}km보다 먼 그룹 ${offMap}개는 지도에 넣지 않았어요",
        style = KkokTypography.LabelSmall, color = KkokColors.Gray500)
}
