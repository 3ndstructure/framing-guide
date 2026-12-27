package com.gudocoach.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(vm: AppVm) {
    var cat by remember { mutableStateOf<Cat?>(null) }
    var detail by remember { mutableStateOf<Comp?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("구도 30가지") { vm.screen = Screen.CAMERA }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip("전체", cat == null) { cat = null } }
            items(Cat.entries) { c -> Chip(c.label, cat == c) { cat = c } }
        }
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(COMPS.filter { cat == null || it.cat == cat }, key = { it.id }) { g ->
                Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { detail = g }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(12.dp)).background(if (g.id == vm.compId) Accent else Pale)) {
                        GuideIcon(g, Modifier.fillMaxSize().padding(14.dp), color = if (g.id == vm.compId) Color.White else Accent)
                    }
                    Text(g.name, Modifier.padding(top = 6.dp, bottom = 2.dp), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = Ink)
                }
            }
        }
    }
    detail?.let { g ->
        ModalBottomSheet(onDismissRequest = { detail = null }, containerColor = Color.White) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(120.dp, 160.dp).clip(RoundedCornerShape(14.dp)).background(Pale)) {
                        GuideIcon(g, Modifier.fillMaxSize().padding(18.dp), stroke = 2.4.dp)
                    }
                    Column {
                        Text(g.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(
                            if (g.live) "${g.cat.label} · 위치를 자동으로 안내해요" else "${g.cat.label} · 안내선과 설명으로 도와요",
                            Modifier.padding(top = 4.dp, bottom = 12.dp), fontSize = 13.sp, color = Sub,
                        )
                        Text(g.out, fontSize = 15.sp, lineHeight = 22.sp, color = Ink)
                    }
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Soft).padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text("이렇게 찍어요", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(g.how, fontSize = 15.sp, lineHeight = 22.sp, color = Ink)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("닫기", Modifier.weight(1f)) { detail = null }
                    PrimaryButton("이 구도로 찍기", Modifier.weight(2f)) { vm.compId = g.id; detail = null; vm.screen = Screen.CAMERA }
                }
            }
        }
    }
}

@Composable
fun ReviewScreen(vm: AppVm) {
    val shot = vm.shot ?: return
    Column(Modifier.fillMaxSize()) {
        TopBar(if (shot.imported) "불러온 사진" else "방금 찍은 사진") { vm.screen = Screen.CAMERA }
        Box(Modifier.fillMaxWidth().weight(1f).background(Soft), contentAlignment = Alignment.Center) {
            CroppedPhoto(shot.preview, FULL, vm.matrix, Modifier.aspectRatio(shot.preview.width.toFloat() / shot.preview.height))
        }
        Spacer(Modifier.height(12.dp))
        MoodStrip(vm, shot.preview)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("강도", fontSize = 14.sp, color = Ink)
            Slider(
                vm.strength, { vm.pickStrength(it) }, Modifier.weight(1f).padding(horizontal = 12.dp),
                colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent),
            )
            Text("${(vm.strength * 100).toInt()}%", Modifier.width(44.dp), fontSize = 14.sp, textAlign = TextAlign.End, color = Ink)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(if (vm.saving) "저장 중" else vm.saveText, Modifier.weight(1f), enabled = !vm.saving && vm.saveText != "저장됨") { vm.save() }
            PrimaryButton("AI에게 피드백 받기", Modifier.weight(2f)) { vm.screen = Screen.INTENT }
        }
        Text(
            if (shot.imported) "색감을 입힌 사본을 갤러리의 GudoCoach 폴더에 저장해요. 원래 사진은 그대로 있고, 촬영 정보와 위치도 옮겨 적어요."
            else "갤러리의 GudoCoach 폴더에 저장돼요. 색감을 입히면 원본도 함께 남아요.\n" +
                if (shot.location != null) "찍은 곳과 촬영 정보가 사진에 함께 저장돼요." else "촬영 정보는 저장되고, 위치는 넣지 않아요.",
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), fontSize = 13.sp, color = Sub, textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntentScreen(vm: AppVm) {
    val shot = vm.shot ?: return
    Column(Modifier.fillMaxSize()) {
        TopBar("어떤 사진을 찍고 싶었나요?") { vm.screen = Screen.REVIEW }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CroppedPhoto(
                    shot.preview, FULL, vm.matrix,
                    Modifier.width(96.dp).aspectRatio(shot.preview.width.toFloat() / shot.preview.height).clip(RoundedCornerShape(12.dp)),
                )
                Text("의도를 알려주면 그 기준으로 사진을 봐요. 정답 구도인지보다 전하고 싶던 것이 전해지는지를 이야기해요.", fontSize = 15.sp, lineHeight = 23.sp, color = Ink)
            }
            Column {
                Text("무엇을 보여주고 싶었나요?", Modifier.padding(bottom = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SUBJECTS.forEach { s -> Chip(s, s == vm.subj) { vm.subj = s } }
                }
            }
            Column {
                Text("어떤 느낌이면 좋겠어요?", Modifier.padding(bottom = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FEELS.forEach { s -> Chip(s, s == vm.feel) { vm.feel = s } }
                }
            }
            OutlinedTextField(
                vm.memo, { vm.memo = it.take(300) }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
                label = { Text("더 하고 싶은 말 (선택)") }, placeholder = { Text("예: 창으로 들어온 빛이 예뻐서 찍었어요") },
                shape = RoundedCornerShape(14.dp),
            )
        }
        HorizontalDivider(color = Soft)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (vm.apiKey.isBlank()) {
                PrimaryButton("AI 연결 설정하러 가기", Modifier.fillMaxWidth()) { vm.screen = Screen.SETTINGS }
                Text("AI 피드백은 API 키를 한 번 넣어야 쓸 수 있어요.", Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Sub)
            } else {
                PrimaryButton("이 의도로 피드백 받기", Modifier.fillMaxWidth()) { vm.askFeedback() }
                Text("이 사진 한 장과 위 내용만 AI 서비스(Anthropic)로 보내요.", Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Sub)
            }
        }
    }
}

@Composable
fun FeedbackScreen(vm: AppVm) {
    val shot = vm.shot ?: return
    Column(Modifier.fillMaxSize()) {
        TopBar("AI 피드백") { vm.screen = Screen.INTENT }
        when (val state = vm.fb) {
            FbState.Idle, FbState.Loading -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Accent)
                Text("사진을 보고 있어요. 30초쯤 걸릴 수 있어요.", Modifier.padding(top = 16.dp), fontSize = 15.sp, color = Sub)
            }
            is FbState.Failed -> Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(state.message, fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center, color = Ink)
                Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("설정") { vm.screen = Screen.SETTINGS }
                    PrimaryButton("다시 시도") { vm.askFeedback() }
                }
            }
            is FbState.Done -> {
                val fb = state.fb
                val suggested = COMPS.firstOrNull { it.id == fb.suggestedCompositionId }
                val suggestedMood = MOODS.getOrNull(fb.suggestedMoodIndex)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Column {
                        Text("내 의도: ${vm.subj}, ${vm.feel}", fontSize = 14.sp, color = Sub)
                        Text(fb.headline, Modifier.padding(top = 4.dp), fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val ratio = shot.preview.width.toFloat() / shot.preview.height
                        Column(Modifier.weight(1f)) {
                            CroppedPhoto(shot.preview, FULL, vm.matrix, Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(12.dp)))
                            Text("지금 사진", Modifier.padding(top = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        }
                        Column(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(12.dp)).background(Pale)) {
                                val m = moodMatrix(suggestedMood ?: MOODS[vm.mood], vm.strength.coerceAtLeast(.6f))
                                if (suggested != null && suggested.live) CroppedPhoto(shot.preview, cropFor(suggested, shot.subject), m, Modifier.fillMaxSize())
                                else if (suggested != null) GuideIcon(suggested, Modifier.fillMaxSize().padding(24.dp), stroke = 2.4.dp)
                                else CroppedPhoto(shot.preview, FULL, m, Modifier.fillMaxSize())
                            }
                            Text(
                                listOfNotNull(suggested?.name, suggestedMood?.name).joinToString(" · ").ifEmpty { "제안" },
                                Modifier.padding(top = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Accent,
                            )
                        }
                    }
                    Column {
                        Text("잘된 점", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(fb.good, Modifier.padding(top = 4.dp), fontSize = 15.sp, lineHeight = 23.sp, color = Ink)
                    }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Pale).padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text("한 가지만 바꾼다면", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(fb.change, Modifier.padding(top = 4.dp), fontSize = 15.sp, lineHeight = 23.sp, color = Ink)
                    }
                    Column {
                        Text("다음에 찍을 때", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(fb.next, Modifier.padding(top = 4.dp), fontSize = 15.sp, lineHeight = 23.sp, color = Ink)
                    }
                    Text("오른쪽 그림은 지금 사진을 잘라 만든 어림이에요. AI의 의견은 참고용이에요.", fontSize = 13.sp, color = Sub)
                }
                HorizontalDivider(color = Soft)
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("의도가 달라요", Modifier.weight(1f)) { vm.screen = Screen.INTENT }
                    PrimaryButton("제안대로 다시 찍기", Modifier.weight(1.4f)) { vm.retakeWith(fb) }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppVm) {
    var key by remember { mutableStateOf(vm.apiKey) }
    var saved by remember { mutableStateOf(false) }
    val back = { vm.screen = if (vm.shot != null && vm.fb != FbState.Idle) Screen.INTENT else Screen.CAMERA }
    Column(Modifier.fillMaxSize()) {
        TopBar("설정", back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("AI 피드백 연결", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(
                "AI 피드백은 Anthropic의 Claude를 사용해요. platform.claude.com 에서 만든 API 키를 아래에 붙여 넣으면 돼요. " +
                    "구도 안내와 색감은 키 없이도 모두 쓸 수 있어요.",
                fontSize = 15.sp, lineHeight = 23.sp, color = Ink,
            )
            OutlinedTextField(
                key, { key = it; saved = false }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("API 키") }, placeholder = { Text("sk-ant-...") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                shape = RoundedCornerShape(14.dp),
            )
            PrimaryButton(if (saved) "저장됨" else "저장", Modifier.fillMaxWidth()) { vm.saveApiKey(key); saved = true }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Soft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("알아두세요", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("· 키는 이 폰 안에만 저장돼요.", fontSize = 14.sp, lineHeight = 21.sp, color = Ink)
                Text("· 피드백을 받을 때마다 사진 한 장이 Anthropic으로 전송되고, 사용한 만큼 요금이 나와요.", fontSize = 14.sp, lineHeight = 21.sp, color = Ink)
                Text("· 다른 사람의 얼굴이 나온 사진은 보내기 전에 한 번 더 생각해 주세요.", fontSize = 14.sp, lineHeight = 21.sp, color = Ink)
            }
            Text("사진에 위치 저장", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("이 앱으로 찍은 사진에 찍은 곳을 함께 저장해요. 위치가 든 사진을 남에게 보내면 장소가 알려질 수 있어요.", fontSize = 15.sp, lineHeight = 23.sp, color = Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("저장하기", vm.saveLocation) { vm.pickSaveLocation(true) }
                Chip("저장하지 않기", !vm.saveLocation) { vm.pickSaveLocation(false) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
