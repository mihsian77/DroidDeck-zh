package com.droiddeck.launcher.input

import android.content.Context
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Committed text leaves in one piece through the text queue instead of being split into
 * key events. The evdev map cannot express CJK or accents, so anything non-ASCII has to
 * take the compositor/session text route; only ASCII printable keys may need key events.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KeyboardHostTextTest {
    private val keys = mutableListOf<KeyEvent>()
    private val texts = mutableListOf<String>()

    private fun host(): KeyboardHost {
        val context: Context = ApplicationProvider.getApplicationContext()
        return KeyboardHost(context, { event -> keys += event; true }, { text -> texts += text })
    }

    @Test
    fun cjkGoesToTheQueueInOnePiece() {
        val host = host()

        host.type("你好，世界")

        assertEquals(listOf("你好，世界"), texts)
        assertTrue("CJK must not be split into key events", keys.isEmpty())
    }

    @Test
    fun mixedTextAlsoGoesToTheQueue() {
        val host = host()

        host.type("abc中文def")

        assertEquals(listOf("abc中文def"), texts)
        assertTrue(keys.isEmpty())
    }

    @Test
    fun accentedLatinGoesToTheQueue() {
        val host = host()

        host.type("café")

        assertEquals(listOf("café"), texts)
        assertTrue(keys.isEmpty())
    }

    @Test
    fun severalCommitsKeepTheirOrder() {
        val host = host()

        host.type("第一段")
        host.type("第二段")

        assertEquals(listOf("第一段", "第二段"), texts)
    }
}
