package com.jarvis.assistant.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ZaraLogoProviderTest {

    @Test
    fun testCentralizedLogoResourcesAreDistinctAndValid() {
        val ids = listOf(
            ZaraLogoProvider.MASTER_LOGO_RES_ID,
            ZaraLogoProvider.LAUNCHER_ICON_RES_ID,
            ZaraLogoProvider.EMBLEM_LOGO_RES_ID,
            ZaraLogoProvider.SPLASH_ICON_RES_ID,
            ZaraLogoProvider.MONOCHROME_ICON_RES_ID,
            ZaraLogoProvider.NOTIFICATION_SMALL_ICON_RES_ID,
            ZaraLogoProvider.ISLAND_CONTROL_ICON_RES_ID
        )
        ids.forEach { id ->
            assertNotEquals("Resource ID must be non-zero", 0, id)
        }
        assertEquals("All centralized logo resource IDs must be unique", ids.size, ids.toSet().size)
    }

    @Test
    fun testOfficialBrandingResourcesAndReferencesPresent() {
        val srcMain = listOf(File("src/main"), File("app/src/main")).firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main directory from ${System.getProperty("user.dir")}")

        val requiredFiles = listOf(
            "res/drawable-nodpi/zara_master_logo.png",
            "res/drawable-nodpi/zara_launcher_icon.png",
            "res/drawable-nodpi/zara_emblem_transparent.png",
            "res/drawable-nodpi/ic_zara_splash.png",
            "res/drawable/ic_zara_monochrome.xml",
            "res/drawable/ic_zara_notification.xml",
            "res/drawable/ic_origin_island_control.xml",
            "res/drawable/ic_island_stop.xml",
            "res/drawable/ic_island_play.xml",
            "res/drawable/ic_island_pause.xml",
            "res/drawable/ic_island_next.xml",
            "res/drawable/ic_island_prev.xml",
            "res/drawable/bg_zara_splash.xml",
            "res/values-v31/themes.xml"
        )
        requiredFiles.forEach { rel ->
            val file = File(srcMain, rel)
            assertTrue("Missing official logo resource: ${file.path}", file.isFile && file.length() > 0L)
        }

        val bgXml = File(srcMain, "res/values/ic_launcher_background.xml").readText()
        assertTrue("Adaptive background must preserve black #000000", bgXml.contains("#000000"))

        val manifest = File(srcMain, "AndroidManifest.xml").readText()
        assertTrue("MainActivity must launch with static splash theme", manifest.contains("Theme.Zara.Splash"))
        assertTrue("MainActivity must declare app shortcuts", manifest.contains("android.app.shortcuts"))

        val staleRefs = File(srcMain, "res").walkTopDown()
            .filter { it.isFile && it.extension == "xml" }
            .filter { it.readText().contains("ic_jarvis_logo") || it.readText().contains("ic_zara_logo") }
            .toList()
        assertTrue("Found stale square/legacy logo XML references: $staleRefs", staleRefs.isEmpty())
        assertFalse("Legacy ic_jarvis_logo.png must be removed", File(srcMain, "res/drawable/ic_jarvis_logo.png").exists())
        assertFalse("Old square ic_zara_logo.png must be removed", File(srcMain, "res/drawable-nodpi/ic_zara_logo.png").exists())
    }
}
