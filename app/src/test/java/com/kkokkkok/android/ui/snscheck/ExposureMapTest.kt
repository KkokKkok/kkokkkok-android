package com.kkokkkok.android.ui.snscheck

import com.kkokkkok.android.location.GeoPoint
import com.kkokkkok.android.snscheck.CumulativeGroupSummary
import com.kkokkkok.android.snscheck.GroupMap
import com.kkokkkok.android.snscheck.GroupView
import com.kkokkkok.android.snscheck.RadiusZone
import com.kkokkkok.android.snscheck.SnsExposureResult
import com.kkokkkok.android.snscheck.SnsPlaceKind
import com.kkokkkok.android.snscheck.SnsPlaceOption
import com.kkokkkok.android.ui.map.metersFrom
import com.kkokkkok.android.ui.map.offsetPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Synthetic positions only (around 37.5, 127.0). */
class ExposureMapTest {
    private val home = GeoPoint(37.5, 127.0)
    private val place = SnsPlaceOption("p", "합성 집", "", "", SnsPlaceKind.HOME, radiusMeters = 300, center = home)

    private fun group(id: String, band: String, distance: Int?, photos: Int = 2) = CumulativeGroupSummary(
        id = id, name = id, photoCount = photos, independentPhotoCount = photos, visitDays = 1, distanceBand = band, evidence = emptyList(),
        map = distance?.let { GroupMap(offsetPoint(home, it.toDouble(), 0.0), it, listOf(offsetPoint(home, it.toDouble(), 20.0))) },
    )

    private fun result(vararg groups: CumulativeGroupSummary) = SnsExposureResult(
        sampleScore = 50, sampleRiskLabel = "주의", selectedPostCount = 0, cues = emptyList(), posts = emptyList(), isMock = false,
        algorithmVersion = "v", scoreStatus = "calculated", notice = "", groups = groups.toList(),
    )

    @Test fun offsetAndDistanceAreInverse() {
        val (east, north) = metersFrom(home, offsetPoint(home, 270.0, -40.0))
        assertEquals(270.0, east, 0.01)
        assertEquals(-40.0, north, 0.01)
    }

    @Test fun groupsWithAPositionAreDrawnWithTheirZone() {
        val groups = mapGroups(result(group("in", "within_500m", 80), group("edge", "within_500m", 270),
            group("out", "within_1km", 520), group("unplaced", "within_1km", null)), place)
        assertEquals(listOf("G1", "G2", "G3"), groups.map { it.label })
        assertEquals(listOf(RadiusZone.INSIDE, RadiusZone.EDGE, RadiusZone.OUTSIDE), groups.map { it.zone })
    }

    @Test fun noMapWithoutThePlacePointOrAnyGroupPosition() {
        assertTrue(hasExposureMap(result(group("in", "within_500m", 80)), place))
        assertFalse(hasExposureMap(result(group("in", "within_500m", 80)), place.copy(center = null)))
        assertFalse(hasExposureMap(result(group("unplaced", "within_500m", null)), place))
    }

    @Test fun overviewFitsNearGroupsAndADetailFitsItsGroup() {
        val groups = mapGroups(result(group("in", "within_500m", 80), group("far", "over_3km", 12_000)), place)
        // The far group is left off the overview: the protection radius (300 m) is then the widest thing shown.
        assertEquals(listOf("in"), fittedGroups(groups, null).map { it.id })
        assertEquals(1.12 * 300, mapExtentMeters(300, fittedGroups(groups, null)), 0.001)
        assertEquals(1.12 * 12_100, mapExtentMeters(300, fittedGroups(groups, "far")), 0.001)
    }

    @Test fun plainScalePutsThePlaceInTheMiddleAndNorthUp() {
        val scale = plainScale(400f, 600f, 500.0)
        assertEquals(0.4f, scale.pxPerMeter, 0.0001f)
        val centre = scale.toPx(home, home)
        assertEquals(200f, centre.x, 0.01f)
        assertEquals(300f, centre.y, 0.01f)
        val northEast = scale.toPx(home, offsetPoint(home, 100.0, 250.0))
        assertEquals(240f, northEast.x, 0.05f)
        assertEquals(200f, northEast.y, 0.05f)
    }

    @Test fun labelsOfGroupsOnOneSpotDoNotCoverEachOtherOrThePlace() {
        val home = androidx.compose.ui.geometry.Offset(200f, 200f)
        // Three groups on the place itself, one to the east, one off the map.
        val circles = listOf(home to 40f, home to 40f, home to 40f, androidx.compose.ui.geometry.Offset(300f, 200f) to 40f,
            androidx.compose.ui.geometry.Offset(900f, 200f) to 40f)
        val sizes = List(circles.size) { 80 to 30 }
        val spots = placeLabels(home, 15f, circles, sizes, 400f, 400f, 4f)
        assertEquals(null, spots[4])
        val rects = spots.take(4).map { androidx.compose.ui.geometry.Rect(it!!.x, it.y, it.x + 80, it.y + 30) }
        val marker = androidx.compose.ui.geometry.Rect(185f, 185f, 215f, 215f)
        rects.forEachIndexed { index, rect ->
            assertFalse("label $index covers the place", rect.overlaps(marker))
            assertTrue("label $index is on the map", rect.left >= 0f && rect.top >= 0f && rect.right <= 400f && rect.bottom <= 400f)
            rects.drop(index + 1).forEach { other -> assertFalse("labels overlap", rect.overlaps(other)) }
        }
        // The first is straight above its circle; the eastern group's label is east of its centre, kept on the map.
        assertEquals(200f, rects[0].center.x, 0.5f)
        assertTrue(rects[0].bottom <= 160f)
        assertTrue(rects[3].left >= 300f)
    }

    @Test fun detailLineNamesTheZoneAndDistanceOrTheBand() {
        val placed = GroupView("G1", group("in", "within_500m", 84), "합성")
        assertEquals("보호 반경 300m 안 · 합성 집에서 약 80m", detailMeta(placed, place))
        assertEquals("사진 2장 · 집에서 약 80m · 반경 안", groupMeta(placed, place))
        val unplaced = GroupView("G2", group("unplaced", "within_1km", null), "합성")
        assertEquals("합성 집에서 1km 이내", detailMeta(unplaced, place))
        assertEquals("사진 2장 · 집에서 1km 이내", groupMeta(unplaced, place))
    }
}
