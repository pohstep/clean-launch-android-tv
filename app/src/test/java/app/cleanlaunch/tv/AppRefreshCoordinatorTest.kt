package app.cleanlaunch.tv

import app.cleanlaunch.tv.data.AppCatalog
import app.cleanlaunch.tv.data.AppRefreshCoordinator
import app.cleanlaunch.tv.data.AppUserPrefs
import app.cleanlaunch.tv.data.IndexFile
import app.cleanlaunch.tv.theme.MarkDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRefreshCoordinatorTest {
    private val marks = listOf(
        MarkDef("netflix", "Netflix", listOf("com.netflix.ninja")),
        MarkDef("disney", "Disney+", listOf("com.disney.disneyplus")),
        MarkDef("vlc", "VLC", listOf("org.videolan.vlc")),
        MarkDef("spotify", "Spotify", listOf("com.spotify.tv.android")),
    )

    private val baseSnapshot = AppCatalog.ScanSnapshot(
        listOf(
            AppCatalog.ScannedApp("com.netflix.ninja", "Netflix"),
            AppCatalog.ScannedApp("com.disney.disneyplus", "Disney+"),
            AppCatalog.ScannedApp("org.videolan.vlc", "VLC"),
            AppCatalog.ScannedApp("com.spotify.tv.android", "Spotify"),
            AppCatalog.ScannedApp("com.github.kr328.clash", "Clash"),
            AppCatalog.ScannedApp("com.hpplay.happyplay.aw", "乐播投屏"),
        ),
    )

    @Test
    fun outOfOrderRefreshCannotOverwriteNewerScanOrExportedIndex() {
        val coordinator = AppRefreshCoordinator()
        val prefs = AppUserPrefs(
            shelfSeeded = true,
            hidden = emptySet(),
            pins = listOf("netflix"),
            recent = emptyList(),
            names = emptyMap(),
            shelfOrder = emptyList(),
            lastAppId = "netflix",
        )

        val staleSnapshot = AppCatalog.ScanSnapshot(
            listOf(
                AppCatalog.ScannedApp("com.netflix.ninja", "Netflix"),
                AppCatalog.ScannedApp("org.videolan.vlc", "VLC"),
            ),
        )
        val newerSnapshot = baseSnapshot

        val gen1 = coordinator.beginRefresh()
        val gen2 = coordinator.beginRefresh()

        val appliedNewer = coordinator.applyScan(gen2, newerSnapshot, marks, prefs, debugFocus = null)
        assertNotNull(appliedNewer)
        assertEquals(6, appliedNewer!!.installed.size)
        assertTrue(appliedNewer.apps.any { it.id == "disney" })
        assertTrue(appliedNewer.apps.any { it.packageName == "com.github.kr328.clash" })
        assertTrue(appliedNewer.apps.any { it.packageName == "com.hpplay.happyplay.aw" })
        val newerIndexJson = IndexFile.encode(appliedNewer.indexRows)
        assertTrue(newerIndexJson.contains("com.disney.disneyplus"))

        val staleResult = coordinator.applyScan(gen1, staleSnapshot, marks, prefs, debugFocus = null)
        assertNull(staleResult)
    }

    @Test
    fun inFlightScanCompletingAfterMutationKeepsFreshScanAndUpdatedPrefs() {
        val coordinator = AppRefreshCoordinator()
        val initialPrefs = AppUserPrefs(
            shelfSeeded = true,
            hidden = emptySet(),
            pins = listOf("netflix", "disney"),
            recent = emptyList(),
            names = emptyMap(),
            shelfOrder = emptyList(),
            lastAppId = "netflix",
        )

        val seedGen = coordinator.beginRefresh()
        val seeded = coordinator.applyScan(seedGen, baseSnapshot, marks, initialPrefs, debugFocus = null)
        assertNotNull(seeded)

        val olderGen = coordinator.beginRefresh()
        val inFlightGen = coordinator.beginRefresh()

        val mutatedPrefs = AppUserPrefs(
            shelfSeeded = true,
            hidden = setOf("vlc"),
            pins = listOf("disney", "spotify", "netflix"),
            recent = emptyList(),
            names = mapOf("spotify" to "Music"),
            shelfOrder = listOf("pkg:com.hpplay.happyplay.aw", "pkg:com.github.kr328.clash"),
            lastAppId = "spotify",
        )

        val afterMutation = coordinator.recomputeFromLastScan(marks, mutatedPrefs, debugFocus = null)
        assertNotNull(afterMutation)
        assertFalse(afterMutation!!.apps.any { it.id == "vlc" })
        assertTrue(afterMutation.hidden.any { it.id == "vlc" })
        assertEquals(listOf("disney", "spotify", "netflix"), afterMutation.apps.filter { it.pinned }.map { it.id })
        assertEquals("Music", afterMutation.apps.first { it.id == "spotify" }.label)
        assertEquals("spotify", afterMutation.homeAppId)

        val nonPinnedIds = afterMutation.apps.filterNot { it.pinned }.map { it.id }
        assertTrue(nonPinnedIds.indexOf("pkg:com.hpplay.happyplay.aw") < nonPinnedIds.indexOf("pkg:com.github.kr328.clash"))

        val mutatedIndexJson = IndexFile.encode(afterMutation.indexRows)
        assertTrue(mutatedIndexJson.contains("\"name\":\"Music\""))
        assertTrue(mutatedIndexJson.contains("\"hidden\":true"))

        val freshSnapshot = AppCatalog.ScanSnapshot(
            baseSnapshot.apps.filterNot { it.packageName == "com.disney.disneyplus" } +
                AppCatalog.ScannedApp("com.baidu.netdisk.tv", "Baidu Netdisk"),
        )
        val inFlight = coordinator.applyScan(inFlightGen, freshSnapshot, marks, mutatedPrefs, debugFocus = null)
        assertNotNull(inFlight)
        assertTrue(inFlight!!.installed.any { it.packageName == "com.baidu.netdisk.tv" })
        assertTrue(inFlight.apps.any { it.packageName == "com.baidu.netdisk.tv" })
        assertFalse(inFlight.installed.any { it.packageName == "com.disney.disneyplus" })
        assertFalse(inFlight.apps.any { it.id == "vlc" })
        assertTrue(inFlight.hidden.any { it.id == "vlc" })
        assertEquals(listOf("spotify", "netflix"), inFlight.apps.filter { it.pinned }.map { it.id })
        assertEquals("Music", inFlight.apps.first { it.id == "spotify" }.label)
        assertEquals("spotify", inFlight.homeAppId)
        val freshPinned = inFlight.apps.filterNot { it.pinned }.map { it.id }
        assertTrue(freshPinned.indexOf("pkg:com.hpplay.happyplay.aw") < freshPinned.indexOf("pkg:com.github.kr328.clash"))
        val freshIndexJson = IndexFile.encode(inFlight.indexRows)
        assertTrue(freshIndexJson.contains("com.baidu.netdisk.tv"))
        assertTrue(freshIndexJson.contains("\"name\":\"Music\""))
        assertFalse(freshIndexJson.contains("com.disney.disneyplus"))

        val olderScan = coordinator.applyScan(olderGen, baseSnapshot, marks, initialPrefs, debugFocus = null)
        assertNull(olderScan)

        val afterOlder = coordinator.recomputeFromLastScan(marks, mutatedPrefs, debugFocus = null)
        assertNotNull(afterOlder)
        assertTrue(afterOlder!!.installed.any { it.packageName == "com.baidu.netdisk.tv" })
        assertFalse(afterOlder.installed.any { it.packageName == "com.disney.disneyplus" })
    }

    @Test
    fun pinSeedingAndHomeSelectionArePreserved() {
        val coordinator = AppRefreshCoordinator { packages, markList ->
            if ("com.netflix.ninja" in packages) listOf(AppCatalog.idFor("com.netflix.ninja", markList)) else emptyList()
        }
        val firstLaunchPrefs = AppUserPrefs(
            shelfSeeded = false,
            hidden = emptySet(),
            pins = emptyList(),
            recent = emptyList(),
            names = emptyMap(),
            shelfOrder = emptyList(),
            lastAppId = null,
        )

        val gen1 = coordinator.beginRefresh()
        val seeded = coordinator.applyScan(gen1, baseSnapshot, marks, firstLaunchPrefs, debugFocus = null)
        assertNotNull(seeded)
        assertTrue(seeded!!.markShelfSeeded)
        assertNotNull(seeded.seededPins)
        assertTrue(seeded.seededPins!!.isNotEmpty())
        assertTrue(seeded.apps.any { it.pinned })
        assertEquals(seeded.apps.first().id, seeded.homeAppId)

        val debugPrefs = firstLaunchPrefs.copy(
            shelfSeeded = true,
            pins = seeded.seededPins!!,
            lastAppId = "vlc",
        )
        val gen2 = coordinator.beginRefresh()
        val debugResult = coordinator.applyScan(gen2, baseSnapshot, marks, debugPrefs, debugFocus = "netflix")
        assertNotNull(debugResult)
        assertEquals("netflix", debugResult!!.homeAppId)
        assertNull(debugResult.seededPins)
        assertFalse(debugResult.markShelfSeeded)
    }
}
