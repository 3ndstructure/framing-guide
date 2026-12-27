package com.gudocoach.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PhotoStore {
    /** 카메라가 준 JPEG을 화면에 보이던 대로(자르기, 회전) 비트맵으로 만든다. */
    fun decode(jpeg: ByteArray, crop: Rect, rotationDegrees: Int): Bitmap {
        val full = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        val r = Rect(crop)
        if (!r.intersect(0, 0, full.width, full.height) || r.isEmpty) r.set(0, 0, full.width, full.height)
        val m = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val out = Bitmap.createBitmap(full, r.left, r.top, r.width(), r.height(), m, true)
        if (out !== full) full.recycle()
        return out
    }

    /** 화면에 보여줄 작은 사본. 큰 사진을 그대로 그리면 느리고 메모리를 많이 쓴다. */
    fun preview(src: Bitmap): Bitmap {
        val scale = 1440f / maxOf(src.width, src.height)
        return if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
    }

    fun filtered(src: Bitmap, matrix: FloatArray): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(matrix)) }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /** AI에게 보낼 작은 사진. 긴 변 1568px, 화면에서 보던 색감 그대로. */
    fun smallJpeg(src: Bitmap, matrix: FloatArray): ByteArray {
        val scale = 1568f / maxOf(src.width, src.height)
        val small = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
        val f = filtered(small, matrix)
        val bytes = ByteArrayOutputStream().also { f.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        f.recycle()
        if (small !== src) small.recycle()
        return bytes
    }

    /** 색감을 입힌 사진을 갤러리에 저장한다. withOriginal이면 카메라 원본도 함께 남긴다. */
    fun save(ctx: Context, shot: Shot, matrix: FloatArray, withOriginal: Boolean, note: String) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(shot.takenAt))
        val original = File(ctx.cacheDir, "save_original.jpg")
        val edited = File(ctx.cacheDir, "save_edited.jpg")
        try {
            // 불러온 사진은 원래 파일에서 촬영 정보를 읽어 온다.
            if (shot.source != null) ctx.contentResolver.openInputStream(shot.source)!!.use { input -> original.outputStream().use { input.copyTo(it) } }
            else original.writeBytes(shot.jpeg)
            val f = filtered(shot.bitmap, matrix)
            edited.outputStream().use { f.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            f.recycle()
            // 색감을 입히면서 사라진 촬영 정보(시각, 노출 등)를 되살리고 위치를 더한다.
            ExifTools.copyInfo(original, edited, shot.location, note)
            val name = if (shot.imported) "${shot.sourceName.substringBeforeLast('.')}_gudo_$stamp.jpg" else "GudoCoach_$stamp.jpg"
            write(ctx, name, edited)
            if (withOriginal) {
                shot.location?.let { ExifTools.addLocation(original, it) }
                write(ctx, "GudoCoach_${stamp}_original.jpg", original)
            }
        } finally {
            original.delete()
            edited.delete()
        }
    }

    fun write(ctx: Context, name: String, file: File) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/GudoCoach")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("저장할 수 없어요")
        try {
            cr.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            cr.delete(uri, null, null)
            throw e
        }
    }

    /**
     * 고른 사진을 색감을 입힐 수 있는 비트맵으로 읽는다. 방향은 바로 세워지고, 긴 변은 4096px까지로 줄인다.
     * 폰이 지원하는 RAW 형식(DNG 등)도 여기서 열린다. 읽을 수 없으면 예외를 던진다.
     */
    fun import(ctx: Context, uri: Uri): Bitmap {
        val decoded = android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
            val long = maxOf(info.size.width, info.size.height)
            if (long > 4096) {
                val s = 4096f / long
                decoder.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
            }
        }
        if (decoded.config == Bitmap.Config.ARGB_8888) return decoded
        return decoded.copy(Bitmap.Config.ARGB_8888, false).also { decoded.recycle() }
    }

    /** 참고 사진을 화면에 겹쳐 볼 크기로 읽는다. */
    fun loadSmall(ctx: Context, uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
        ctx.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.getOrNull()
}
