package com.droiddeck.launcher.core

object GameEnvironmentPresets {
    const val MAX_BYTES = 100_000

    sealed interface Parsed {
        data class Ready(val name: String, val values: Map<String, String>, val skipped: Int) : Parsed
        data object Box64Only : Parsed
        data object Invalid : Parsed
    }

    fun parse(fileName: String, bytes: ByteArray): Parsed {
        if (bytes.size > MAX_BYTES) return Parsed.Invalid
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val lines = text.lines()
        if (lines.firstOrNull { it.isNotBlank() }?.trim() == "box64Preset") return Parsed.Box64Only
        val nameLine = lines.firstOrNull { it.trimStart().startsWith("Name:", ignoreCase = true) }
        val envLine = lines.firstOrNull { it.trimStart().startsWith("EnvVars:", ignoreCase = true) } ?: return Parsed.Invalid
        val tokens = tokenize(envLine.trimStart().substringAfter(':')) ?: return Parsed.Invalid
        val values = linkedMapOf<String, String>()
        var skipped = 0
        var box64 = false
        for (token in tokens) {
            val split = token.indexOf('=')
            if (split <= 0) {
                skipped++
                continue
            }
            val rawKey = token.substring(0, split)
            if (rawKey.startsWith("BOX64_") || rawKey.startsWith("BOX86_")) box64 = true
            val key = GameEnvironment.currentName(rawKey)
            val value = token.substring(split + 1)
            if (!GameEnvironment.validName(key) || !GameEnvironment.validValue(value) || !GameEnvironment.supported(key)) {
                skipped++
                continue
            }
            values[key] = value
        }
        if (values.isEmpty()) return if (box64) Parsed.Box64Only else Parsed.Invalid
        val fallback = fileName.substringAfterLast('/').substringBeforeLast('.')
            .removePrefix("fexcore_").removePrefix("box64_").removePrefix("Box64-")
            .filter { !it.isISOControl() }.trim()
        val named = nameLine?.trimStart()?.substringAfter(':')?.trim()?.takeIf { it.isNotEmpty() && it.none(Char::isISOControl) }
        val name = (named ?: fallback).take(48).ifEmpty { "Preset" }
        return Parsed.Ready(name, values, skipped)
    }

    fun export(name: String, values: Map<String, String?>): String {
        val clean = name.replace(Regex("[:,|\\\\/*?\"<>\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(48).ifEmpty { "Preset" }
        val env = values.entries
            .filter { (key, value) ->
                value != null && GameEnvironment.validName(key) && GameEnvironment.validValue(value) &&
                    GameEnvironment.supported(key) && value.none { it == '\n' || it == '\r' }
            }
            .map { it.key to it.value!! }
            .sortedBy { it.first }
            .joinToString(" ") { (key, value) -> "$key=${quote(value)}" }
        return "ID:CUSTOM-1\nName:$clean\nEnvVars:$env\n"
    }

    fun fileName(name: String): String {
        val stem = name.replace(Regex("[\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), "_").trim('_', '.').take(48).ifEmpty { "preset" }
        return "fexcore_$stem.wbp"
    }

    private fun quote(value: String): String =
        if (value.isNotEmpty() && value.none { it.isWhitespace() || it == '"' || it == '\'' || it == '\\' }) value
        else "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun tokenize(text: String): List<String>? {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var quote: Char? = null
        var started = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val q = quote
            when {
                q != null -> {
                    if (c == q) quote = null
                    else if (c == '\\' && q == '"' && i + 1 < text.length) {
                        i++
                        current.append(text[i])
                    } else current.append(c)
                    started = true
                }
                c == '"' || c == '\'' -> {
                    quote = c
                    started = true
                }
                c.isWhitespace() -> if (started) {
                    out += current.toString()
                    current.clear()
                    started = false
                }
                else -> {
                    current.append(c)
                    started = true
                }
            }
            i++
        }
        if (quote != null) return null
        if (started) out += current.toString()
        return out
    }
}