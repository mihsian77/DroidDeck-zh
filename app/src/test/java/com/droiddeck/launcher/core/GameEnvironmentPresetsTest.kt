package com.droiddeck.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEnvironmentPresetsTest {
    @Test fun winlatorPresetMapsSupportedVariablesAndSkipsUnsupported() {
        val text = """
            ID:CUSTOM-1
            Name:My FEX Preset
            EnvVars:FEX_TSOENABLED=1 "FEX_MULTIBLOCK=1" BOX64_DYNAREC_BIGBLOCK=2 BL_DEBUG=1 LOG=1 FEX_X87REDUCEDPRECISION="0"
        """.trimIndent()
        val parsed = GameEnvironmentPresets.parse("fexcore_My FEX Preset.wbp", text.toByteArray())
        val ready = parsed as GameEnvironmentPresets.Parsed.Ready
        assertEquals("My FEX Preset", ready.name)
        assertEquals(mapOf("FEX_TSOENABLED" to "1", "FEX_MULTIBLOCK" to "1", "DD_DEBUG" to "1", "FEX_X87REDUCEDPRECISION" to "0"), ready.values)
        assertEquals(2, ready.skipped)
    }

    @Test fun box64AndMiceWinePresetsAreReportedSeparately() {
        val box64 = "ID:CUSTOM-1\nName:Winlator Box64\nEnvVars:BOX64_DYNAREC_BIGBLOCK=2 BOX64_AVX=1\n"
        assertEquals(GameEnvironmentPresets.Parsed.Box64Only, GameEnvironmentPresets.parse("box64.wbp", box64.toByteArray()))
        val mice = "box64Preset\n[\"MiceWine\", \"2\", \"1\"]\n"
        assertEquals(GameEnvironmentPresets.Parsed.Box64Only, GameEnvironmentPresets.parse("MiceWine.mwp", mice.toByteArray()))
    }

    @Test fun invalidPresetsAreRejected() {
        assertEquals(GameEnvironmentPresets.Parsed.Invalid, GameEnvironmentPresets.parse("x.wbp", "ID:CUSTOM-1\nName:Missing\n".toByteArray()))
        assertEquals(GameEnvironmentPresets.Parsed.Invalid, GameEnvironmentPresets.parse("x.wbp", "Name:Broken\nEnvVars:\"FEX_TSOENABLED=1\n".toByteArray()))
        assertEquals(GameEnvironmentPresets.Parsed.Invalid, GameEnvironmentPresets.parse("x.wbp", ByteArray(GameEnvironmentPresets.MAX_BYTES + 1)))
        assertEquals(GameEnvironmentPresets.Parsed.Invalid, GameEnvironmentPresets.parse("x.mwp", "something else\n".toByteArray()))
    }

    @Test fun exportRoundTripsQuotedValuesAndFileName() {
        val values = linkedMapOf<String, String?>(
            "FEX_TSOENABLED" to "1",
            "DXVK_CONFIG" to "dxvk.maxFrameRate = 60; dxvk.numCompilerThreads = 2",
            "CUSTOM_QUOTE" to "a\"b\\c",
            "REMOVED" to null,
        )
        val text = GameEnvironmentPresets.export("My: Preset/Name", values)
        val ready = GameEnvironmentPresets.parse(GameEnvironmentPresets.fileName("My: Preset/Name"), text.toByteArray()) as GameEnvironmentPresets.Parsed.Ready
        assertEquals("My Preset Name", ready.name)
        assertEquals("1", ready.values["FEX_TSOENABLED"])
        assertEquals("dxvk.maxFrameRate = 60; dxvk.numCompilerThreads = 2", ready.values["DXVK_CONFIG"])
        assertEquals("a\"b\\c", ready.values["CUSTOM_QUOTE"])
        assertTrue("REMOVED" !in ready.values)
        assertEquals("fexcore_My_Preset_Name.wbp", GameEnvironmentPresets.fileName("My: Preset/Name"))
    }

    @Test fun importedValuesMergeIntoTheSelectedProfileWithoutTouchingOtherProfiles() {
        val config = GameEnvironment.Config(games = mapOf("42" to mapOf("EXISTING" to "keep", "FEX_TSOENABLED" to "0"), "43" to mapOf("OTHER" to "keep")))
        val ready = GameEnvironmentPresets.parse("p.wbp", "Name:P\nEnvVars:FEX_TSOENABLED=1 FEX_MULTIBLOCK=1\n".toByteArray()) as GameEnvironmentPresets.Parsed.Ready
        val next = config.withEntries("42", config.entries("42") + ready.values)
        assertEquals(mapOf("EXISTING" to "keep", "FEX_TSOENABLED" to "1", "FEX_MULTIBLOCK" to "1"), next.entries("42"))
        assertEquals(mapOf("OTHER" to "keep"), next.entries("43"))
    }
}