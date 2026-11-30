package com.droiddeck.launcher.input

/**
 * 连续提交的文本先攒成一批，一批粘贴落下去再发下一批。
 *
 * 粘贴的做法是「改剪贴板 → 等一会儿 → 按粘贴键」。两批文本落在同一个等待窗口里时，
 * 后一批会盖掉前一批，按下去粘出来的是重复内容。这里保证同一时刻只有一批在路上，
 * 窗口内的新文本追加到下一批。
 *
 * 不持有 Handler，时序由调用方决定，所以能直接单测。
 */
class PasteCoalescer {
    private val buffer = StringBuilder()
    private var inFlight = false

    /** 收下文本。返回 true 表示现在就该发这一批；空文本直接丢弃。 */
    fun offer(text: String): Boolean {
        if (text.isEmpty()) return false
        buffer.append(text)
        if (inFlight) return false
        inFlight = true
        return true
    }

    /** 取出这一批要发布的文本，并清空缓冲。 */
    fun take(): String {
        val chunk = buffer.toString()
        buffer.setLength(0)
        return chunk
    }

    /** 这一批按完了。返回 true 表示还有攒下的文本，调用方应当接着发。 */
    fun finish(): Boolean {
        inFlight = false
        if (buffer.isEmpty()) return false
        inFlight = true
        return true
    }

    /** 这批没发出去（比如剪贴板写失败）：丢掉并解除占用，免得后面的输入全卡住。 */
    fun abort() {
        buffer.setLength(0)
        inFlight = false
    }

    fun busy(): Boolean = inFlight
}
