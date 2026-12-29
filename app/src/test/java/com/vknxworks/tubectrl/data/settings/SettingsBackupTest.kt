package com.vknxworks.tubectrl.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SettingsBackupTest {
    private fun err(text: String, cur: AppSettings): BackupFormatException? = try {
        SettingsBackups.read(text, cur)
        null
    } catch (e: BackupFormatException) {
        e
    }

    @Test
    fun roundTripAndRules() {
        val p = AppSettings(qualityWifi = 720, codec = "av1", lockTimeoutName = "MINUTE_1")
        val text = SettingsBackups.write(p, wallpaperColour = false, reduceTransparency = true, appVersion = "0.1.0", createdAt = "2026-12-13T10:00:00+01:00")
        val cur = AppSettings(lockTimeoutName = "HOUR_1")
        val after = SettingsBackups.read(text, cur)
        assertEquals(720, after.settings.qualityWifi)
        assertEquals("av1", after.settings.codec)
        // Sooner is allowed (1 minute instead of 1 hour)…
        assertEquals("MINUTE_1", after.settings.lockTimeoutName)
        assertEquals(false, after.wallpaperColour)
        assertEquals(true, after.reduceTransparency)
        // …later isn't.
        assertEquals("IMMEDIATELY", SettingsBackups.read(text, AppSettings()).settings.lockTimeoutName)
        val bad = SettingsBackups.read("""{"format":"tubectrl-settings","version":1,"settings":{"quality_wifi":777,"codec":"x","fallback_instance":"http://evil"}}""", cur).settings
        assertEquals(0, bad.qualityWifi)
        assertEquals("h264", bad.codec)
        assertTrue(bad.fallbackInstance.isEmpty())
        assertTrue(err("""{"format":"tubectrl-settings","version":2,"settings":{}}""", cur)!!.newer)
        assertFalse(err("{}", cur)!!.newer)
        assertFalse(err("""{"format":"docctrl-settings","version":1,"settings":{}}""", cur)!!.newer)
    }

    /** A settings file exactly as TubeCtrl for Linux writes it (backup.rs). */
    @Test
    fun readsLinuxFile() {
        val linux = """{
  "format": "tubectrl-settings", "version": 1, "appVersion": "1.0.3", "createdAt": "2026-12-15T10:00:00+01:00",
  "settings": {
    "run_in_background": true, "playback_diagnostics": false, "theme": "black", "wallpaper_colour": true, "reduce_transparency": false,
    "quality_wifi": 1440, "quality_mobile": 360, "codec": "any", "default_speed": 1.25, "background_play": true, "background_play_chosen": true,
    "audio_only": false, "autoplay_next": false, "resume": true, "seek_step_seconds": 15, "gestures": true, "captions": "auto", "caption_size": 125,
    "captions_auto": true, "hw_decoding": true, "player_client": "ios_producer", "fallback_instance": "",
    "sb_enabled": true, "sb_actions": {"intro": "auto", "sponsor": "manual"}, "sb_server": "", "sb_min_ms": 1000, "sb_notice": true,
    "sb_count_skips": true, "sb_markers": true, "ryd_enabled": false, "dearrow_titles": true, "dearrow_thumbnails": false,
    "show_shorts_in_feeds": false, "auto_scroll_shorts": true, "home_explore": true, "home_related": false, "history_enabled": true, "search_history": false
  }
}"""
        val r = SettingsBackups.read(linux, AppSettings())
        val s = r.settings
        assertEquals(1440, s.qualityWifi)
        assertEquals(1.25, s.defaultSpeed, 0.0)
        assertTrue(s.backgroundPlayOn)
        assertEquals("auto", s.sbAction("intro"))
        assertEquals("manual", s.sbAction("sponsor"))
        assertEquals("manual", s.sbAction("selfpromo"))
        assertEquals("black", s.theme)
        assertFalse(s.searchHistory)
        assertEquals(15, s.seekStepSeconds)
        assertTrue(s.autoScrollShorts)
        // And what Android writes, Linux reads: the same names and kinds.
        val back = SettingsBackups.write(s, true, false, "0.1.0", "x")
        for (k in listOf("\"quality_wifi\": 1440", "\"auto_scroll_shorts\": true", "\"default_speed\": 1.25", "\"sb_actions\": {", "\"wallpaper_colour\": true", "\"format\": \"tubectrl-settings\"")) {
            if (!back.contains(k)) fail("missing $k in $back")
        }
    }

    @Test
    fun privacyOnlyGetsStricter() {
        val file = SettingsBackups.write(AppSettings(historyEnabled = true, hideScreenshots = false), true, false, "0.1.0", "x")
        val cur = AppSettings(historyEnabled = false, hideScreenshots = true)
        val s = SettingsBackups.read(file, cur).settings
        assertFalse(s.historyEnabled)
        assertTrue(s.hideScreenshots)
    }
}
