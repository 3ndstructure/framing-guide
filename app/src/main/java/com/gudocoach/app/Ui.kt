package com.gudocoach.app

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun TopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = Ink) }
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick, modifier.heightIn(min = 52.dp), enabled = enabled, shape = RoundedCornerShape(26.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick, modifier.heightIn(min = 52.dp), enabled = enabled, shape = RoundedCornerShape(26.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Soft, contentColor = Ink),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(if (on) Accent else Soft)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (on) Color.White else Ink) }
}

@Composable
fun TextTab(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Ink else Sub) }
}

/** 구도의 안내선(가로 90, 세로 120 좌표)을 그릴 크기에 맞춘 경로로 바꾼다. */
fun guidePath(c: Comp, size: Size): Path {
    val p = PathParser().parsePathString(c.path).toPath()
    p.transform(Matrix().apply { scale(size.width / 90f, size.height / 120f) })
    return p
}

fun DrawScope.drawGuide(c: Comp, color: Color, widthPx: Float, mirrored: Boolean = false) {
    val path = guidePath(c, size)
    val stroke = Stroke(widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (mirrored) scale(-1f, 1f) { drawPath(path, color, style = stroke) } else drawPath(path, color, style = stroke)
}

/** 안내선만 그린 작은 그림. 자리를 옮겨야 하는 구도의 예시로 쓴다. */
@Composable
fun GuideIcon(c: Comp, modifier: Modifier = Modifier, color: Color = Accent, stroke: Dp = 2.dp) {
    Canvas(modifier) { drawGuide(c, color, stroke.toPx()) }
}

/** 사진의 일부(crop)를 잘라 색감을 입혀 보여준다. */
@Composable
fun CroppedPhoto(bitmap: Bitmap, crop: Crop, matrix: FloatArray, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val filter = remember(matrix.contentHashCode()) { ColorFilter.colorMatrix(ColorMatrix(matrix.copyOf())) }
    Canvas(modifier) {
        val side = crop.size
        val sw = (image.width * side).roundToInt().coerceAtLeast(1)
        val sh = (image.height * side).roundToInt().coerceAtLeast(1)
        val sx = (image.width * crop.left).roundToInt().coerceIn(0, image.width - sw)
        val sy = (image.height * crop.top).roundToInt().coerceIn(0, image.height - sh)
        drawImage(
            image, IntOffset(sx, sy), IntSize(sw, sh), IntOffset.Zero,
            IntSize(size.width.roundToInt(), size.height.roundToInt()),
            colorFilter = filter, filterQuality = FilterQuality.Medium,
        )
    }
}

val FULL = Crop(0f, 0f, 1f)

/** 색감 고르기 줄. 사진이 있으면 그 사진에 입힌 모습을 보여준다. */
@Composable
fun MoodStrip(vm: AppVm, photo: Bitmap?) {
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(MOODS.size) { i ->
            val on = i == vm.mood
            androidx.compose.foundation.layout.Column(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.RadioButton) { vm.pickMood(i) }.padding(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(66.dp, 76.dp).clip(RoundedCornerShape(10.dp)).background(Pale)
                        .then(if (on) Modifier.background(Accent).padding(3.dp).clip(RoundedCornerShape(8.dp)) else Modifier)
                ) {
                    if (photo != null) CroppedPhoto(photo, FULL, moodMatrix(MOODS[i], .8f), Modifier.fillMaxSize())
                    else Box(Modifier.fillMaxSize().background(Pale))
                }
                Text(
                    MOODS[i].name, Modifier.padding(top = 4.dp), fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = Ink,
                )
            }
        }
    }
}

fun Offset.inside(size: Size) = x in 0f..size.width && y in 0f..size.height
