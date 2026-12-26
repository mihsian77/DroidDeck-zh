package com.droiddeck.launcher.feedback

import java.util.UUID

const val FEEDBACK_PROJECT = "droiddeck-zh"
const val FEEDBACK_RELAY_URL = "https://mirrorhub-feedback.netlify.app/v1/feedback"
const val FEEDBACK_REPO_ISSUES_URL = "https://github.com/mihsian77/DroidDeck-zh/issues/new"
const val FEEDBACK_UPSTREAM_ISSUES_URL = "https://github.com/Droid-Deck/DroidDeck/issues"

enum class FeedbackKind(val wire: String) {
    BUG("bug"),
    COMPAT("compat"),
    SUGGESTION("suggestion"),
    OTHER("other"),
}

data class FeedbackDeviceInfo(
    val channel: String,
    val appVersion: String,
    val appVersionCode: Int,
    val deviceModel: String,
    val androidVersion: String,
    val androidApi: Int,
    val gpu: String,
    val abis: String,
    val buildLabel: String = "",
    val sourceCommit: String = "",
    val systemBuild: String = "",
)

enum class FeedbackValidationError {
    TITLE_REQUIRED,
    TITLE_TOO_LONG,
    DESCRIPTION_REQUIRED,
    DESCRIPTION_TOO_SHORT,
    CONTACT_TOO_LONG,
    BODY_TOO_LONG,
}

data class FeedbackValidation(val error: FeedbackValidationError? = null) {
    val ok: Boolean get() = error == null
}

data class FeedbackDraft(
    val kind: FeedbackKind = FeedbackKind.BUG,
    val title: String = "",
    val game: String = "",
    val description: String = "",
    val contact: String = "",
    val includeDiagnostics: Boolean = false,
    val requestId: String = UUID.randomUUID().toString(),
) {
    fun buildBody(info: FeedbackDeviceInfo): String = buildString {
        appendLine("渠道变体：${info.channel}")
        appendLine("应用版本：${info.appVersion} (${info.appVersionCode})")
        appendLine("设备型号：${info.deviceModel}")
        appendLine("Android 版本：${info.androidVersion} (API ${info.androidApi})")
        appendLine("GPU：${info.gpu}")
        appendLine("ABI：${info.abis}")
        appendLine("涉及游戏或应用：${game.trim().ifEmpty { "未填写" }}")
        if (includeDiagnostics) {
            appendLine("诊断摘要：")
            appendLine("- 构建标签：${info.buildLabel.ifBlank { "未知" }}")
            appendLine("- 源码提交：${info.sourceCommit.ifBlank { "未知" }}")
            appendLine("- 系统构建：${info.systemBuild.ifBlank { "未知" }}")
        }
        appendLine("问题描述：")
        append(description.trim())
    }

    fun validation(info: FeedbackDeviceInfo): FeedbackValidation {
        val trimmedTitle = title.trim()
        val trimmedDescription = description.trim()
        return when {
            trimmedTitle.isEmpty() -> FeedbackValidation(FeedbackValidationError.TITLE_REQUIRED)
            trimmedTitle.length > MAX_TITLE -> FeedbackValidation(FeedbackValidationError.TITLE_TOO_LONG)
            trimmedDescription.isEmpty() -> FeedbackValidation(FeedbackValidationError.DESCRIPTION_REQUIRED)
            trimmedDescription.length < MIN_DESCRIPTION -> FeedbackValidation(FeedbackValidationError.DESCRIPTION_TOO_SHORT)
            contact.trim().length > MAX_CONTACT -> FeedbackValidation(FeedbackValidationError.CONTACT_TOO_LONG)
            buildBody(info).length > MAX_BODY -> FeedbackValidation(FeedbackValidationError.BODY_TOO_LONG)
            else -> FeedbackValidation()
        }
    }

    fun toRequest(info: FeedbackDeviceInfo): FeedbackRequest = FeedbackRequest(
        kind = kind.wire,
        title = title.trim(),
        body = buildBody(info),
        contact = contact.trim(),
        appVersion = info.appVersion,
        appVersionCode = info.appVersionCode,
        androidApi = info.androidApi,
        abis = info.abis,
        requestId = requestId,
    )

    fun fallbackText(info: FeedbackDeviceInfo, kindLabel: String): String = buildString {
        appendLine("DroidDeck-zh 反馈")
        appendLine("类型：$kindLabel")
        appendLine("标题：${title.trim()}")
        appendLine()
        appendLine(buildBody(info))
        if (contact.trim().isNotEmpty()) {
            appendLine()
            appendLine("联系方式（会随 Issue 公开）：${contact.trim()}")
        }
    }

    /** Keep the draft and its request id after any failure; only a confirmed submit starts a fresh form. */
    fun afterSubmit(result: FeedbackSubmitResult): FeedbackDraft =
        if (result == FeedbackSubmitResult.Success) FeedbackDraft() else this

    companion object {
        const val MAX_TITLE = 120
        const val MAX_CONTACT = 120
        const val MIN_DESCRIPTION = 5
        const val MAX_BODY = 5000
    }
}

data class FeedbackRequest(
    val kind: String,
    val title: String,
    val body: String,
    val contact: String,
    val appVersion: String,
    val appVersionCode: Int,
    val androidApi: Int,
    val abis: String,
    val requestId: String,
    val project: String = FEEDBACK_PROJECT,
    val website: String = "",
) {
    fun toJson(): String = buildString {
        append('{')
        jsonField("project", project)
        append(',')
        jsonField("kind", kind)
        append(',')
        jsonField("title", title)
        append(',')
        jsonField("body", body)
        append(',')
        jsonField("contact", contact)
        append(',')
        jsonField("app_version", appVersion)
        append(',')
        append("\"app_version_code\":").append(appVersionCode).append(',')
        append("\"android_api\":").append(androidApi).append(',')
        jsonField("abis", abis)
        append(',')
        jsonField("request_id", requestId)
        append(',')
        jsonField("website", website)
        append('}')
    }

    private fun StringBuilder.jsonField(name: String, value: String) {
        append('"').append(name).append("\":")
        appendJsonString(value)
    }
}

/**
 * The signed variants rename the package after the APK is built, so the runtime package name is
 * the only reliable source for the channel the user actually installed. The default package is
 * the test/standard channel used by the shared relay contract.
 */
fun feedbackChannelVariant(packageName: String): String = when (packageName) {
    "com.antutu.benchmark.full" -> "antutu"
    "com.ludashi.benchmark" -> "ludashi"
    "com.tencent.ig" -> "pubg"
    else -> "test"
}

private fun StringBuilder.appendJsonString(value: String) {
    append('"')
    for (ch in value) {
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) {
                append("\\u").append(ch.code.toString(16).padStart(4, '0'))
            } else {
                append(ch)
            }
        }
    }
    append('"')
}