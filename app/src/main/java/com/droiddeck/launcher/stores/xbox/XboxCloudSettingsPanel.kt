package com.droiddeck.launcher.stores.xbox

import com.droiddeck.launcher.R
import androidx.compose.ui.platform.LocalContext
import com.droiddeck.launcher.ui.glideBorder
import androidx.compose.foundation.shape.CircleShape
import com.droiddeck.launcher.ui.focusGlide
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun XboxCloudSettingsPanel(
    settings: XboxCloudSettings,
    regions: List<String>,
    live: Boolean,
    section: String? = null,
    restoreRow: Int? = null,
    onRowFocused: (Int) -> Unit = {},
    startedWith: XboxCloudSettings? = null,
    onChange: (XboxCloudSettings) -> Unit,
) {
    val focus = remember(section) { PanelFocus() }
    focus.next = 0
    focus.onFocused = onRowFocused
    CompositionLocalProvider(LocalPanelFocus provides focus) {
        PanelContent(settings, regions, live, section, startedWith, onChange)
    }
    LaunchedEffect(section) {
        if (restoreRow != null) runCatching { focus.requester(restoreRow.coerceIn(0, (focus.count - 1).coerceAtLeast(0))).requestFocus() }
    }
}

private class PanelFocus {
    var next = 0
    var count = 0
    var onFocused: (Int) -> Unit = {}
    private val requesters = mutableMapOf<Int, FocusRequester>()
    fun requester(index: Int) = requesters.getOrPut(index) { FocusRequester() }
    fun take(): Int = next++.also { count = maxOf(count, next) }
}

private val LocalPanelFocus = compositionLocalOf<PanelFocus?> { null }

@Composable
private fun PanelContent(
    settings: XboxCloudSettings,
    regions: List<String>,
    live: Boolean,
    section: String?,
    startedWith: XboxCloudSettings?,
    onChange: (XboxCloudSettings) -> Unit,
) {
    val ctx = LocalContext.current
    fun str(id: Int) = ctx.getString(id)
    fun pending(differs: (XboxCloudSettings) -> Boolean) = startedWith != null && differs(startedWith)

    if (section == null || section == "stream") Section(str(R.string.xbox_ui_stream),
        str(if (live) R.string.xbox_ui_next_stream else R.string.xbox_ui_when_stream_starts)) {
        if (XboxNativePlayerActivity.supported()) {
            Choice(str(R.string.xbox_ui_player_engine), listOf("web" to str(R.string.xbox_ui_web), "native" to str(R.string.xbox_ui_native_frame_gen)), settings.playerEngine,
                pending { it.playerEngine != settings.playerEngine }) { onChange(settings.copy(playerEngine = it)) }
            val lsfg = androidx.compose.runtime.remember { XboxNativeVideo.lsfgReady(ctx) }
            Choice(str(R.string.xbox_ui_frame_generation), XboxNativeVideo.modes(lsfg).map {
                it to if (it == XboxNativeVideo.FG_OFF) str(R.string.xbox_ui_off) else XboxNativeVideo.modeName(it)
            }, settings.frameGen) { onChange(settings.copy(frameGen = it)) }
            Text(str(R.string.xbox_ui_native_engine_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        }
        Choice(str(R.string.xbox_ui_resolution), listOf("720p" to str(R.string.xbox_ui_res_720p_phone), "1080p" to str(R.string.xbox_ui_res_best_pc), "1080p_hq" to str(R.string.xbox_ui_res_1080p_hq_tv)),
            settings.resolution, pending { it.resolution != settings.resolution }) { onChange(settings.copy(resolution = it)) }
        Choice(str(R.string.xbox_ui_server_region), listOf("" to str(R.string.xbox_ui_automatic)) + regions.map { it to it }, settings.region,
            pending { it.region != settings.region }) { onChange(settings.copy(region = it)) }
        Choice(str(R.string.xbox_ui_game_language), XboxCloudSettings.LANGUAGES, settings.language,
            pending { it.language != settings.language }) { onChange(settings.copy(language = it)) }
        Choice(str(R.string.xbox_ui_video_codec_quality), listOf("default" to str(R.string.xbox_ui_automatic), "high" to str(R.string.xbox_ui_high),
            "normal" to str(R.string.xbox_ui_normal), "low" to str(R.string.xbox_ui_low)), settings.codec,
            pending { it.codec != settings.codec }) { onChange(settings.copy(codec = it)) }
        Choice(str(R.string.xbox_ui_bitrate_limit), listOf(0 to str(R.string.xbox_ui_no_limit)) + listOf(5, 8, 10, 12, 15, 20, 25, 30, 40, 50).map { it to "$it Mb/s" }, settings.bitrateMbps,
            pending { it.bitrateMbps != settings.bitrateMbps }) { onChange(settings.copy(bitrateMbps = it)) }
        Toggle(str(R.string.xbox_ui_stop_quality_drops), str(R.string.xbox_ui_stop_quality_drops_note), settings.preventDrops) { onChange(settings.copy(preventDrops = it)) }
    }

    if (section == null || section == "picture") Section(str(R.string.xbox_ui_picture), str(R.string.xbox_ui_picture_note)) {
        Step(str(R.string.xbox_ui_brightness), "${settings.brightness}", { onChange(settings.copy(brightness = (settings.brightness - 5).coerceAtLeast(-50))) },
            { onChange(settings.copy(brightness = (settings.brightness + 5).coerceAtMost(50))) })
        Step(str(R.string.xbox_ui_contrast), "${settings.contrast}", { onChange(settings.copy(contrast = (settings.contrast - 10).coerceAtLeast(-100))) },
            { onChange(settings.copy(contrast = (settings.contrast + 10).coerceAtMost(100))) })
        Step(str(R.string.xbox_ui_gamma), String.format("%.1f", settings.gamma), { onChange(settings.copy(gamma = ((settings.gamma * 10).toInt() - 1).coerceAtLeast(5) / 10f)) },
            { onChange(settings.copy(gamma = ((settings.gamma * 10).toInt() + 1).coerceAtMost(30) / 10f)) })
        Step(str(R.string.xbox_ui_saturation), "${settings.saturation}%", { onChange(settings.copy(saturation = (settings.saturation - 10).coerceAtLeast(0))) },
            { onChange(settings.copy(saturation = (settings.saturation + 10).coerceAtMost(200))) })
        Step(str(R.string.xbox_ui_sharpen), if (settings.sharpen == 0) str(R.string.xbox_ui_off) else "${settings.sharpen}", { onChange(settings.copy(sharpen = (settings.sharpen - 1).coerceAtLeast(0))) },
            { onChange(settings.copy(sharpen = (settings.sharpen + 1).coerceAtMost(10))) })
        Choice(str(R.string.xbox_ui_sharpen_type), listOf("cas" to str(R.string.xbox_ui_contrast_adaptive), "usm" to str(R.string.xbox_ui_unsharp_mask)), settings.sharpenMode) { onChange(settings.copy(sharpenMode = it)) }
        Step(str(R.string.xbox_ui_deband), if (settings.deband == 0) str(R.string.xbox_ui_off) else "${settings.deband}", { onChange(settings.copy(deband = (settings.deband - 1).coerceAtLeast(0))) },
            { onChange(settings.copy(deband = (settings.deband + 1).coerceAtMost(8))) })
        Toggle("FXAA", str(R.string.xbox_ui_fxaa_note), settings.fxaa) { onChange(settings.copy(fxaa = it)) }
        Toggle("CRT", str(R.string.xbox_ui_crt_note), settings.crt) { onChange(settings.copy(crt = it)) }
        Toggle("NTSC", str(R.string.xbox_ui_ntsc_note), settings.ntsc) { onChange(settings.copy(ntsc = it)) }
        Toggle("Toon", str(R.string.xbox_ui_toon_note), settings.toon) { onChange(settings.copy(toon = it)) }
        Choice(str(R.string.xbox_ui_framerate_cap), listOf(0 to str(R.string.xbox_ui_off), 30 to "30 fps", 45 to "45 fps", 60 to "60 fps"), settings.maxFps) { onChange(settings.copy(maxFps = it)) }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onChange(settings.withoutEffects()) }, modifier = Modifier.focusGlide(CircleShape)) { Text(str(R.string.xbox_ui_reset_picture)) }
        }
        Text(str(R.string.xbox_ui_effects_note), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }

    if ((section == null && XboxNativePlayerActivity.supported()) || section == "framerate") Section(str(R.string.xbox_ui_framerate_native),
        str(R.string.xbox_ui_framerate_note)) {
        Choice(str(R.string.xbox_ui_target), listOf(0 to str(R.string.xbox_ui_screen_rate), 30 to "30 fps", 45 to "45 fps", 60 to "60 fps", 120 to "120 fps", 144 to "144 fps", 165 to "165 fps"),
            settings.fpsLimit) { onChange(settings.copy(fpsLimit = it, fpsCustomOn = false)) }
        Toggle(str(R.string.xbox_ui_custom_frame_rate), str(R.string.xbox_ui_custom_frame_rate_note), settings.fpsCustomOn) { onChange(settings.copy(fpsCustomOn = it)) }
        if (settings.fpsCustomOn) SliderRow(str(R.string.xbox_ui_custom), settings.fpsCustom, 10, 165) { onChange(settings.copy(fpsCustom = it)) }
    }

    if ((section == null && XboxNativePlayerActivity.supported()) || section == "latency") Section(str(R.string.xbox_ui_low_latency), null) {
        Toggle(str(R.string.xbox_ui_instant_input), str(R.string.xbox_ui_instant_input_note), settings.instantInput) {
            onChange(settings.copy(instantInput = it))
        }
        Toggle(str(R.string.xbox_ui_small_buffer), str(R.string.xbox_ui_small_buffer_note),
            settings.smallBuffer, pending { it.smallBuffer != settings.smallBuffer }) { onChange(settings.copy(smallBuffer = it)) }
        Toggle(str(R.string.xbox_ui_fast_decoder), str(R.string.xbox_ui_fast_decoder_note), settings.fastDecoder,
            pending { it.fastDecoder != settings.fastDecoder }) { onChange(settings.copy(fastDecoder = it)) }
        Toggle(str(R.string.xbox_ui_zero_copy), str(R.string.xbox_ui_zero_copy_note),
            settings.zeroCopy) { onChange(settings.copy(zeroCopy = it)) }
    }

    if (section == null || section == "overlay" || section == "overlay-native") Section(str(R.string.xbox_ui_overlay_sound), null) {
        Choice(str(R.string.xbox_ui_performance_overlay), listOf(0 to str(R.string.xbox_ui_off), 1 to str(R.string.xbox_ui_fps_only), 2 to str(R.string.xbox_ui_basic), 3 to str(R.string.xbox_ui_detailed), 4 to str(R.string.xbox_ui_full)), settings.statsLevel) {
            onChange(settings.copy(statsLevel = it))
        }
        Choice(str(R.string.xbox_ui_overlay_layout), listOf("horizontal" to str(R.string.xbox_ui_horizontal), "vertical" to str(R.string.xbox_ui_vertical)), settings.statsLayout) { onChange(settings.copy(statsLayout = it)) }
        Choice(str(R.string.xbox_ui_overlay_position), listOf("right" to str(R.string.xbox_ui_top_right), "left" to str(R.string.xbox_ui_top_left)), settings.statsCorner) { onChange(settings.copy(statsCorner = it)) }
        Text(str(R.string.xbox_ui_overlay_levels_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (section != "overlay-native") Step(str(R.string.xbox_ui_volume), "${settings.volume}%", { onChange(settings.copy(volume = (settings.volume - 25).coerceAtLeast(100))) },
            { onChange(settings.copy(volume = (settings.volume + 25).coerceAtMost(300))) })
        Step(str(R.string.xbox_ui_controller_rumble), if (settings.rumble == 0) str(R.string.xbox_ui_off) else "${settings.rumble}%", { onChange(settings.copy(rumble = (settings.rumble - 25).coerceAtLeast(0))) },
            { onChange(settings.copy(rumble = (settings.rumble + 25).coerceAtMost(100))) })
    }
}

@Composable
private fun Section(title: String, note: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
private fun SettingRow(
    onLeft: (() -> Unit)?,
    onRight: (() -> Unit)?,
    onSelect: (() -> Unit)?,
    content: @Composable RowScope.() -> Unit,
) {
    val panel = LocalPanelFocus.current
    val index = panel?.take() ?: -1
    var focused by remember { mutableStateOf(false) }
    val currentSelect by rememberUpdatedState(onSelect)
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp).clip(shape)
            .background(if (focused) cs.primary.copy(alpha = 0.16f) else Color.Transparent)
            .glideBorder(focused, shape, cs.primary, hotFillAlpha = 0f)
            .let { if (panel != null && index >= 0) it.focusRequester(panel.requester(index)) else it }
            .onFocusChanged { state -> focused = state.isFocused; if (state.isFocused && index >= 0) panel?.onFocused?.invoke(index) }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val action = when (event.key) {
                    Key.DirectionLeft -> onLeft
                    Key.DirectionRight -> onRight
                    Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.ButtonA -> onSelect
                    else -> null
                }
                if (action != null) { action(); true } else false
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { currentSelect?.invoke() } }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

private val noFocus = Modifier.focusProperties { canFocus = false }

@Composable
private fun Step(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    SettingRow(onLeft = onMinus, onRight = onPlus, onSelect = onPlus) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        OutlinedButton(onClick = onMinus, modifier = noFocus.size(40.dp), contentPadding = PaddingValues(0.dp)) { Text("−") }
        Text(value, Modifier.widthIn(min = 112.dp, max = 168.dp).padding(horizontal = 4.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        OutlinedButton(onClick = onPlus, modifier = noFocus.size(40.dp), contentPadding = PaddingValues(0.dp)) { Text("+") }
    }
}

@Composable
private fun SliderRow(label: String, value: Int, min: Int, max: Int, onValue: (Int) -> Unit) {
    SettingRow(onLeft = { onValue((value - 1).coerceAtLeast(min)) }, onRight = { onValue((value + 1).coerceAtMost(max)) }, onSelect = null) {
        Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        androidx.compose.material3.Slider(value = value.toFloat(), onValueChange = { onValue(it.toInt().coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(), modifier = noFocus.weight(1f))
        Text("$value fps", Modifier.width(72.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, needsRestart: Boolean = false, onSelect: (T) -> Unit) {
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    Step(label, options.getOrNull(index)?.second ?: "",
        { if (options.isNotEmpty()) onSelect(options[(index - 1 + options.size) % options.size].first) },
        { if (options.isNotEmpty()) onSelect(options[(index + 1) % options.size].first) })
    if (needsRestart) Text(LocalContext.current.getString(R.string.xbox_ui_takes_effect_restart), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(start = 8.dp, bottom = 4.dp))
}

@Composable
private fun Toggle(label: String, note: String, checked: Boolean, needsRestart: Boolean = false, onToggle: (Boolean) -> Unit) {
    SettingRow(onLeft = { onToggle(false) }, onRight = { onToggle(true) }, onSelect = { onToggle(!checked) }) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onToggle, modifier = noFocus)
    }
    if (needsRestart) Text(LocalContext.current.getString(R.string.xbox_ui_takes_effect_restart), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(start = 8.dp, bottom = 4.dp))
}

@Composable
internal fun XboxMenuEntry(title: String, note: String?, focus: FocusRequester? = null, onFocused: () -> Unit = {}, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    androidx.compose.material3.Surface(
        onClick = onClick, color = if (focused) cs.primary.copy(alpha = 0.2f) else cs.surfaceContainerHigh, shape = shape,
        border = null,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)
            .glideBorder(focused, shape, cs.primary, hotFillAlpha = 0f)
            .let { if (focus != null) it.focusRequester(focus) else it }
            .onFocusChanged { state -> focused = state.isFocused; if (state.isFocused) onFocused() }
            .onKeyEvent { event -> if (event.type == KeyEventType.KeyDown && event.key == Key.ButtonA) { onClick(); true } else false },
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
}
