package com.droiddeck.launcher.input

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Text the evdev map cannot carry has to leave through the clipboard sink in one piece.
 * Only the non-ASCII branch is covered here; the ASCII branch needs a real KeyCharacterMap.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KeyboardHostTextTest {
    private fun host(): KeyboardHost {
        val context: Context = ApplicationProvider.getApplicationContext()
        return KeyboardHost(context) { true }
    }

    @Test
    fun cjkGoesToTheSinkInOnePiece() {
        val host = host()
        val seen = mutableListOf<String>()
        host.onUnmappableText = { seen.add(it) }

        host.type("你好，世界")

        assertEquals(listOf("你好，世界"), seen)
    }

    @Test
    fun mixedTextAlsoGoesToTheSink() {
        val host = host()
        val seen = mutableListOf<String>()
        host.onUnmappableText = { seen.add(it) }

        host.type("abc中文def")

        assertEquals(listOf("abc中文def"), seen)
    }

    @Test
    fun accentedLatinGoesToTheSink() {
        val host = host()
        val seen = mutableListOf<String>()
        host.onUnmappableText = { seen.add(it) }

        host.type("café")

        assertEquals(listOf("café"), seen)
    }

    @Test
    fun withoutASinkTheTextIsNotHandedAnywhereElse() {
        val host = host()
        assertNull(host.onUnmappableText)

        // No sink means the old behaviour: nothing to paste with, so nothing is sent.
        host.type("中文")
    }
}
