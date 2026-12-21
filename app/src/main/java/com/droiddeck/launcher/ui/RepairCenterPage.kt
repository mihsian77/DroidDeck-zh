package com.droiddeck.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droiddeck.launcher.R
import com.droiddeck.launcher.core.DeviceSupport
import com.droiddeck.launcher.core.PhantomProcessLimit
import com.droiddeck.launcher.core.PhantomProcessStatus
import com.droiddeck.launcher.storage.StorageState
import com.droiddeck.launcher.storage.StorageSummary
import com.droiddeck.launcher.ui.GlideAlertDialog as AlertDialog

@Composable
internal fun RepairCenterPanel(s: FrontEndState, a: FrontEndActions) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val colors = MaterialTheme.colorScheme
    val pal = LocalPalette.current
    val gpu = remember { com.droiddeck.launcher.gpu.GpuInfo.detect() }
    val gpuName = remember { DeviceSupport.gpuName(ctx) }
    val limitBlocks = PhantomProcessLimit.blocksSession(s.phantomProcessStatus)
    val runtimeOk = s.ready && !s.busy && !s.removalPending
    val gpuOk = gpu.support == com.droiddeck.launcher.gpu.GpuInfo.Support.TESTED || s.vkBridge
    val signedIn = s.offlineAccount != null
    val summary = StorageState.report?.let { StorageSummary.of(it) } ?: StorageState.saved
    val lowSpace = summary != null && summary.free < StorageState.LOW_SPACE_BYTES
    val checks = listOf(gpuOk, runtimeOk, !limitBlocks, !lowSpace, signedIn)
    val passing = checks.count { it }
    var confirmClean by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val report = StorageState.report
    val safe = summary?.safe ?: 0L
    val canClean = report != null && safe > 0 && !s.sessionRunning && !StorageState.busy
    val runtime = when {
        s.busy -> stringResource(R.string.common_working)
        s.removalPending -> stringResource(R.string.setup_retry_removal)
        !s.ready -> stringResource(R.string.setup_install)
        s.available != null && s.available != s.installed -> stringResource(R.string.common_update)
        else -> stringResource(R.string.setup_manage)
    }
    val recheck = {
        a.onRefreshPhantomStatus()
        StorageState.refresh(ctx, force = true)
    }

    LaunchedEffect(Unit) {
        a.onRefreshPhantomStatus()
        StorageState.refresh(ctx)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().clip(Shape14).background(colors.surface).border(1.dp, pal.line, Shape14).padding(14.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp).clip(CircleShape).background((if (passing == checks.size) pal.good else AttentionAmber).copy(alpha = 0.16f))) {
                Text("$passing/${checks.size}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.repair_center_title), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.onBackground)
                Text(
                    if (passing == checks.size) stringResource(R.string.repair_summary_ready)
                    else stringResource(R.string.repair_summary_attention, checks.size - passing, checks.size),
                    fontSize = 13.sp, color = if (passing == checks.size) colors.onSurfaceVariant else AttentionAmber,
                )
            }
            SecondaryButton(stringResource(R.string.repair_recheck), compact = true, enabled = !StorageState.scanning && !StorageState.busy) { recheck() }
        }

        SectionTitle(stringResource(R.string.repair_group_device), null)
        SettingsGroup(stringResource(R.string.repair_group_device)) {
            CheckRow(
                if (gpuOk) CheckState.OK else CheckState.WARN,
                stringResource(R.string.repair_device_gpu),
                when {
                    gpu.support == com.droiddeck.launcher.gpu.GpuInfo.Support.TESTED -> stringResource(R.string.setup_gpu_detail, gpu.displayName(ctx), gpuName)
                    s.vkBridge && !DeviceSupport.bridgeUsable() -> stringResource(R.string.setup_gpu_bridge_unusable, gpu.displayName(ctx))
                    s.vkBridge -> stringResource(R.string.setup_gpu_bridged)
                    else -> stringResource(R.string.setup_gpu_untested_detail, gpu.displayName(ctx), gpu.supportText(ctx).replaceFirstChar { it.lowercase() })
                },
            )
            CheckRow(
                when { s.busy -> CheckState.BUSY; !s.ready -> CheckState.WARN; else -> CheckState.OK },
                stringResource(R.string.setup_runtime),
                when {
                    s.busy -> null
                    s.removalPending -> stringResource(R.string.runtime_removal_incomplete)
                    !s.ready -> stringResource(R.string.setup_runtime_missing)
                    s.available != null && s.available != s.installed -> stringResource(R.string.setup_runtime_update, s.installed ?: stringResource(R.string.setup_installed))
                    else -> stringResource(R.string.setup_runtime_current, s.installed ?: stringResource(R.string.setup_installed))
                },
            ) {
                SecondaryButton(runtime, enabled = !s.busy && !s.runtimeActionsBlocked && !s.sessionRunning, compact = true, onClick = a.onRuntime)
            }
            CheckRow(
                if (limitBlocks) CheckState.WARN else CheckState.OK,
                stringResource(R.string.setup_limit),
                when (s.phantomProcessStatus) {
                    PhantomProcessStatus.ENABLED -> stringResource(R.string.setup_limit_on)
                    PhantomProcessStatus.UNSET -> stringResource(R.string.setup_limit_unset)
                    PhantomProcessStatus.UNREADABLE -> stringResource(R.string.setup_limit_unknown)
                    else -> PhantomProcessLimit.title(ctx, s.phantomProcessStatus)
                },
            ) {
                if (limitBlocks) PrimaryButton(stringResource(R.string.repair_action_limit), compact = true, onClick = a.onShowPhantomGate)
            }
            CheckRow(
                if (lowSpace) CheckState.WARN else CheckState.OK,
                stringResource(R.string.repair_device_storage),
                when {
                    summary == null -> stringResource(R.string.repair_storage_scanning)
                    else -> stringResource(
                        if (lowSpace) R.string.repair_storage_detail_low else R.string.repair_storage_detail,
                        StorageState.format(summary.free), StorageState.format(summary.total),
                    )
                },
            ) {
                SecondaryButton(stringResource(R.string.repair_action_storage), compact = true) { StorageState.requestOpen() }
            }
            CheckRow(
                if (signedIn) CheckState.OK else CheckState.WARN,
                stringResource(R.string.setup_account),
                s.offlineAccount?.let {
                    when {
                        it.isEmpty() -> stringResource(if (s.offlineManually) R.string.setup_signed_in_offline_unnamed else R.string.setup_signed_in_unnamed)
                        s.offlineManually -> stringResource(R.string.setup_signed_in_offline, it)
                        else -> stringResource(R.string.setup_signed_in, it)
                    }
                } ?: stringResource(R.string.setup_sign_in),
                divider = false,
            )
        }

        SectionTitle(stringResource(R.string.repair_group_storage), null)
        SettingsGroup(stringResource(R.string.repair_group_storage)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.repair_safe_to_clean, StorageState.format(safe)), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                Text(stringResource(R.string.repair_clean_note), fontSize = 13.sp, color = colors.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    PrimaryButton(
                        if (StorageState.cleaning) stringResource(R.string.repair_clean_running)
                        else stringResource(R.string.repair_clean_button, StorageState.format(safe)),
                        enabled = canClean, compact = true,
                    ) { confirmClean = true }
                    SecondaryButton(
                        if (StorageState.scanning) stringResource(R.string.storage_rescanning) else stringResource(R.string.repair_refresh),
                        enabled = !StorageState.scanning && !StorageState.busy, compact = true,
                    ) { StorageState.refresh(ctx, force = true) }
                }
                message?.let { Note(it) }
                if (s.sessionRunning) Note(stringResource(R.string.storage_session_running))
            }
        }
    }

    if (confirmClean && report != null) {
        AlertDialog(
            onDismissRequest = { if (!StorageState.cleaning) confirmClean = false },
            title = { Text(stringResource(R.string.repair_clean_title)) },
            text = { Text(stringResource(R.string.repair_clean_body, StorageState.format(StorageState.safeBytes(report)))) },
            confirmButton = {
                FocusText(stringResource(R.string.repair_clean_confirm), pal.signal) {
                    if (!StorageState.busy && !s.sessionRunning) {
                        StorageState.clean(ctx, StorageState.SAFE) { freed ->
                            confirmClean = false
                            message = if (freed != null) ctx.getString(R.string.repair_clean_result, StorageState.format(freed))
                            else ctx.getString(R.string.repair_clean_failed, StorageState.lastError ?: ctx.getString(R.string.storage_cleanup_busy))
                        }
                    }
                }
            },
            dismissButton = {
                FocusText(stringResource(R.string.common_cancel), colors.onBackground) { if (!StorageState.cleaning) confirmClean = false }
            },
        )
    }
}