package com.gudocoach.app

import android.content.Context
import android.location.Location
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.time.ZoneId

/** 색감을 입힌 사진으로 옮겨 적을 촬영 정보. */
private val COPY_TAGS = arrayOf(
    ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
    ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
    ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
    ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
    ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
    ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
    ExifInterface.TAG_APERTURE_VALUE, ExifInterface.TAG_SHUTTER_SPEED_VALUE, ExifInterface.TAG_BRIGHTNESS_VALUE,
    ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_EXPOSURE_PROGRAM, ExifInterface.TAG_EXPOSURE_MODE,
    ExifInterface.TAG_METERING_MODE, ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE,
    ExifInterface.TAG_LENS_MAKE, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_DIGITAL_ZOOM_RATIO,
    ExifInterface.TAG_SCENE_CAPTURE_TYPE,
)

object ExifTools {
    /**
     * 카메라 원본의 촬영 정보를 색감 입힌 사진에 옮기고, 위치와 메모를 더한다.
     * 색감 입힌 사진은 이미 바로 세워져 있으므로 방향은 "정상"으로 적는다.
     */
    fun copyInfo(from: File, to: File, location: Location?, note: String) {
        val src = ExifInterface(from)
        val dst = ExifInterface(to)
        COPY_TAGS.forEach { tag -> src.getAttribute(tag)?.let { dst.setAttribute(tag, it) } }
        dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        dst.setAttribute(ExifInterface.TAG_SOFTWARE, "GudoCoach")
        dst.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, note)
        if (location != null) dst.setGpsInfo(location)
        dst.saveAttributes()
    }

    fun addLocation(file: File, location: Location) {
        ExifInterface(file).apply { setGpsInfo(location); saveAttributes() }
    }
}

/** 위치를 넣을 사진 한 장에 대해 알아낸 것. */
class GeoPhoto(
    val uri: Uri,
    val name: String,
    /** 사진에 적힌 촬영 시각(카메라 시계 기준). 없으면 null. */
    val cameraTime: Long?,
    val hasGps: Boolean,
)

enum class GeoResult { WRITTEN, COPIED, FAILED }

object Geotagger {
    fun inspect(ctx: Context, uri: Uri, zone: ZoneId = ZoneId.systemDefault()): GeoPhoto {
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "photo.jpg"
        return runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use { input ->
                val exif = ExifInterface(input)
                val time = parseExifTime(
                    exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_DATETIME),
                    exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_OFFSET_TIME),
                    zone,
                )
                GeoPhoto(uri, name, time, exif.latLong != null)
            }
        }.getOrElse { GeoPhoto(uri, name, null, false) }
    }

    /** 카메라 시계가 폰보다 clockAheadSec초 빠르다고 보고, 그 사진을 찍은 때의 위치를 찾는다. */
    fun fixFor(photo: GeoPhoto, points: List<TrackPoint>, clockAheadSec: Int): Fix? =
        photo.cameraTime?.let { locate(points, it - clockAheadSec * 1000L) }

    /**
     * 사진 파일의 정보를 고친다. 원래 파일을 고칠 수 없으면 고친 사본을 GudoCoach 폴더에 만든다.
     */
    fun edit(ctx: Context, photo: GeoPhoto, change: (ExifInterface) -> Unit): GeoResult {
        val inPlace = runCatching {
            ctx.contentResolver.openFileDescriptor(photo.uri, "rw")!!.use { pfd ->
                ExifInterface(pfd.fileDescriptor).apply { change(this); saveAttributes() }
            }
        }.isSuccess
        if (inPlace) return GeoResult.WRITTEN
        val tmp = File(ctx.cacheDir, "exif_edit_tmp.jpg")
        return runCatching {
            ctx.contentResolver.openInputStream(photo.uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            ExifInterface(tmp).apply { change(this); saveAttributes() }
            PhotoStore.write(ctx, "${photo.name.substringBeforeLast('.')}_info.jpg", tmp)
            GeoResult.COPIED
        }.getOrDefault(GeoResult.FAILED).also { tmp.delete() }
    }

    /** 사진 파일에 위치를 적는다. */
    fun write(ctx: Context, photo: GeoPhoto, fix: Fix): GeoResult = edit(ctx, photo) { exif ->
        exif.setLatLong(fix.lat, fix.lon)
        fix.alt?.let { exif.setAltitude(it) }
    }
}
