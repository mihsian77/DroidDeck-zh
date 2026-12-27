package com.droiddeck.launcher.feedback

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackTest {
    private val device = FeedbackDeviceInfo(
        channel = "test",
        appVersion = "0.9.0-zh.24",
        appVersionCode = 47,
        deviceModel = "Xiaomi 23127PN0CC",
        androidVersion = "14",
        androidApi = 34,
        gpu = "Adreno 750",
        abis = "arm64-v8a",
        buildLabel = "main at 53fe903",
        sourceCommit = "53fe903d1012",
        systemBuild = "UKQ1.231003.002",
    )

    private fun draft(
        kind: FeedbackKind = FeedbackKind.BUG,
        title: String = "Session exits after launch",
        game: String = "Example Game",
        description: String = "The session exits right after launch with exit code 1.",
        contact: String = "user@example.com",
        includeDiagnostics: Boolean = false,
        requestId: String = "11111111-1111-1111-1111-111111111111",
    ) = FeedbackDraft(kind, title, game, description, contact, includeDiagnostics, requestId)

    @Test
    fun requestUsesFixedProjectAndKindMapping() {
        assertEquals("bug", FeedbackKind.BUG.wire)
        assertEquals("compat", FeedbackKind.COMPAT.wire)
        assertEquals("suggestion", FeedbackKind.SUGGESTION.wire)
        assertEquals("other", FeedbackKind.OTHER.wire)
        FeedbackKind.entries.forEach { kind ->
            val request = draft(kind = kind).toRequest(device)
            assertEquals("droiddeck-zh", request.project)
            assertEquals(kind.wire, request.kind)
            assertTrue(request.toJson().contains("\"project\":\"droiddeck-zh\""))
            assertTrue(request.toJson().contains("\"kind\":\"${kind.wire}\""))
        }
    }

    @Test
    fun titleIsSentRawWithoutServerPrefix() {
        val request = draft(title = "游戏闪退").toRequest(device)
        assertEquals("游戏闪退", request.title)
        assertFalse(request.title.startsWith("[Bug]"))
        assertFalse(request.title.startsWith("[兼容问题]"))
        assertFalse(request.title.startsWith("[功能建议]"))
        assertFalse(request.title.startsWith("[其他]"))
        assertTrue(request.toJson().contains("\"title\":\"游戏闪退\""))
    }

    @Test
    fun requestJsonContainsAllRelayFieldsAndEscapesText() {
        val request = draft(
            kind = FeedbackKind.COMPAT,
            title = "A \"quoted\" title\nline",
            game = "Game & App",
            description = "Line 1\nLine 2\t\\",
        ).toRequest(device)
        val json = request.toJson()
        assertTrue(json.startsWith("{"))
        assertTrue(json.endsWith("}"))
        assertTrue(json.contains("\"project\":\"droiddeck-zh\""))
        assertTrue(json.contains("\"kind\":\"compat\""))
        assertTrue(json.contains("\"title\":\"A \\\"quoted\\\" title\\nline\""))
        assertTrue(json.contains("\"body\":\""))
        assertTrue(json.contains("\"contact\":\"user@example.com\""))
        assertTrue(json.contains("\"app_version\":\"0.9.0-zh.24\""))
        assertTrue(json.contains("\"app_version_code\":47"))
        assertTrue(json.contains("\"android_api\":34"))
        assertTrue(json.contains("\"abis\":\"arm64-v8a\""))
        assertTrue(json.contains("\"request_id\":\"11111111-1111-1111-1111-111111111111\""))
        assertTrue(json.contains("\"website\":\"\""))
        assertTrue(json.contains("Line 1\\nLine 2\\t\\\\"))
    }

    @Test
    fun bodyCarriesDeviceAndChannelFields() {
        val body = draft(includeDiagnostics = false).buildBody(device)
        assertTrue(body.contains("渠道变体：test"))
        assertTrue(body.contains("应用版本：0.9.0-zh.24 (47)"))
        assertTrue(body.contains("设备型号：Xiaomi 23127PN0CC"))
        assertTrue(body.contains("Android 版本：14 (API 34)"))
        assertTrue(body.contains("GPU：Adreno 750"))
        assertTrue(body.contains("ABI：arm64-v8a"))
        assertTrue(body.contains("涉及游戏或应用：Example Game"))
        assertTrue(body.contains("问题描述：\nThe session exits right after launch with exit code 1."))
        assertFalse(body.contains("诊断摘要"))
        assertFalse(body.contains("main at 53fe903"))
    }

    @Test
    fun diagnosticsOnlyIncludedWhenOptedIn() {
        val body = draft(includeDiagnostics = true).buildBody(device)
        assertTrue(body.contains("诊断摘要："))
        assertTrue(body.contains("- 构建标签：main at 53fe903"))
        assertTrue(body.contains("- 源码提交：53fe903d1012"))
        assertTrue(body.contains("- 系统构建：UKQ1.231003.002"))
    }

    @Test
    fun channelVariantMatchesPackagingVariants() {
        assertEquals("antutu", feedbackChannelVariant("com.antutu.benchmark.full"))
        assertEquals("ludashi", feedbackChannelVariant("com.ludashi.benchmark"))
        assertEquals("pubg", feedbackChannelVariant("com.tencent.ig"))
        assertEquals("test", feedbackChannelVariant("com.droiddeck.launcher"))
        assertEquals("test", feedbackChannelVariant("unknown.package"))
    }

    @Test
    fun validationRejectsMissingAndOversizedFields() {
        assertEquals(FeedbackValidationError.TITLE_REQUIRED, draft(title = "  ").validation(device).error)
        assertEquals(FeedbackValidationError.TITLE_TOO_LONG, draft(title = "a".repeat(121)).validation(device).error)
        assertEquals(FeedbackValidationError.DESCRIPTION_REQUIRED, draft(description = " ").validation(device).error)
        assertEquals(FeedbackValidationError.DESCRIPTION_TOO_SHORT, draft(description = "1234").validation(device).error)
        assertEquals(FeedbackValidationError.CONTACT_TOO_LONG, draft(contact = "c".repeat(121)).validation(device).error)
        assertEquals(FeedbackValidationError.BODY_TOO_LONG, draft(description = "long ".repeat(1000)).validation(device).error)
        assertTrue(draft().validation(device).ok)
    }

    @Test
    fun clientMapsSuccessAndHttpFailuresWithoutRetry() {
        var calls = 0
        val successClient = FeedbackClient(transport = FeedbackTransport { url, _, timeout ->
            calls++
            assertEquals(FEEDBACK_RELAY_URL, url)
            assertEquals(15_000, timeout)
            FeedbackHttpResponse(200, "{\"ok\":true}")
        })
        assertEquals(FeedbackSubmitResult.Success, successClient.submit(draft().toRequest(device)))
        assertEquals(1, calls)

        mapOf(
            400 to "invalid_request",
            429 to "rate_limited",
            503 to "not_configured",
        ).forEach { (status, error) ->
            val client = FeedbackClient(transport = FeedbackTransport { _, _, _ ->
                FeedbackHttpResponse(status, "{\"ok\":false,\"error\":\"$error\"}")
            })
            assertEquals(FeedbackSubmitResult.HttpError(status, error), client.submit(draft().toRequest(device)))
        }

        val malformed = FeedbackClient(transport = FeedbackTransport { _, _, _ -> FeedbackHttpResponse(200, "{}") })
        assertEquals(FeedbackSubmitResult.HttpError(200, null), malformed.submit(draft().toRequest(device)))
    }

    @Test
    fun timeoutAndNetworkFailureKeepDraftAndRequestIdForManualRetry() {
        var calls = 0
        val timeoutClient = FeedbackClient(transport = FeedbackTransport { _, _, _ ->
            calls++
            throw SocketTimeoutException("timeout")
        })
        val original = draft()
        val timeoutResult = timeoutClient.submit(original.toRequest(device))
        assertEquals(FeedbackSubmitResult.Timeout, timeoutResult)
        assertEquals(1, calls)
        val kept = original.afterSubmit(timeoutResult)
        assertEquals(original, kept)
        assertEquals(original.requestId, kept.toRequest(device).requestId)

        val networkClient = FeedbackClient(transport = FeedbackTransport { _, _, _ -> throw UnknownHostException() })
        val networkResult = networkClient.submit(original.toRequest(device))
        assertEquals(FeedbackSubmitResult.NetworkError, networkResult)
        assertEquals(original, original.afterSubmit(networkResult))
    }

    @Test
    fun successStartsFreshFormWithNewRequestId() {
        val original = draft()
        val next = original.afterSubmit(FeedbackSubmitResult.Success)
        assertTrue(next.title.isEmpty())
        assertTrue(next.description.isEmpty())
        assertTrue(next.contact.isEmpty())
        assertNotEquals(original.requestId, next.requestId)
        assertTrue(next.requestId.matches(Regex("[A-Za-z0-9._-]{1,80}")))
    }

    @Test
    fun fallbackTextKeepsEverythingForCopyAndShare() {
        val fallback = draft().fallbackText(device, "Bug")
        assertTrue(fallback.contains("DroidDeck-zh 反馈"))
        assertTrue(fallback.contains("类型：Bug"))
        assertTrue(fallback.contains("标题：Session exits after launch"))
        assertTrue(fallback.contains("渠道变体：test"))
        assertTrue(fallback.contains("应用版本：0.9.0-zh.24 (47)"))
        assertTrue(fallback.contains("设备型号：Xiaomi 23127PN0CC"))
        assertTrue(fallback.contains("Android 版本：14 (API 34)"))
        assertTrue(fallback.contains("GPU：Adreno 750"))
        assertTrue(fallback.contains("ABI：arm64-v8a"))
        assertTrue(fallback.contains("涉及游戏或应用：Example Game"))
        assertTrue(fallback.contains("问题描述：\nThe session exits right after launch with exit code 1."))
        assertTrue(fallback.contains("联系方式（会随 Issue 公开）：user@example.com"))
    }
}