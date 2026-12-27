package com.gudocoach.app

import android.Manifest
import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale

object FilmStore {
    private fun dir(ctx: Context) = File(ctx.filesDir, "film").apply { mkdirs() }

    fun list(ctx: Context): List<Roll> = (dir(ctx).listFiles() ?: emptyArray())
        .mapNotNull { f -> f.name.removeSuffix(".txt").toLongOrNull()?.let { id -> runCatching { parseRoll(id, f.readText()) }.getOrNull() } }
        .sortedByDescending { it.id }

    fun save(ctx: Context, roll: Roll) {
        // 쓰다가 끊겨도 기록이 깨지지 않게, 새 파일에 다 쓴 뒤 바꿔치기한다.
        val tmp = File(dir(ctx), "${roll.id}.tmp")
        tmp.writeText(roll.serialize())
        tmp.renameTo(File(dir(ctx), "${roll.id}.txt"))
    }

    fun delete(ctx: Context, roll: Roll) { File(dir(ctx), "${roll.id}.txt").delete() }
}

/** 화면이 떠 있는 동안 위치를 받아 LastLocation에 넣어 둔다. */
@android.annotation.SuppressLint("MissingPermission")
@Composable
fun KeepLocationFresh(enabled: Boolean) {
    val ctx = LocalContext.current
    DisposableEffect(enabled) {
        val lm = ctx.getSystemService(android.location.LocationManager::class.java)
        val listener = android.location.LocationListener { LastLocation.value = it }
        val provider = bestProvider(lm)
        val on = enabled && provider != null && hasFineLocation(ctx)
        if (on) runCatching {
            lm.getLastKnownLocation(provider!!)?.let { if (LastLocation.value == null) LastLocation.value = it }
            lm.requestLocationUpdates(
                provider, android.location.LocationRequest.Builder(5_000L).setQuality(android.location.LocationRequest.QUALITY_HIGH_ACCURACY).build(),
                ctx.mainExecutor, listener,
            )
        }
        onDispose { if (on) lm.removeUpdates(listener) }
    }
}

private val STAMP = SimpleDateFormat("M월 d일 HH:mm", Locale.KOREAN)

/** 스캔 파일에 컷 기록(찍은 시각, 위치, 롤과 메모)을 적는다. */
private fun writeFrame(ctx: Context, photo: GeoPhoto, roll: Roll, frame: Frame): GeoResult =
    Geotagger.edit(ctx, photo) { exif ->
        val (time, offset) = exifTimeStrings(frame.time, ZoneId.systemDefault())
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, time)
        exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offset)
        if (frame.lat != null && frame.lon != null) {
            exif.setLatLong(frame.lat, frame.lon)
            frame.alt?.let { exif.setAltitude(it) }
        }
        exif.setAttribute(
            ExifInterface.TAG_IMAGE_DESCRIPTION,
            listOf(roll.name, roll.film, "${frame.no}번째 컷", frame.note).filter { it.isNotBlank() }.joinToString(" / "),
        )
    }

@Composable
fun FilmScreen(vm: AppVm) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var rolls by remember { mutableStateOf<List<Roll>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var film by remember { mutableStateOf("") }
    var memo by remember { mutableStateOf("") }
    var canLocate by remember { mutableStateOf(hasFineLocation(ctx)) }
    var deleting by remember { mutableStateOf<Long?>(null) }
    // 스캔에 넣기
    var target by remember { mutableStateOf<Roll?>(null) }
    var scans by remember { mutableStateOf<List<GeoPhoto>>(emptyList()) }
    var firstNo by remember { mutableIntStateOf(1) }
    var reversed by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    suspend fun reload() { rolls = withContext(Dispatchers.IO) { FilmStore.list(ctx) } }
    fun store(roll: Roll) = scope.launch { withContext(Dispatchers.IO) { FilmStore.save(ctx, roll) }; reload() }
    LaunchedEffect(Unit) { reload() }
    KeepLocationFresh(canLocate)

    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        vm.markAskedLocation()
        canLocate = got[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }
    val pickScans = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            working = true; result = null
            // 고른 순서는 알 수 없으므로 파일 이름 순서로 놓는다.
            scans = withContext(Dispatchers.IO) { uris.map { Geotagger.inspect(ctx, it) }.sortedWith(compareBy(NATURAL_ORDER) { it.name }) }
            firstNo = 1; reversed = false
            working = false
        }
    }

    val active = rolls.firstOrNull { !it.finished }

    Column(Modifier.fillMaxSize()) {
        TopBar("필름 기록") { vm.screen = Screen.CAMERA }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (active == null) {
                Text("필름카메라로 한 컷 찍을 때마다 버튼을 눌러 시각과 위치를 적어 둬요. 현상한 뒤 스캔 파일에 그 기록을 넣을 수 있어요.", fontSize = 15.sp, lineHeight = 23.sp, color = Ink)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Soft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("새 롤", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("롤 이름") }, placeholder = { Text("예: 겨울 제주") }, shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(film, { film = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("필름 (선택)") }, placeholder = { Text("예: Portra 400") }, shape = RoundedCornerShape(14.dp))
                    PrimaryButton("이 롤로 시작", Modifier.fillMaxWidth()) {
                        store(Roll(System.currentTimeMillis(), cleanField(name).ifEmpty { "롤 ${rolls.size + 1}" }, cleanField(film)))
                        name = ""; film = ""
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Pale).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(active.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(listOf(active.film, "${active.frames.size}컷 기록함").filter { it.isNotBlank() }.joinToString(" · "), fontSize = 15.sp, color = Ink)
                    OutlinedTextField(memo, { memo = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("이번 컷 메모 (선택)") }, placeholder = { Text("예: f/5.6 1/125") }, shape = RoundedCornerShape(14.dp))
                    PrimaryButton("${active.nextNo}번째 컷 기록", Modifier.fillMaxWidth().heightIn(min = 72.dp)) {
                        val loc = if (canLocate) LastLocation.fresh() else null
                        val frame = Frame(active.nextNo, System.currentTimeMillis(), loc?.latitude, loc?.longitude, loc?.takeIf { it.hasAltitude() }?.altitude, cleanField(memo))
                        store(active.copy(frames = active.frames + frame))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    if (!canLocate) {
                        Text("지금은 시각만 적혀요. 위치도 적으려면 위치를 허용해 주세요.", fontSize = 13.sp, lineHeight = 19.sp, color = Ink)
                        SecondaryButton("위치 허용하기", Modifier.fillMaxWidth()) {
                            askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    }
                    active.frames.takeLast(3).reversed().forEach { f ->
                        Text(
                            "${f.no}번째 · ${STAMP.format(Date(f.time))} · ${if (f.lat != null) "위치 있음" else "위치 없음"}${if (f.note.isNotBlank()) " · ${f.note}" else ""}",
                            fontSize = 14.sp, lineHeight = 20.sp, color = Ink,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (active.frames.isNotEmpty()) Chip("마지막 컷 지우기", false) { store(active.copy(frames = active.frames.dropLast(1))) }
                        Chip("롤 마치기", false) { store(active.copy(finished = true)) }
                    }
                }
            }

            // 스캔에 기록 넣기
            target?.let { roll ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Soft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${roll.name}: 스캔에 기록 넣기", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("이 롤의 스캔 JPG를 모두 고르면, 파일 이름 순서대로 컷 기록과 짝지어요.", fontSize = 14.sp, lineHeight = 21.sp, color = Sub)
                    SecondaryButton(if (working) "읽는 중" else if (scans.isEmpty()) "스캔 파일 고르기" else "다시 고르기", Modifier.fillMaxWidth(), enabled = !working) {
                        pickScans.launch(arrayOf("image/jpeg"))
                    }
                    if (scans.isNotEmpty()) {
                        val pairs = scans.zip(assignFrames(scans.size, roll.frames, firstNo, reversed))
                        val matched = pairs.mapNotNull { (p, f) -> f?.let { p to it } }
                        Text("스캔 ${scans.size}장 · 기록 ${roll.frames.size}컷 · 짝지은 것 ${matched.size}장", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        pairs.take(1).forEach { (p, f) -> Text("첫 파일 ${p.name} → ${f?.let { "${it.no}번째 컷 (${STAMP.format(Date(it.time))})" } ?: "짝 없음"}", fontSize = 14.sp, lineHeight = 20.sp, color = Ink) }
                        pairs.takeLast(1).forEach { (p, f) -> Text("끝 파일 ${p.name} → ${f?.let { "${it.no}번째 컷 (${STAMP.format(Date(it.time))})" } ?: "짝 없음"}", fontSize = 14.sp, lineHeight = 20.sp, color = Ink) }
                        Text("첫 스캔이 ${firstNo}번째 컷이에요", Modifier.padding(top = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip("앞으로", false) { if (firstNo > 1) firstNo -= 1 }
                            Chip("뒤로", false) { firstNo += 1 }
                            Chip("거꾸로 스캔됨", reversed) { reversed = !reversed }
                        }
                        PrimaryButton(if (working) "넣는 중" else "${matched.size}장에 기록 넣기", Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !working && matched.isNotEmpty()) {
                            scope.launch {
                                working = true
                                val done = withContext(Dispatchers.IO) { matched.map { (p, f) -> writeFrame(ctx, p, roll, f) } }
                                working = false
                                val written = done.count { it == GeoResult.WRITTEN }
                                val copied = done.count { it == GeoResult.COPIED }
                                val failed = done.count { it == GeoResult.FAILED }
                                result = listOfNotNull(
                                    "${written}장에 기록을 넣었어요.".takeIf { written > 0 },
                                    "${copied}장은 원래 파일을 고칠 수 없어, 기록을 넣은 사본을 갤러리의 GudoCoach 폴더에 만들었어요.".takeIf { copied > 0 },
                                    "${failed}장은 넣지 못했어요.".takeIf { failed > 0 },
                                ).joinToString(" ")
                                scans = emptyList(); target = null
                            }
                        }
                    }
                    Chip("닫기", false) { target = null; scans = emptyList() }
                }
            }
            result?.let { Text(it, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = Ink) }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("롤 목록", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                if (rolls.isEmpty()) Text("아직 없어요.", fontSize = 14.sp, color = Sub)
                rolls.forEach { r ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Soft).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(r.name + if (!r.finished) " (찍는 중)" else "", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        Text(
                            listOfNotNull(
                                r.film.takeIf { it.isNotBlank() }, "${r.frames.size}컷",
                                r.frames.firstOrNull()?.let { STAMP.format(Date(it.time)) + "부터" },
                            ).joinToString(" · "),
                            fontSize = 14.sp, color = Sub,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (r.frames.isNotEmpty()) Chip("스캔에 넣기", false) { target = r; scans = emptyList(); result = null }
                            if (r.finished) Chip("이어 찍기", false) { if (active == null) store(r.copy(finished = false)) }
                            if (deleting == r.id) Chip("정말 지우기", true) {
                                deleting = null
                                scope.launch { withContext(Dispatchers.IO) { FilmStore.delete(ctx, r) }; reload() }
                            } else Chip("지우기", false) { deleting = r.id }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
