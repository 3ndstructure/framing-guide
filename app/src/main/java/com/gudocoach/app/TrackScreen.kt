package com.gudocoach.app

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val DAY = SimpleDateFormat("M월 d일 (E)", Locale.KOREAN)
private val CLOCK = SimpleDateFormat("HH:mm", Locale.KOREAN)
private val FILE_DAY = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)

private fun aheadText(sec: Int) = when {
    sec == 0 -> "카메라 시계와 폰 시계가 같아요"
    else -> {
        val a = abs(sec)
        val amount = listOfNotNull((a / 3600).takeIf { it > 0 }?.let { "${it}시간" }, (a % 3600 / 60).takeIf { it > 0 }?.let { "${it}분" }, (a % 60).takeIf { it > 0 }?.let { "${it}초" }).joinToString(" ")
        "카메라 시계가 폰보다 $amount ${if (sec > 0) "빨라요" else "느려요"}"
    }
}

@Composable
fun TrackScreen(vm: AppVm) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tracks by remember { mutableStateOf<List<TrackInfo>>(emptyList()) }
    var points by remember { mutableStateOf<List<TrackPoint>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var photos by remember { mutableStateOf<List<GeoPhoto>>(emptyList()) }
    var working by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf<TrackInfo?>(null) }
    var deleting by remember { mutableStateOf<TrackInfo?>(null) }

    suspend fun reload() {
        val (t, p) = withContext(Dispatchers.IO) { TrackStore.list(ctx) to TrackStore.allPoints(ctx) }
        tracks = t; points = p
    }
    // 기록 중에는 점이 늘 때마다, 끝나면 한 번 더 목록을 새로 읽는다.
    LaunchedEffect(TrackService.running, TrackService.points / 5) { reload() }

    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        vm.markAskedLocation()
        if (got[Manifest.permission.ACCESS_FINE_LOCATION] == true) { message = null; TrackService.start(ctx, vm.trackDense) }
        else message = "위치 기록에는 '정확한 위치' 허용이 필요해요. 폰 설정의 앱 권한에서 허용해 주세요."
    }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            working = true; result = null
            photos = withContext(Dispatchers.IO) { uris.map { Geotagger.inspect(ctx, it) } }
            working = false
        }
    }
    val saveGpx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        val t = exporting
        exporting = null
        if (uri != null && t != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val gpx = toGpx(parseTrack(t.file.readText()), "GudoCoach ${FILE_DAY.format(Date(t.start))}")
                    ctx.contentResolver.openOutputStream(uri)!!.use { it.write(gpx.toByteArray()) }
                }.isSuccess
            }
            message = if (ok) "GPX 파일을 저장했어요." else "GPX 파일을 저장하지 못했어요."
        }
    }

    fun start() {
        if (hasFineLocation(ctx)) { message = null; TrackService.start(ctx, vm.trackDense) }
        else askLocation.launch(
            listOfNotNull(
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
                if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null,
            ).toTypedArray()
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("위치 기록") { vm.screen = Screen.CAMERA }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                "촬영 나갈 때 기록을 켜 두면 폰이 지나온 길을 적어 둬요. 카메라와 연결하지 않아도 되고, 나중에 사진을 폰으로 옮긴 뒤 찍은 시각에 맞춰 위치를 넣어요.",
                fontSize = 15.sp, lineHeight = 23.sp, color = Ink,
            )

            // 기록 켜고 끄기
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (TrackService.running) Pale else Soft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (TrackService.running) {
                    Text("기록하는 중", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        if (TrackService.points == 0) "첫 위치를 찾고 있어요. 실내에서는 시간이 걸릴 수 있어요."
                        else "지금까지 ${TrackService.points}곳 · 마지막 ${CLOCK.format(Date(TrackService.lastTime))}",
                        fontSize = 15.sp, color = Ink,
                    )
                    PrimaryButton("기록 끝내기", Modifier.fillMaxWidth()) { TrackService.stop(ctx) }
                } else {
                    Text("기록 간격", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("1분마다 (배터리 절약)", !vm.trackDense) { vm.pickTrackDense(false) }
                        Chip("10초마다", vm.trackDense) { vm.pickTrackDense(true) }
                    }
                    Text("걸으며 찍을 때는 1분이면 충분해요. 차나 자전거로 움직일 때는 10초가 좋아요.", fontSize = 13.sp, lineHeight = 19.sp, color = Sub)
                    PrimaryButton("기록 시작", Modifier.fillMaxWidth()) { start() }
                }
            }
            message?.let { Text(it, fontSize = 14.sp, lineHeight = 21.sp, color = Ink) }

            // 사진에 위치 넣기
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("사진에 위치 넣기", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("카메라에서 폰으로 옮긴 JPG 사진을 고르면, 찍은 시각에 있던 곳을 기록에서 찾아 넣어요.", fontSize = 14.sp, lineHeight = 21.sp, color = Sub)
                SecondaryButton(if (working) "사진을 읽는 중" else "사진 고르기", Modifier.fillMaxWidth(), enabled = !working && points.isNotEmpty()) {
                    pickPhotos.launch(arrayOf("image/jpeg"))
                }
                if (points.isEmpty()) Text("아직 기록이 없어요. 먼저 위치 기록을 남겨 주세요.", fontSize = 13.sp, color = Sub)

                if (photos.isNotEmpty()) {
                    val noTime = photos.count { it.cameraTime == null }
                    val already = photos.count { it.cameraTime != null && it.hasGps }
                    val todo = photos.filter { it.cameraTime != null && !it.hasGps }
                    val matched = todo.mapNotNull { p -> Geotagger.fixFor(p, points, vm.clockAheadSec)?.let { p to it } }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Soft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("고른 사진 ${photos.size}장", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("위치를 넣을 수 있어요: ${matched.size}장", fontSize = 15.sp, color = Ink, fontWeight = FontWeight.SemiBold)
                        if (todo.size - matched.size > 0) Text("그 시각의 기록이 없어요: ${todo.size - matched.size}장", fontSize = 14.sp, color = Ink)
                        if (already > 0) Text("이미 위치가 있어 그대로 둬요: ${already}장", fontSize = 14.sp, color = Ink)
                        if (noTime > 0) Text("찍은 시각이 적혀 있지 않아요: ${noTime}장", fontSize = 14.sp, color = Ink)

                        Text(aheadText(vm.clockAheadSec), Modifier.padding(top = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        Text("카메라 시계가 폰과 다르면 여기서 맞춰요. 맞는 장수가 바로 바뀌어요.", fontSize = 13.sp, lineHeight = 19.sp, color = Sub)
                        listOf(listOf(-3600 to "-1시간", -60 to "-1분", -10 to "-10초"), listOf(3600 to "+1시간", 60 to "+1분", 10 to "+10초")).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { (d, label) -> Chip(label, false) { vm.pickClockAhead(vm.clockAheadSec + d) } }
                            }
                        }
                        if (vm.clockAheadSec != 0) Row { Chip("시계 차이 없음으로", false) { vm.pickClockAhead(0) } }

                        PrimaryButton(
                            if (working) "넣는 중" else "${matched.size}장에 위치 넣기", Modifier.fillMaxWidth().padding(top = 6.dp),
                            enabled = !working && matched.isNotEmpty(),
                        ) {
                            scope.launch {
                                working = true
                                val done = withContext(Dispatchers.IO) { matched.map { (p, fix) -> Geotagger.write(ctx, p, fix) } }
                                working = false
                                val written = done.count { it == GeoResult.WRITTEN }
                                val copied = done.count { it == GeoResult.COPIED }
                                val failed = done.count { it == GeoResult.FAILED }
                                result = listOfNotNull(
                                    "${written}장에 위치를 넣었어요.".takeIf { written > 0 },
                                    "${copied}장은 원래 파일을 고칠 수 없어, 위치를 넣은 사본을 갤러리의 GudoCoach 폴더에 만들었어요.".takeIf { copied > 0 },
                                    "${failed}장은 넣지 못했어요.".takeIf { failed > 0 },
                                ).joinToString(" ")
                                photos = emptyList()
                            }
                        }
                    }
                }
                result?.let { Text(it, fontSize = 14.sp, lineHeight = 21.sp, color = Ink, fontWeight = FontWeight.SemiBold) }
            }

            // 기록 목록
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("남긴 기록", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                if (tracks.isEmpty()) Text("아직 없어요.", fontSize = 14.sp, color = Sub)
                tracks.forEach { t ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Soft).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(DAY.format(Date(t.start)), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        Text("${CLOCK.format(Date(t.start))} ~ ${CLOCK.format(Date(t.end))} · ${t.count}곳", fontSize = 14.sp, color = Sub)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Chip("GPX로 내보내기", false) { exporting = t; saveGpx.launch("GudoCoach_${FILE_DAY.format(Date(t.start))}.gpx") }
                            if (deleting === t) Chip("정말 지우기", true) {
                                deleting = null
                                scope.launch { withContext(Dispatchers.IO) { t.file.delete() }; reload() }
                            } else Chip("지우기", false) { deleting = t }
                        }
                    }
                }
                Text("GPX 파일은 컴퓨터의 라이트룸 같은 프로그램에서 RAW 사진에 위치를 넣을 때 쓸 수 있어요.", fontSize = 13.sp, lineHeight = 19.sp, color = Sub)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
