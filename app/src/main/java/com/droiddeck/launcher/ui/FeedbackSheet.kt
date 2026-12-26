package com.droiddeck.launcher.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droiddeck.launcher.BuildConfig
import com.droiddeck.launcher.R
import com.droiddeck.launcher.core.DeviceSupport
import com.droiddeck.launcher.feedback.FEEDBACK_REPO_ISSUES_URL
import com.droiddeck.launcher.feedback.FEEDBACK_UPSTREAM_ISSUES_URL
import com.droiddeck.launcher.feedback.FeedbackClient
import com.droiddeck.launcher.feedback.FeedbackDeviceInfo
import com.droiddeck.launcher.feedback.FeedbackDraft
import com.droiddeck.launcher.feedback.FeedbackKind
import com.droiddeck.launcher.feedback.FeedbackSubmitResult
import com.droiddeck.launcher.feedback.FeedbackValidationError
import com.droiddeck.launcher.feedback.feedbackChannelVariant
import com.droiddeck.launcher.gpu.GpuInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object FeedbackUi {
    var open by mutableStateOf(false)
    var returnTo: FocusRequester? = null
    var draft by mutableStateOf(FeedbackDraft())
    var result by mutableStateOf<FeedbackSubmitResult?>(null)
    var submitting by mutableStateOf(false)

    fun show() {
        if (result == FeedbackSubmitResult.Success) result = null
        open = true
    }

    fun update(transform: (FeedbackDraft) -> FeedbackDraft) {
        draft = transform(draft)
        if (result != FeedbackSubmitResult.Success) result = null
    }
}

@Composable
private fun rememberFeedbackDeviceInfo(): FeedbackDeviceInfo {
    val context = LocalContext.current
    var gpu by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        gpu = withContext(Dispatchers.IO) {
            runCatching { GpuInfo.detect().displayName(context) }
                .getOrElse { DeviceSupport.gpuName(context) }
        }
    }
    return remember(context, gpu) {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        FeedbackDeviceInfo(
            channel = feedbackChannelVariant(context.packageName),
            appVersion = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            deviceModel = listOf(manufacturer, model).filter { it.isNotEmpty() }.distinct().joinToString(" ").ifEmpty { "unknown" },
            androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "unknown" },
            androidApi = Build.VERSION.SDK_INT,
            gpu = gpu ?: DeviceSupport.gpuName(context),
            abis = Build.SUPPORTED_ABIS.orEmpty().joinToString(", ").ifEmpty { "unknown" },
            buildLabel = BuildConfig.BUILD_LABEL,
            sourceCommit = BuildConfig.SOURCE_COMMIT.take(12),
            systemBuild = Build.DISPLAY.orEmpty(),
        )
    }
}

@Composable
private fun validationMessage(error: FeedbackValidationError?): String? = when (error) {
    null -> null
    FeedbackValidationError.TITLE_REQUIRED -> stringResource(R.string.feedback_validation_title_required)
    FeedbackValidationError.TITLE_TOO_LONG -> stringResource(R.string.feedback_validation_title_too_long)
    FeedbackValidationError.DESCRIPTION_REQUIRED -> stringResource(R.string.feedback_validation_description_required)
    FeedbackValidationError.DESCRIPTION_TOO_SHORT -> stringResource(R.string.feedback_validation_description_too_short)
    FeedbackValidationError.CONTACT_TOO_LONG -> stringResource(R.string.feedback_validation_contact_too_long)
    FeedbackValidationError.BODY_TOO_LONG -> stringResource(R.string.feedback_validation_body_too_long)
}

@Composable
private fun resultMessage(result: FeedbackSubmitResult): String? = when (result) {
    FeedbackSubmitResult.Success -> stringResource(R.string.feedback_success)
    FeedbackSubmitResult.Timeout -> stringResource(R.string.feedback_error_timeout)
    FeedbackSubmitResult.NetworkError -> stringResource(R.string.feedback_error_network)
    is FeedbackSubmitResult.HttpError -> when (result.status) {
        400, 413 -> stringResource(R.string.feedback_error_invalid)
        429 -> stringResource(R.string.feedback_error_rate_limited)
        503 -> stringResource(R.string.feedback_error_unavailable)
        else -> stringResource(R.string.feedback_error_unknown, result.status)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeedbackSheet() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val info = rememberFeedbackDeviceInfo()
    val client = remember { FeedbackClient() }
    val draft = FeedbackUi.draft
    val result = FeedbackUi.result
    val validation = draft.validation(info)
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current

    val kindOptions = listOf(
        FeedbackKind.BUG to stringResource(R.string.feedback_type_bug),
        FeedbackKind.COMPAT to stringResource(R.string.feedback_type_compat),
        FeedbackKind.SUGGESTION to stringResource(R.string.feedback_type_suggestion),
        FeedbackKind.OTHER to stringResource(R.string.feedback_type_other),
    )
    val kindLabel = kindOptions.first { it.first == draft.kind }.second
    val fallback = draft.fallbackText(info, kindLabel)
    val feedbackTitle = stringResource(R.string.feedback_title)
    val hasContent = draft.title.isNotBlank() || draft.game.isNotBlank() || draft.description.isNotBlank() || draft.contact.isNotBlank()
    val showValidation = !validation.ok && hasContent
    val validationText = validationMessage(validation.error)
    val resultText = result?.let { resultMessage(it) }
    val statusColor = when (result) {
        FeedbackSubmitResult.Success -> pal.good
        null -> colors.onSurfaceVariant
        else -> colors.error
    }

    SideSheet(
        open = FeedbackUi.open,
        onClose = { if (!FeedbackUi.submitting) FeedbackUi.open = false },
        returnFocus = FeedbackUi.returnTo,
        tag = "feedback-sheet",
    ) {
        PageHeader(stringResource(R.string.feedback_title)) {
            Spacer(Modifier.weight(1f))
            SmallIconButton(Icons.Filled.Close, stringResource(R.string.common_close), tint = colors.onSurfaceVariant) {
                if (!FeedbackUi.submitting) FeedbackUi.open = false
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.feedback_intro), fontSize = 13.sp, color = colors.onSurfaceVariant)
            Text(stringResource(R.string.feedback_privacy), fontSize = 12.5.sp, color = colors.error)

            Text(stringResource(R.string.feedback_type), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                kindOptions.forEach { (kind, label) ->
                    TabChip(
                        label = label,
                        selected = draft.kind == kind,
                        modifier = Modifier.testTag("feedback-kind-${kind.wire}"),
                        onClick = { FeedbackUi.update { it.copy(kind = kind) } },
                    )
                }
            }

            AdbTextField(
                value = draft.title,
                onValueChange = { value -> FeedbackUi.update { it.copy(title = value.take(FeedbackDraft.MAX_TITLE)) } },
                label = stringResource(R.string.feedback_title_label),
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
                placeholder = stringResource(R.string.feedback_title_placeholder),
                modifier = Modifier.fillMaxWidth().testTag("feedback-title"),
            )
            AdbTextField(
                value = draft.game,
                onValueChange = { value -> FeedbackUi.update { it.copy(game = value.take(160)) } },
                label = stringResource(R.string.feedback_game_label),
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
                modifier = Modifier.fillMaxWidth().testTag("feedback-game"),
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = { value -> FeedbackUi.update { it.copy(description = value.take(FeedbackDraft.MAX_BODY)) } },
                label = { Text(stringResource(R.string.feedback_description_label)) },
                placeholder = { Text(stringResource(R.string.feedback_description_placeholder)) },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth().testTag("feedback-description"),
            )
            AdbTextField(
                value = draft.contact,
                onValueChange = { value -> FeedbackUi.update { it.copy(contact = value.take(FeedbackDraft.MAX_CONTACT)) } },
                label = stringResource(R.string.feedback_contact_label),
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
                modifier = Modifier.fillMaxWidth().testTag("feedback-contact"),
            )

            Column(
                modifier = Modifier.fillMaxWidth().clip(Shape12).background(colors.surface)
                    .border(1.dp, pal.line, Shape12).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.feedback_device_info), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                FeedbackInfoLine(stringResource(R.string.feedback_channel), info.channel)
                FeedbackInfoLine(stringResource(R.string.feedback_version), "${info.appVersion} (${info.appVersionCode})")
                FeedbackInfoLine(stringResource(R.string.feedback_device), info.deviceModel)
                FeedbackInfoLine(stringResource(R.string.feedback_android), "${info.androidVersion} (API ${info.androidApi})")
                FeedbackInfoLine(stringResource(R.string.feedback_gpu), info.gpu)
                FeedbackInfoLine(stringResource(R.string.feedback_abi), info.abis)
            }

            Row(
                modifier = Modifier.fillMaxWidth().clip(Shape12).background(colors.surface)
                    .border(1.dp, pal.line, Shape12).padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.feedback_diagnostics), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.feedback_diagnostics_hint), fontSize = 12.sp, color = colors.onSurfaceVariant)
                }
                ToggleSwitch(
                    checked = draft.includeDiagnostics,
                    enabled = !FeedbackUi.submitting,
                    label = stringResource(R.string.feedback_diagnostics),
                    modifier = Modifier.testTag("feedback-diagnostics"),
                ) { checked -> FeedbackUi.update { it.copy(includeDiagnostics = checked) } }
            }

            if (resultText != null) {
                Text(resultText, fontSize = 13.sp, color = statusColor, fontWeight = if (result == FeedbackSubmitResult.Success) FontWeight.SemiBold else FontWeight.Normal)
            }
            if (showValidation && validationText != null) {
                Text(validationText, fontSize = 12.5.sp, color = colors.error)
            }

            PrimaryButton(
                text = stringResource(if (FeedbackUi.submitting) R.string.feedback_submitting else R.string.feedback_submit),
                enabled = validation.ok && !FeedbackUi.submitting,
                large = true,
                fill = true,
                modifier = Modifier.fillMaxWidth().testTag("feedback-submit"),
            ) {
                if (FeedbackUi.submitting || !validation.ok) return@PrimaryButton
                val current = FeedbackUi.draft
                FeedbackUi.submitting = true
                FeedbackUi.result = null
                scope.launch {
                    val submitResult = try {
                        withContext(Dispatchers.IO) { client.submit(current.toRequest(info)) }
                    } finally {
                        FeedbackUi.submitting = false
                    }
                    FeedbackUi.draft = FeedbackUi.draft.afterSubmit(submitResult)
                    FeedbackUi.result = submitResult
                }
            }

            if (hasContent && result != FeedbackSubmitResult.Success) {
                Text(stringResource(R.string.feedback_fallback), fontSize = 12.5.sp, color = colors.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = stringResource(R.string.feedback_copy),
                        compact = true,
                        modifier = Modifier.testTag("feedback-copy"),
                    ) {
                        clipboard.setText(AnnotatedString(draft.fallbackText(info, kindLabel)))
                        Toast.makeText(context, R.string.feedback_copied, Toast.LENGTH_SHORT).show()
                    }
                    SecondaryButton(
                        text = stringResource(R.string.feedback_share),
                        compact = true,
                        modifier = Modifier.testTag("feedback-share"),
                    ) {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, draft.title.trim().ifBlank { feedbackTitle })
                            .putExtra(Intent.EXTRA_TEXT, draft.fallbackText(info, kindLabel))
                        context.startActivity(Intent.createChooser(send, context.getString(R.string.feedback_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    SecondaryButton(
                        text = stringResource(R.string.feedback_github_prefill),
                        compact = true,
                        modifier = Modifier.testTag("feedback-github-prefill"),
                    ) {
                        val url = Uri.parse(FEEDBACK_REPO_ISSUES_URL).buildUpon()
                            .appendQueryParameter("title", draft.title.trim().ifBlank { "DroidDeck-zh feedback" })
                            .appendQueryParameter("body", fallback)
                            .build().toString()
                        openUrl(context, url)
                    }
                    SecondaryButton(
                        text = stringResource(R.string.feedback_github_upstream),
                        compact = true,
                    ) {
                        openUrl(context, FEEDBACK_UPSTREAM_ISSUES_URL)
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedbackInfoLine(label: String, value: String) {
    Text("$label: $value", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}