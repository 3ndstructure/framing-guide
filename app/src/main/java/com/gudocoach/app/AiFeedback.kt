package com.gudocoach.app

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.ImageBlockParam
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.TextBlockParam
import java.util.Base64
import kotlin.jvm.optionals.getOrNull

/** AI가 돌려주는 피드백. 필드 이름이 그대로 응답 형식이 된다. */
data class AiFeedback(
    val headline: String,
    val good: String,
    val change: String,
    val next: String,
    val suggestedCompositionId: String,
    val suggestedMoodIndex: Int,
)

data class FeedbackRequest(
    val scene: String,
    val composition: String,
    val mood: String,
    val subject: String,
    val feel: String,
    val memo: String,
)

private const val MODEL = "claude-opus-5-6"

private val SYSTEM = """
당신은 사진을 막 배우는 사람 곁에서 함께 사진을 봐주는 사진 선생님입니다.
이 사람은 스마트폰으로 사진을 찍은 직후이고, 자신이 무엇을 담고 싶었는지(의도)를 먼저 알려줍니다.
사진이 교과서적인 구도에 맞는지를 채점하지 말고, 그 의도가 사진에서 실제로 전해지는지를 기준으로 이야기하세요.
점수나 등급은 매기지 않습니다. 사진에 실제로 보이는 것(빛의 방향, 주인공의 위치, 배경, 여백, 색)을 근거로 구체적으로 말하세요.
보이지 않는 것을 지어내지 말고, 판단하기 어려운 부분은 그렇다고 말하세요.
사람의 외모는 평가하지 않습니다. 말투는 친근한 해요체, 전문 용어는 풀어서 씁니다.

응답 필드:
- headline: 의도가 얼마나 전해지는지 한 줄 (20자 안팎)
- good: 이 사진에서 잘된 점 한두 문장
- change: 다시 찍는다면 바꿀 것 딱 한 가지. 어디로 움직이거나 무엇을 빼면 되는지 행동으로.
- next: 다음에 비슷한 장면을 찍을 때 쓸 수 있는 요령 한 문장
- suggestedCompositionId: change에 가장 잘 맞는 구도의 id. 아래 목록의 id 중 하나.
- suggestedMoodIndex: 의도한 느낌에 가장 어울리는 색감 번호. 아래 목록의 번호 중 하나.

구도 목록 (id: 이름 - 찍는 법)
${COMPS.joinToString("\n") { "${it.id}: ${it.name} - ${it.how}" }}

색감 목록 (번호: 이름)
${MOODS.mapIndexed { i, m -> "$i: ${m.name}" }.joinToString("\n")}
""".trimIndent()

/** 사진 한 장과 의도를 보내 피드백을 받는다. 네트워크를 쓰므로 백그라운드에서 부른다. */
fun requestFeedback(apiKey: String, jpeg: ByteArray, req: FeedbackRequest, baseUrl: String? = null): FbState {
    if (apiKey.isBlank()) return FbState.Failed("AI 피드백을 받으려면 설정에서 API 키를 먼저 넣어주세요.")
    val text = buildString {
        appendLine("방금 찍은 사진이에요.")
        appendLine("장면: ${req.scene}")
        appendLine("찍을 때 켜 둔 구도 안내: ${req.composition}")
        appendLine("적용한 색감: ${req.mood}")
        appendLine("보여주고 싶었던 것: ${req.subject}")
        appendLine("원했던 느낌: ${req.feel}")
        if (req.memo.isNotEmpty()) appendLine("덧붙인 말: ${req.memo}")
    }
    val image = ImageBlockParam.builder()
        .source(
            Base64ImageSource.builder()
                .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                .data(Base64.getEncoder().encodeToString(jpeg))
                .build()
        )
        .build()
    val params = MessageCreateParams.builder()
        .model(MODEL)
        .maxTokens(16000L)
        .system(SYSTEM)
        .outputConfig(AiFeedback::class.java)
        .addUserMessageOfContentBlockParams(
            listOf(
                ContentBlockParam.ofImage(image),
                ContentBlockParam.ofText(TextBlockParam.builder().text(text).build()),
            )
        )
        .build()

    return try {
        // baseUrl은 테스트에서 가짜 서버를 쓸 때만 넣는다.
        val client = AnthropicOkHttpClient.builder().apiKey(apiKey).apply { if (baseUrl != null) baseUrl(baseUrl) }.build()
        try {
            val response = client.messages().create(params)
            when (response.stopReason().getOrNull()) {
                StopReason.END_TURN -> {
                    val fb = response.content().mapNotNull { it.text().getOrNull() }.lastOrNull()?.text()
                    if (fb != null) FbState.Done(fb) else FbState.Failed("AI가 답을 보내지 않았어요. 다시 시도해 주세요.")
                }
                StopReason.REFUSAL -> FbState.Failed("AI가 이 사진에는 피드백을 줄 수 없다고 했어요.")
                else -> FbState.Failed("AI의 답이 중간에 끊겼어요. 다시 시도해 주세요.")
            }
        } finally {
            client.close()
        }
    } catch (e: UnauthorizedException) {
        FbState.Failed("API 키가 맞지 않아요. 설정에서 다시 확인해 주세요.")
    } catch (e: PermissionDeniedException) {
        FbState.Failed("이 API 키로는 사용할 수 없어요. 키의 권한이나 결제 설정을 확인해 주세요.")
    } catch (e: RateLimitException) {
        FbState.Failed("요청이 잠시 몰렸어요. 조금 뒤에 다시 시도해 주세요.")
    } catch (e: AnthropicServiceException) {
        FbState.Failed("AI 서비스에서 오류가 났어요 (${e.statusCode()}). 잠시 뒤 다시 시도해 주세요.")
    } catch (e: AnthropicIoException) {
        FbState.Failed("인터넷 연결을 확인해 주세요.")
    } catch (e: Throwable) {
        // 응답 형식이 맞지 않거나 예상하지 못한 문제. 앱이 꺼지지 않게 모두 받는다.
        FbState.Failed("피드백을 받지 못했어요. 다시 시도해 주세요. (${e.javaClass.simpleName})")
    }
}
