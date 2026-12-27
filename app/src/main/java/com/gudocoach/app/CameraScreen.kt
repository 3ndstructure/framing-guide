package com.gudocoach.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Size as PxSize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * 폰이 수평에서 기운 각도(도). 세로로 들든 가로로 들든 가까운 쪽 수평을 기준으로 한다.
 * 폰을 눕혀서 내려다볼 때는 알 수 없으므로 null.
 */
@Composable
fun rememberRoll(): Float? {
    val ctx = LocalContext.current
    var roll by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var smooth = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val (x, y, z) = e.values
                if (abs(z) > 8.5f) { roll = null; return }
                val deg = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
                val r = deg - (deg / 90f).roundToInt() * 90f
                smooth += (r - smooth) * .2f
                roll = smooth
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    return roll
}

@Composable
fun CameraScreen(vm: AppVm) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val main = remember { ContextCompat.getMainExecutor(ctx) }

    var subject by remember { mutableStateOf<Subject?>(null) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(0) }

    val previewView = remember {
        PreviewView(ctx).apply {
            // 색감을 화면에 바로 입히려면 TextureView 방식이어야 한다.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val controller = remember { LifecycleCameraController(ctx) }

    DisposableEffect(owner) {
        val faces = FaceDetection.getClient(
            FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setMinFaceSize(.08f).build()
        )
        val objects = ObjectDetection.getClient(
            ObjectDetectorOptions.Builder().setDetectorMode(ObjectDetectorOptions.STREAM_MODE).build()
        )
        var lastSeen = 0L
        val ratio = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
        controller.previewResolutionSelector = ratio.build()
        controller.imageAnalysisResolutionSelector = ratio.build()
        // 사진은 약 1200만 화소까지만. 더 크면 색감을 입힐 때 메모리가 모자랄 수 있다.
        controller.imageCaptureResolutionSelector = ratio
            .setResolutionStrategy(ResolutionStrategy(PxSize(4000, 3000), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
            .build()
        controller.imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(
            main,
            // 결과 좌표를 화면(PreviewView) 기준으로 받는다.
            MlKitAnalyzer(listOf(faces, objects), ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, main) { result ->
                val w = previewView.width.toFloat()
                val h = previewView.height.toFloat()
                if (w <= 0f || h <= 0f) return@MlKitAnalyzer
                val face = result.getValue(faces)?.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                val obj = result.getValue(objects)?.firstOrNull()
                val found = when {
                    // 얼굴 상자는 머리만 잡으므로 상반신 크기로 어림한다.
                    face != null -> face.boundingBox.let { Subject(it.exactCenterX() / w, it.exactCenterY() / h, it.height() / h * 1.8f, true) }
                    obj != null -> obj.boundingBox.let { Subject(it.exactCenterX() / w, it.exactCenterY() / h, it.height() / h) }
                    else -> null
                }
                val now = SystemClock.elapsedRealtime()
                val prev = subject
                if (found != null) {
                    lastSeen = now
                    // 떨림을 줄이기 위해 이전 위치와 섞는다.
                    subject = if (prev == null || prev.isFace != found.isFace) found else Subject(
                        prev.cx + (found.cx - prev.cx) * .5f, prev.cy + (found.cy - prev.cy) * .5f,
                        prev.size + (found.size - prev.size) * .5f, found.isFace,
                    )
                } else if (now - lastSeen > 800) subject = null
            },
        )
        previewView.controller = controller
        controller.bindToLifecycle(owner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            faces.close()
            objects.close()
        }
    }

    // 카메라가 켜져 있는 동안 위치를 받아 둔다. 찍는 순간 가장 최근 위치를 사진에 넣는다.
    KeepLocationFresh(vm.saveLocation)

    // 추천 구도의 미리보기에 쓸 지금 화면. 1초에 한 번쯤이면 충분하다.
    LaunchedEffect(Unit) {
        while (true) {
            previewView.bitmap?.let { full ->
                val small = withContext(Dispatchers.Default) { Bitmap.createScaledBitmap(full, 270, 360, true) }
                if (small !== full) full.recycle()
                frame = small
            }
            delay(900)
        }
    }

    val c = comp(vm.compId)
    val roll = rememberRoll()
    val advice = advise(c, subject, roll)
    LaunchedEffect(advice.ok) { if (advice.ok) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }

    val zoom by controller.zoomState.observeAsState()
    val matrix = vm.matrix
    val pickRef = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { vm.refPhoto = withContext(Dispatchers.IO) { PhotoStore.loadSmall(ctx, uri) } }
    }

    var menu by remember { mutableStateOf(false) }
    val pickImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.import(uri) }

    fun shoot() {
        if (busy) return
        busy = true
        error = null
        vm.notice = null
        val subjectAtShot = subject
        val locationAtShot = if (vm.saveLocation && hasFineLocation(ctx)) LastLocation.fresh() else null
        controller.takePicture(main, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val buffer = image.planes[0].buffer
                val jpeg = ByteArray(buffer.remaining()).also { buffer.get(it) }
                val crop = image.cropRect
                val rotation = image.imageInfo.rotationDegrees
                image.close()
                scope.launch {
                    val shot = withContext(Dispatchers.Default) {
                        runCatching {
                            val bitmap = PhotoStore.decode(jpeg, crop, rotation)
                            Shot(bitmap, PhotoStore.preview(bitmap), jpeg, subjectAtShot, vm.compId, vm.scene, locationAtShot)
                        }.getOrNull()
                    }
                    busy = false
                    if (shot != null) vm.onShot(shot)
                    else error = "사진을 처리하지 못했어요. 다시 찍어주세요."
                }
            }
            override fun onError(e: ImageCaptureException) {
                busy = false
                error = "사진을 찍지 못했어요. 다시 시도해 주세요."
            }
        })
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Scene.entries.forEach { s -> TextTab(s.label, s == vm.scene) { vm.pickScene(s) } }
            Spacer(Modifier.weight(1f))
            if (TrackService.running) IconButton({ vm.screen = Screen.TRACKS }) { Icon(Icons.Default.LocationOn, "위치 기록 중", tint = Accent) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "더보기", tint = Ink) }
                DropdownMenu(menu, { menu = false }, containerColor = Color.White) {
                    listOf<Pair<String, () -> Unit>>(
                        "사진 불러오기" to { pickImport.launch(arrayOf("image/*")) },
                        "위치 기록" to { vm.screen = Screen.TRACKS },
                        "필름 기록" to { vm.screen = Screen.FILM },
                        "설정" to { vm.screen = Screen.SETTINGS },
                    ).forEach { (label, go) ->
                        DropdownMenuItem({ Text(label, fontSize = 16.sp, color = Ink) }, { menu = false; go() })
                    }
                }
            }
        }

        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(0.dp)).background(Color.Black)) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    renderEffect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix)).asComposeRenderEffect()
                },
            )
            vm.refPhoto?.let {
                Image(it.asImageBitmap(), "겹쳐 보는 참고 사진", Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .38f)
            }
            val line = if (advice.ok) Sun else Color.White
            Canvas(Modifier.fillMaxSize()) {
                drawGuide(c, line.copy(alpha = .95f), 1.8.dp.toPx(), advice.mirrored)
                // 주인공을 놓을 자리
                advice.target?.let { t ->
                    val at = Offset((t.x ?: subject?.cx ?: .5f) * size.width, (t.y ?: subject?.cy ?: .5f) * size.height)
                    drawCircle(line, 28.dp.toPx(), at, style = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
                }
                // 앱이 주인공이라고 본 곳
                subject?.let { s ->
                    val at = Offset(s.cx * size.width, s.cy * size.height)
                    drawCircle(Color.Black.copy(alpha = .35f), 9.dp.toPx(), at)
                    drawCircle(line, 6.dp.toPx(), at)
                }
                // 수평선: 기울어졌을 때만
                if (roll != null && !c.skipLevel && abs(roll) > LEVEL_TOL && abs(roll) < 20f) {
                    rotate(roll) {
                        drawLine(Sun, Offset(size.width * .2f, center.y), Offset(size.width * .8f, center.y), 2.dp.toPx())
                    }
                }
            }
            Text(
                "${c.name} · ${"%.1f".format(zoom?.zoomRatio ?: 1f)}배",
                Modifier.padding(12.dp).clip(RoundedCornerShape(16.dp)).background(Ink.copy(alpha = .72f)).padding(horizontal = 12.dp, vertical = 5.dp),
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
            Column(Modifier.align(Alignment.BottomCenter).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val z = zoom
                if (z != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(.6f, 1f, 2f, 3f, 5f).filter { it >= z.minZoomRatio - .01f && it <= z.maxZoomRatio + .01f }.forEach { r ->
                        val on = abs(z.zoomRatio - r) < .05f
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(if (on) Sun else Ink.copy(alpha = .6f))
                                .clickable(role = Role.Button) { controller.setZoomRatio(r) }.semantics { contentDescription = "줌 ${r}배" },
                            contentAlignment = Alignment.Center,
                        ) { Text(if (r < 1f) ".6" else r.toInt().toString(), color = if (on) Ink else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
                Box(
                    Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
                        .background(if (advice.ok) Sun else Ink.copy(alpha = .82f)).padding(horizontal = 18.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(error ?: vm.notice ?: advice.text, color = if (advice.ok) Ink else Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
                }
            }
        }

        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextTab("추천 구도", tab == 0) { tab = 0 }
            TextTab("색감", tab == 1) { tab = 1 }
            Spacer(Modifier.weight(1f))
            Text(
                "30가지 모두 보기",
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { vm.screen = Screen.LIBRARY }.padding(horizontal = 12.dp, vertical = 12.dp),
                color = Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
        }

        Box(Modifier.fillMaxWidth().height(122.dp)) {
            if (tab == 0) {
                val ids = (vm.scene.suggest + vm.compId).distinct()
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ids, key = { it }) { id ->
                        val g = comp(id)
                        val on = id == vm.compId
                        Column(
                            Modifier.width(78.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.RadioButton) { vm.compId = id }.padding(3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(66.dp, 80.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Accent else Pale)
                                    .padding(if (on) 3.dp else 0.dp).clip(RoundedCornerShape(8.dp)).background(Pale)
                            ) {
                                val f = frame
                                if (g.live && f != null) CroppedPhoto(f, cropFor(g, subject), matrix, Modifier.fillMaxSize())
                                else GuideIcon(g, Modifier.fillMaxSize().padding(10.dp))
                            }
                            Text(
                                g.name, Modifier.padding(top = 4.dp), fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = Ink, maxLines = 2,
                            )
                        }
                    }
                }
            } else MoodStrip(vm, frame)
        }

        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (vm.refPhoto == null) "참고 사진\n겹쳐보기" else "참고 사진\n끄기",
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) {
                        if (vm.refPhoto == null) pickRef.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        else vm.refPhoto = null
                    }.padding(vertical = 6.dp, horizontal = 4.dp),
                    fontSize = 13.sp, lineHeight = 17.sp, color = Accent, fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                Modifier.size(74.dp).clip(CircleShape).background(Ink).padding(4.dp).clip(CircleShape).background(Color.White).padding(5.dp)
                    .clip(CircleShape).background(if (busy) Sub else if (advice.ok) Accent else Ink)
                    .clickable(enabled = !busy, role = Role.Button) { shoot() }.semantics { contentDescription = "사진 찍기" }
            )
            Text(
                "색감\n${MOODS[vm.mood].name}", Modifier.weight(1f), fontSize = 13.sp, lineHeight = 17.sp, color = Sub, textAlign = TextAlign.End,
            )
        }
    }
}
