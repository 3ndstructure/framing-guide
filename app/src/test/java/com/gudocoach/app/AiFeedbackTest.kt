package com.gudocoach.app

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 가짜 서버를 띄워, 앱이 보내는 요청의 모양과 응답을 읽는 과정을 확인한다. */
class AiFeedbackTest {
    private val server = MockWebServer()
    private var status = 200
    private var reply = ""
    private var seenBody = ""
    private var seenKey: String? = null
    private val req = FeedbackRequest("인물", "삼분할", "필름 낮", "빛", "고요함", "창가 빛이 좋았어요")

    @Before fun start() = server.start()

    @After fun stop() = server.shutdown()

    private fun call(key: String = "sk-ant-api03-test"): FbState {
        val before = server.requestCount
        server.enqueue(MockResponse().setResponseCode(status).setHeader("content-type", "application/json").setBody(reply))
        val out = requestFeedback(key, byteArrayOf(1, 2, 3), req, server.url("/").toString())
        if (server.requestCount > before) server.takeRequest().let { seenBody = it.body.readUtf8(); seenKey = it.getHeader("Authorization") }
        return out
    }

    private fun message(stop: String, text: String) = """
        {"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-6","stop_reason":"$stop","stop_sequence":null,
         "content":[{"type":"text","text":${'"'}${text.replace("\"", "\\\"")}${'"'}}],
         "usage":{"input_tokens":10,"output_tokens":10}}
    """.trimIndent()

    @Test fun sendsImageIntentAndSchemaThenReadsFeedback() {
        reply = message("end_turn", """{"headline":"고요함이 잘 전해져요","good":"빛이 부드러워요","change":"조금 왼쪽으로","next":"여백을 남겨요","suggestedCompositionId":"neg","suggestedMoodIndex":4}""")
        val out = call()
        assertTrue(out.toString(), out is FbState.Done)
        val fb = (out as FbState.Done).fb
        assertEquals("neg", fb.suggestedCompositionId)
        assertEquals(4, fb.suggestedMoodIndex)
        assertEquals("고요함이 잘 전해져요", fb.headline)

        // 공식 라이브러리는 키를 Authorization 헤더로 보낸다.
        assertEquals("Bearer sk-ant-api03-test", seenKey)
        assertTrue(seenBody.contains("\"model\":\"claude-opus-5-6\""))
        assertTrue(seenBody.contains("\"type\":\"image\""))
        assertTrue(seenBody.contains("\"media_type\":\"image/jpeg\""))
        assertTrue(seenBody.contains("\"data\":\"AQID\""))
        assertTrue(seenBody.contains("json_schema"))
        assertTrue(seenBody.contains("suggestedCompositionId"))
        assertTrue(seenBody.contains("원했던 느낌: 고요함"))
        assertTrue(seenBody.contains("창가 빛이 좋았어요"))
    }

    @Test fun wrongKeyGivesKeyMessage() {
        status = 401
        reply = """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""
        val out = call()
        assertTrue(out.toString(), out is FbState.Failed && out.message.contains("API 키"))
    }

    @Test fun refusalAndCutOffAreReportedNotParsed() {
        reply = message("refusal", "")
        assertTrue((call() as FbState.Failed).message.contains("피드백을 줄 수 없다"))
        reply = message("max_tokens", "잘린 답")
        assertTrue((call() as FbState.Failed).message.contains("끊겼"))
    }

    @Test fun blankKeyNeverCallsServer() {
        val out = call("")
        assertTrue(out is FbState.Failed)
        assertEquals("", seenBody)
    }
}
