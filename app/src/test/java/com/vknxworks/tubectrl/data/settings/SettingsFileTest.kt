package com.vknxworks.tubectrl.data.settings

import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A damaged settings file is said, never taken for "no settings" and never written over. */
class SettingsFileTest {
    @get:Rule
    val folder = TemporaryFolder()
    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(folder.root, "settings.json")
    }

    private fun settings() = SettingsFile(
        file, AppSettings(), AppSettings.CAUTIOUS,
        { SettingsJson.decodeFromString(AppSettings.serializer(), it) },
        { SettingsJson.encodeToString(AppSettings.serializer(), it) },
    ).also { runBlocking { it.load() } }

    private fun asides() = folder.root.listFiles().orEmpty().filter { ".unreadable-" in it.name }

    @Test
    fun `no file is a first start`() {
        val s = settings()
        assertEquals(AppSettings(), s.settings.value)
        assertEquals(AppSettings(), s.saved.value)
        assertTrue(s.loaded.value)
        assertFalse(s.notice.value)
        assertFalse(file.exists())
    }

    @Test
    fun `a change is there at the next start`() {
        assertTrue(runBlocking { settings().change(keep = true) { it.copy(seekStepSeconds = 30) } })
        assertEquals(30, settings().settings.value.seekStepSeconds)
    }

    @Test
    fun `settings of earlier and later versions are read`() {
        file.writeText("""{"seek_step_seconds":30,"something_new":{"a":1}}""")
        assertEquals(30, settings().saved.value?.seekStepSeconds)
    }

    @Test
    fun `a damaged or empty file protects, is said and is never written over`() {
        for (damaged in listOf("", "{\"hide_screenshots\":tr", "[]", "\u0000\u0000\u0000", "{\"seek_step_seconds\":\"many\"}")) {
            file.writeText(damaged)
            val s = settings()
            assertTrue(damaged, s.loaded.value && s.unreadable.value && s.notice.value)
            assertNull(s.saved.value)
            val now = s.settings.value
            assertTrue(now.hideScreenshots && now.hideRecents && now.lockTimeout == LockTimeout.IMMEDIATELY)
            assertFalse(now.runInBackground || now.sbEnabled || now.rydEnabled || now.historyEnabled || now.searchHistory || now.accountFetch || now.ytHistorySync)
            s.dismissNotice()
            assertFalse(runBlocking { s.change(keep = true) { it.copy(seekStepSeconds = 30) } })
            assertTrue("said again when a change is refused", s.notice.value)
            assertEquals(now, s.settings.value)
            assertEquals(damaged, file.readText())
        }
    }

    @Test
    fun `try again finds the settings that are back`() {
        file.writeText("{")
        val s = settings()
        assertFalse(runBlocking { s.tryAgain() })
        assertTrue(s.unreadable.value)
        file.writeText("""{"seek_step_seconds":30}""")
        assertTrue(runBlocking { s.tryAgain() })
        assertEquals(30, s.saved.value?.seekStepSeconds)
        assertFalse(s.unreadable.value || s.notice.value)
    }

    @Test
    fun `a change after the settings came back starts from them`() {
        file.writeText("{")
        val s = settings()
        file.writeText("""{"seek_step_seconds":30}""")
        assertTrue(runBlocking { s.change(keep = false) { it.copy(captionSize = 150) } })
        assertEquals(AppSettings(seekStepSeconds = 30, captionSize = 150), settings().settings.value)
    }

    @Test
    fun `starting over keeps the damaged file`() {
        file.writeText("{")
        val s = settings()
        runBlocking { s.startOver() }
        assertEquals(AppSettings(), s.saved.value)
        assertFalse(s.unreadable.value || s.notice.value)
        assertEquals(listOf("{"), asides().map { it.readText() })
        assertTrue(runBlocking { s.change(keep = false) { it.copy(seekStepSeconds = 5) } })
        assertEquals(5, settings().settings.value.seekStepSeconds)
        assertEquals(1, asides().size)
    }

    @Test
    fun `starting over uses settings that are back after all`() {
        file.writeText("{")
        val s = settings()
        file.writeText("""{"seek_step_seconds":30}""")
        runBlocking { s.startOver() }
        assertEquals(30, s.saved.value?.seekStepSeconds)
        assertTrue(asides().isEmpty())
    }

    @Test
    fun `a file that can't be set aside changes nothing`() {
        file.writeText("{")
        val s = settings()
        assertTrue(folder.root.setWritable(false))
        try {
            runBlocking { s.startOver() }
            fail("said it worked")
        } catch (_: IOException) {
        } finally {
            folder.root.setWritable(true)
        }
        assertTrue(s.unreadable.value)
        assertEquals("{", file.readText())
    }

    @Test
    fun `what can't be saved is kept for this run only when that is asked`() {
        val s = settings()
        // A folder with something in it where the temporary file goes: writing fails, as on a full phone.
        File(file.path + ".tmp/x").mkdirs()
        assertFalse(runBlocking { s.change(keep = false) { it.copy(seekStepSeconds = 30) } })
        assertEquals(10, s.settings.value.seekStepSeconds)
        assertFalse(runBlocking { s.change(keep = true) { it.copy(seekStepSeconds = 30) } })
        assertEquals(30, s.settings.value.seekStepSeconds)
        assertFalse(s.notice.value)
    }
}
