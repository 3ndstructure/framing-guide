package com.gudocoach.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { CAMERA, LIBRARY, REVIEW, INTENT, FEEDBACK, SETTINGS, TRACKS, FILM }

sealed interface FbState {
    data object Idle : FbState
    data object Loading : FbState
    data class Done(val fb: AiFeedback) : FbState
    data class Failed(val message: String) : FbState
}

/** 찍은 사진 한 장. bitmap은 저장용 전체 크기, preview는 화면에 보여줄 작은 사본, jpeg는 카메라가 준 원본 그대로. */
class Shot(
    val bitmap: Bitmap, val preview: Bitmap, val jpeg: ByteArray, val subject: Subject?, val compId: String, val scene: Scene,
    /** 찍은 곳. 위치 저장을 껐거나 위치를 모르면 null. */
    val location: android.location.Location? = null,
    val takenAt: Long = System.currentTimeMillis(),
    /** 갤러리에서 불러온 사진이면 그 사진의 주소와 이름. 이 앱으로 찍은 사진이면 null. */
    val source: android.net.Uri? = null,
    val sourceName: String = "",
) {
    val imported get() = source != null
}

val SUBJECTS = listOf("주인공", "빛", "공간의 분위기", "순간의 이야기", "색")
val FEELS = listOf("고요함", "따뜻함", "쓸쓸함", "생동감", "세련됨")

class AppVm(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("gudo", Context.MODE_PRIVATE)

    var screen by mutableStateOf(Screen.CAMERA)
    var scene by mutableStateOf(Scene.PORTRAIT)
    var compId by mutableStateOf("third")
    var mood by mutableIntStateOf(prefs.getInt("mood", 1))
    var strength by mutableFloatStateOf(prefs.getFloat("strength", .8f))
    var refPhoto by mutableStateOf<Bitmap?>(null)

    var shot by mutableStateOf<Shot?>(null)
    var saveText by mutableStateOf("저장")
    var saving by mutableStateOf(false)
    /** 촬영 화면에 잠깐 보여줄 알림 */
    var notice by mutableStateOf<String?>(null)
    var importing by mutableStateOf(false)

    var subj by mutableStateOf(SUBJECTS[1])
    var feel by mutableStateOf(FEELS[0])
    var memo by mutableStateOf("")
    var fb by mutableStateOf<FbState>(FbState.Idle)

    var apiKey by mutableStateOf(prefs.getString("apiKey", "") ?: "")
        private set

    /** 폰으로 찍은 사진에 위치를 넣을지 */
    var saveLocation by mutableStateOf(prefs.getBoolean("saveLocation", true))
        private set
    /** 위치 기록 간격: true면 10초, false면 1분 */
    var trackDense by mutableStateOf(prefs.getBoolean("trackDense", false))
        private set
    /** 카메라 시계가 폰보다 몇 초 빠른지 (느리면 음수) */
    var clockAheadSec by mutableIntStateOf(prefs.getInt("clockAheadSec", 0))
        private set
    val askedLocation get() = prefs.getBoolean("askedLocation", false)

    fun pickSaveLocation(on: Boolean) { saveLocation = on; saveText = "저장"; prefs.edit().putBoolean("saveLocation", on).apply() }
    fun pickTrackDense(on: Boolean) { trackDense = on; prefs.edit().putBoolean("trackDense", on).apply() }
    fun pickClockAhead(sec: Int) { clockAheadSec = sec; prefs.edit().putInt("clockAheadSec", sec).apply() }
    fun markAskedLocation() { prefs.edit().putBoolean("askedLocation", true).apply() }

    val matrix get() = moodMatrix(MOODS[mood], strength)

    fun pickScene(s: Scene) { scene = s; compId = s.suggest.first() }

    fun pickMood(i: Int) { mood = i; saveText = "저장"; prefs.edit().putInt("mood", i).apply() }

    fun pickStrength(v: Float) { strength = v; saveText = "저장"; prefs.edit().putFloat("strength", v).apply() }

    fun saveApiKey(key: String) { apiKey = key.trim(); prefs.edit().putString("apiKey", apiKey).apply() }

    fun onShot(s: Shot) { shot = s; saveText = "저장"; fb = FbState.Idle; screen = Screen.REVIEW }

    fun save() {
        val s = shot ?: return
        if (saving) return
        saving = true
        val m = matrix
        val withOriginal = !s.imported && mood != 0 && strength > 0f
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                val note = if (s.imported) "색감: ${MOODS[mood].name}" else "구도: ${comp(s.compId).name} / 색감: ${MOODS[mood].name}"
                runCatching { PhotoStore.save(getApplication(), s, m, withOriginal, note) }.isSuccess
            }
            saving = false
            saveText = if (ok) "저장됨" else "저장 실패"
        }
    }

    fun askFeedback() {
        val s = shot ?: return
        fb = FbState.Loading
        screen = Screen.FEEDBACK
        val m = matrix
        val guide = if (s.imported) "없음 (갤러리에서 불러온 사진)" else comp(s.compId).name
        val req = FeedbackRequest(if (s.imported) "알 수 없음" else s.scene.label, guide, MOODS[mood].name, subj, feel, memo.trim())
        viewModelScope.launch {
            fb = withContext(Dispatchers.IO) { requestFeedback(apiKey, PhotoStore.smallJpeg(s.bitmap, m), req) }
        }
    }

    /** 갤러리나 드라이브에서 고른 사진을 열어 색감을 입힐 수 있게 한다. RAW 파일도 폰이 읽을 수 있으면 열린다. */
    fun import(uri: android.net.Uri) {
        if (importing) return
        importing = true
        notice = "사진을 여는 중이에요"
        viewModelScope.launch {
            val shot = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = PhotoStore.import(getApplication(), uri)
                    val name = Geotagger.inspect(getApplication(), uri).name
                    Shot(bitmap, PhotoStore.preview(bitmap), ByteArray(0), null, compId, scene, source = uri, sourceName = name)
                }.getOrNull()
            }
            importing = false
            if (shot != null) { notice = null; onShot(shot) }
            else notice = "이 사진은 열 수 없어요. 폰이 읽지 못하는 형식일 수 있어요."
        }
    }

    /** AI가 제안한 구도와 색감을 켜고 카메라로 돌아간다. */
    fun retakeWith(fb: AiFeedback) {
        COMPS.firstOrNull { it.id == fb.suggestedCompositionId }?.let { compId = it.id }
        if (fb.suggestedMoodIndex in MOODS.indices) pickMood(fb.suggestedMoodIndex)
        screen = Screen.CAMERA
    }
}
