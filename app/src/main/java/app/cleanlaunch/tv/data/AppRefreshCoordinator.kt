package app.cleanlaunch.tv.data

import app.cleanlaunch.tv.theme.MarkDef

data class AppUserPrefs(
    val shelfSeeded: Boolean,
    val hidden: Set<String>,
    val pins: List<String>,
    val recent: List<String>,
    val names: Map<String, String>,
    val shelfOrder: List<String>,
    val lastAppId: String?,
)

data class AppRefreshResult(
    val apps: List<HomeApp>,
    val hidden: List<HomeApp>,
    val installed: List<InstalledApp>,
    val homeAppId: String?,
    val seededPins: List<String>?,
    val markShelfSeeded: Boolean,
    val indexRows: List<IndexRow>,
)

class AppRefreshCoordinator(
    private val defaultSeeder: (Set<String>, List<MarkDef>) -> List<String> = { packages, marks ->
        Shelf.defaultPinIds(packages) { pkg -> AppCatalog.idFor(pkg, marks) }
    },
) {
    private var latestScanGeneration = 0L
    private var lastSnapshot: AppCatalog.ScanSnapshot? = null

    fun beginRefresh(): Long {
        latestScanGeneration += 1L
        return latestScanGeneration
    }

    fun applyScan(
        generation: Long,
        snapshot: AppCatalog.ScanSnapshot,
        marks: List<MarkDef>,
        prefs: AppUserPrefs,
        debugFocus: String?,
    ): AppRefreshResult? {
        if (generation != latestScanGeneration) return null
        lastSnapshot = snapshot
        return compute(snapshot, marks, prefs, debugFocus)
    }

    fun recomputeFromLastScan(
        marks: List<MarkDef>,
        prefs: AppUserPrefs,
        debugFocus: String?,
    ): AppRefreshResult? {
        val snapshot = lastSnapshot ?: return null
        return compute(snapshot, marks, prefs, debugFocus)
    }

    private fun compute(
        snapshot: AppCatalog.ScanSnapshot,
        marks: List<MarkDef>,
        prefs: AppUserPrefs,
        debugFocus: String?,
    ): AppRefreshResult {
        val installed = AppCatalog.installedApps(snapshot)
        var effectivePins = prefs.pins
        var seededPins: List<String>? = null
        var markShelfSeeded = false
        if (!prefs.shelfSeeded) {
            if (prefs.pins.isEmpty()) {
                val packages = installed.map { it.packageName }.toSet()
                val seeded = defaultSeeder(packages, marks)
                if (seeded.isNotEmpty()) {
                    effectivePins = seeded
                    seededPins = seeded
                }
            }
            markShelfSeeded = true
        }
        val apps = AppCatalog.assemble(
            snapshot = snapshot,
            marks = marks,
            hidden = prefs.hidden,
            pins = effectivePins,
            recent = prefs.recent,
            names = prefs.names,
            shelfOrder = prefs.shelfOrder,
        )
        val hiddenApps = AppCatalog.hiddenApps(snapshot, marks, prefs.hidden, prefs.names)
        val home = when {
            debugFocus == "netflix" && apps.any { it.id == "netflix" } -> "netflix"
            else -> prefs.lastAppId?.takeIf { id -> apps.any { it.id == id } } ?: apps.firstOrNull()?.id
        }
        val indexRows = IndexFile.rows(apps, hiddenApps)
        return AppRefreshResult(
            apps = apps,
            hidden = hiddenApps,
            installed = installed,
            homeAppId = home,
            seededPins = seededPins,
            markShelfSeeded = markShelfSeeded,
            indexRows = indexRows,
        )
    }
}
