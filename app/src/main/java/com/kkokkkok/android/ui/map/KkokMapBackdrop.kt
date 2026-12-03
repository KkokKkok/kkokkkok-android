package com.kkokkkok.android.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.vectormap.GestureType
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kkokkkok.android.BuildConfig
import com.kkokkkok.android.location.GeoPoint
import kotlin.math.cos

/** Where a map drew its centre and how many pixels a metre takes there, for drawing over the map. */
data class MapScale(val centerPx: Offset, val pxPerMeter: Float)

private const val METERS_PER_DEGREE = 111_320.0

/** The point [eastMeters] east and [northMeters] north of [origin]. Flat: for the few km a map shows. */
internal fun offsetPoint(origin: GeoPoint, eastMeters: Double, northMeters: Double) = GeoPoint(
    (origin.latitude + northMeters / METERS_PER_DEGREE).coerceIn(-90.0, 90.0),
    (origin.longitude + eastMeters / (METERS_PER_DEGREE * cos(Math.toRadians(origin.latitude)))).coerceIn(-180.0, 180.0),
)

/** Metres east and north of [origin] to [point]; the inverse of [offsetPoint]. */
internal fun metersFrom(origin: GeoPoint, point: GeoPoint): Pair<Double, Double> = Pair(
    (point.longitude - origin.longitude) * METERS_PER_DEGREE * cos(Math.toRadians(origin.latitude)),
    (point.latitude - origin.latitude) * METERS_PER_DEGREE,
)

/** False on a build without the Kakao app key and on devices the map SDK does not run on (x86 emulators). */
fun kakaoMapAvailable(): Boolean = BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank() &&
    runCatching { com.kakao.vectormap.KakaoMapSdk.isInitialized() }.getOrDefault(false)

/**
 * A still Kakao map centred on [center] that shows at least [extentMeters] each way (Figma 3-5·3-7 노출 지도).
 * It draws tiles only; [onScale] says where the centre is and how large a metre is each time the camera
 * settles, so the caller can draw over it. [onFailed] when the map cannot be drawn.
 */
@Composable
fun KkokMapBackdrop(
    center: GeoPoint,
    extentMeters: Double,
    modifier: Modifier = Modifier,
    onScale: (MapScale) -> Unit,
    onFailed: () -> Unit,
) {
    val latestScale by rememberUpdatedState(onScale)
    val latestFailed by rememberUpdatedState(onFailed)
    val latestView by rememberUpdatedState(center to extentMeters)
    var map by remember { mutableStateOf<KakaoMap?>(null) }
    val view = remember { mutableStateOf<MapView?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    fun report(kakaoMap: KakaoMap) {
        val (point, extent) = latestView
        val north = offsetPoint(point, 0.0, extent)
        val origin = runCatching { kakaoMap.toScreenPoint(LatLng.from(point.latitude, point.longitude)) }.getOrNull() ?: return
        val edge = runCatching { kakaoMap.toScreenPoint(LatLng.from(north.latitude, north.longitude)) }.getOrNull() ?: return
        val pxPerMeter = ((origin.y - edge.y) / extent).toFloat()
        if (pxPerMeter > 0f) latestScale(MapScale(Offset(origin.x.toFloat(), origin.y.toFloat()), pxPerMeter))
    }

    AndroidView(
        factory = { context ->
            MapView(context).also { mapView ->
                view.value = mapView
                mapView.start(object : MapLifeCycleCallback() {
                    override fun onMapDestroy() { map = null }
                    override fun onMapError(error: Exception) { map = null; latestFailed() }
                }, object : KakaoMapReadyCallback() {
                    override fun getPosition(): LatLng = LatLng.from(center.latitude, center.longitude)
                    override fun getZoomLevel(): Int = 15
                    override fun onMapReady(kakaoMap: KakaoMap) {
                        GestureType.entries.forEach { kakaoMap.setGestureEnable(it, false) }
                        kakaoMap.setOnCameraMoveEndListener { moved, _, _ -> report(moved) }
                        map = kakaoMap
                    }
                })
            }
        },
        modifier = modifier.testTag("kkok-map-backdrop"),
    )
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.value?.resume()
                Lifecycle.Event.ON_PAUSE -> view.value?.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            view.value?.finish()
            map = null
        }
    }
    LaunchedEffect(map, center, extentMeters) {
        val kakaoMap = map ?: return@LaunchedEffect
        val corners = listOf(0.0 to extentMeters, 0.0 to -extentMeters, extentMeters to 0.0, -extentMeters to 0.0)
            .map { (east, north) -> offsetPoint(center, east, north).let { LatLng.from(it.latitude, it.longitude) } }
        kakaoMap.moveCamera(CameraUpdateFactory.fitMapPoints(corners.toTypedArray(), 0))
        report(kakaoMap)
    }
}
