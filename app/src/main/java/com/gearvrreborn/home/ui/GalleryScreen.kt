package com.gearvrreborn.home.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.data.GalleryItem
import com.gearvrreborn.home.data.GalleryLoader
import com.gearvrreborn.home.data.ImportStore
import com.gearvrreborn.home.data.Themes
import com.gearvrreborn.home.engine.Glyph
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.VRRenderer
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.cos
import kotlin.math.sin

/**
 * Curved wall of media tiles read from MediaStore. Images open in the VR
 * viewer; videos hand off to the system player (in-headset playback is not
 * part of Phase 1 and the UI says so).
 */
class GalleryScreen(
    host: MainActivity,
    renderer: VRRenderer,
    private val mode: Int
) : Screen(host, renderer) {

    private class Tile(val item: GalleryItem, val panel: Panel, var thumbLoaded: Boolean = false)

    private val loader = GalleryLoader(host.contentResolver)
    private val items = ArrayList<GalleryItem>()
    private val tiles = ArrayList<Tile>()
    private val thumbQueue = ConcurrentLinkedQueue<Tile>()

    private var page = 0
    private var pageCount = 1
    private var selected = 0
    private var header: Panel? = null
    private var status: Panel? = null
    private var backCard: Panel? = null
    private var importCard: Panel? = null

    private var importVersion = -1
    @Volatile private var pendingReload = false
    private var lastHoverPanel: Panel? = null

    @Volatile private var loading = false
    @Volatile private var loaded: List<GalleryItem>? = null
    @Volatile private var denied = false
    private var seenPermissionVersion = -1
    private var thumbTimer = 0f

    private val isVideoMode = mode == GalleryLoader.MODE_VIDEOS

    override fun onCreate() {
        title = if (isVideoMode) "Videos" else "Gallery"
        seenPermissionVersion = host.permissionVersion
        importVersion = ImportStore.version
        buildImportCard()
        if (!host.hasMediaPermission()) {
            host.onUi { host.requestMediaPermission() }
            denied = true
            buildEmptyState()
            return
        }
        startLoad()
        buildHeader()
        buildBackCard()
    }

    private fun startLoad() {
        if (loading) return
        loading = true
        val worker = Thread {
            val imported = runCatching { ImportStore.items(host) }.getOrDefault(emptyList())
                .filter { it.isVideo == isVideoMode }
            val result = imported + runCatching { loader.load(mode) }.getOrDefault(emptyList())
            loaded = result
            loading = false
        }
        worker.name = "gallery-load"
        worker.start()
    }

    private fun buildHeader() {
        val bitmap = UIPainter.textBlock(
            if (isVideoMode) "VIDEO LIBRARY" else "GALLERY",
            "Swipe left / right for the next page. Look at a tile, then tap or press ENTER to open it.",
            0xFFFFFFFF.toInt(), 1000
        )
        val panel = Panel(bitmap)
        panel.width = 1.5f
        panel.height = 1.5f * bitmap.height / bitmap.width
        panel.x = 0f
        panel.y = 1.06f
        panel.z = -2.9f
        panel.interactive = false
        panels.add(panel)
        header = panel
    }

    private fun buildImportCard() {
        val bitmap = UIPainter.pill("+ Import", 0xFF4FC3F7.toInt(), false)
        val panel = Panel(bitmap)
        panel.width = 0.46f
        panel.height = 0.46f * bitmap.height / bitmap.width
        panel.x = 1.62f
        panel.y = -0.86f
        panel.z = -2.6f
        panel.yaw = -0.5f
        panel.onSelect = { beginImport() }
        panels.add(panel)
        importCard = panel
    }

    private fun beginImport() {
        host.pickMedia(isVideoMode) { uris ->
            if (uris.isEmpty()) return@pickMedia
            Thread {
                val copied = runCatching { ImportStore.add(host, uris) }.getOrDefault(0)
                if (copied > 0) pendingReload = true
            }.apply { name = "media-import" }.start()
        }
    }

    private fun buildBackCard() {
        val bitmap = UIPainter.appCard("Back", 0xFF90A4AE.toInt(), Glyph.BACK, false)
        val panel = Panel(bitmap)
        panel.width = 0.42f
        panel.height = 0.42f * bitmap.height / bitmap.width
        panel.x = -1.62f
        panel.y = -0.86f
        panel.z = -2.6f
        panel.yaw = 0.5f
        panel.onSelect = { renderer.back() }
        panels.add(panel)
        backCard = panel
    }

    private fun buildEmptyState() {
        val message = if (denied) {
            "Media access is needed to show your images.\n\nUse SELECT to grant permission. " +
                "If the dialog was dismissed, select again to reopen it."
        } else {
            "Scanning your media library…"
        }
        val panel = addTextBlock(
            if (isVideoMode) "No videos yet" else "Media access",
            message,
            0xFFFFFFFF.toInt(),
            1.6f, 0f, 0f, -2.6f
        )
        status = panel
    }

    override fun update(dt: Float) {
        super.update(dt)

        if (host.permissionVersion != seenPermissionVersion) {
            seenPermissionVersion = host.permissionVersion
            if (host.hasMediaPermission()) {
                denied = false
                status?.let { panels.remove(it); it.release() }
                status = null
                if (header == null) buildHeader()
                if (backCard == null) buildBackCard()
                startLoad()
            }
        }

        if (pendingReload) {
            pendingReload = false
            importVersion = ImportStore.version
            items.clear()
            page = 0
            loaded = null
            if (!loading) startLoad()
        }
        if (importVersion != ImportStore.version) {
            importVersion = ImportStore.version
            pendingReload = true
        }

        val result = loaded
        if (result != null && items.isEmpty()) {
            loaded = null
            items.addAll(result)
            pageCount = ((items.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
            page = page.coerceIn(0, pageCount - 1)
            buildPage()
        }

        // Looking at a new tile moves the selection, but a parked gaze never fights
        // the arrow keys.
        val hover = hovered
        if (hover !== lastHoverPanel) {
            lastHoverPanel = hover
            val index = tiles.indexOfFirst { it.panel === hover }
            if (index >= 0) selected = index
        }

        // Highlight the keyboard-selected tile.
        val chosen = tiles.getOrNull(selected)
        val k = minOf(1f, dt * 10f)
        for (tile in tiles) {
            val p = tile.panel
            if (p === hovered) continue
            val target = if (tile === chosen) 1.12f else 1f
            p.tint[0] += (target - p.tint[0]) * k
            p.tint[1] += (target - p.tint[1]) * k
            p.tint[2] += (target - p.tint[2]) * k
            p.tint[3] = 1f
        }

        thumbTimer += dt
        if (thumbTimer > 0.04f) {
            thumbTimer = 0f
            val tile = thumbQueue.poll()
            if (tile != null && !tile.thumbLoaded) {
                tile.thumbLoaded = true
                val thumb = loader.thumbnail(tile.item, 384)
                if (thumb != null) {
                    val bitmap = UIPainter.tile(
                        thumb,
                        tile.item.name,
                        subtitleFor(tile.item),
                        if (isVideoMode) 0xFFFF8A65.toInt() else 0xFF4FC3F7.toInt(),
                        false
                    )
                    tile.panel.replaceBitmap(bitmap)
                }
            }
        }

        header?.let { h ->
            if (h.tag != "p$page$pageCount") {
                h.tag = "p$page$pageCount"
                val bitmap = UIPainter.textBlock(
                    if (isVideoMode) "VIDEO LIBRARY" else "GALLERY",
                    "Page ${page + 1} of $pageCount · ${items.size} items · swipe left or right",
                    0xFFFFFFFF.toInt(), 1000
                )
                h.replaceBitmap(bitmap)
                h.height = h.width * bitmap.height / bitmap.width
            }
        }
    }

    private fun subtitleFor(item: GalleryItem): String {
        return if (item.isVideo) {
            val seconds = item.durationMs / 1000
            String.format("%d:%02d", seconds / 60, seconds % 60)
        } else {
            if (item.width > 0) "${item.width}×${item.height}" else "Image"
        }
    }

    private fun buildPage() {
        for (tile in tiles) {
            panels.remove(tile.panel)
            tile.panel.release()
        }
        tiles.clear()
        thumbQueue.clear()

        val start = page * PAGE_SIZE
        val end = minOf(items.size, start + PAGE_SIZE)
        val rows = ((end - start) + COLUMNS - 1) / COLUMNS
        // Centre the block of tiles vertically, so a single row sits at eye level.
        val topRowY = (rows - 1) * ROW_STEP * 0.5f
        for (index in start until end) {
            val item = items[index]
            val slot = index - start
            val col = slot % COLUMNS
            val row = slot / COLUMNS
            val bitmap = UIPainter.tile(
                null, item.name, "loading…",
                if (isVideoMode) 0xFFFF8A65.toInt() else 0xFF4FC3F7.toInt(), false
            )
            val panel = Panel(bitmap)
            panel.width = TILE_SIZE
            panel.height = TILE_SIZE * bitmap.height / bitmap.width
            val angleDeg = (col - (COLUMNS - 1) / 2.0) * COLUMN_STEP
            val angle = Math.toRadians(angleDeg).toFloat()
            panel.x = sin(angle) * WALL_RADIUS
            panel.z = -cos(angle) * WALL_RADIUS
            panel.y = topRowY - row * ROW_STEP
            panel.yaw = -angle
            panel.onSelect = { onTileSelected(item) }
            panels.add(panel)
            val tile = Tile(item, panel)
            tiles.add(tile)
            thumbQueue.add(tile)
        }
        selected = selected.coerceIn(0, (tiles.size - 1).coerceAtLeast(0))
    }

    /** Moves the keyboard/touch selection, changing page at the edges. */
    private fun moveSelection(delta: Int) {
        if (tiles.isEmpty()) return
        val next = selected + delta
        if (next < 0) {
            if (page > 0) {
                page--
                selected = PAGE_SIZE - 1
                buildPage()
                selected = tiles.size - 1
            }
            return
        }
        if (next >= tiles.size) {
            if (page < pageCount - 1) {
                page++
                selected = 0
                buildPage()
            }
            return
        }
        selected = next
    }

    private fun onTileSelected(item: GalleryItem) {
        if (item.isVideo) {
            renderer.push(VideoScreen(host, renderer, item))
            return
        }
        renderer.push(ImageViewerScreen(host, renderer, item))
    }

    /** Tiles must be genuinely under the gaze; the shared tolerance would make
     *  the row above eye level always win over the key selection. */
    override fun hitTest(origin: FloatArray, dir: FloatArray): Panel? {
        for (i in panels.indices.reversed()) {
            val panel = panels[i]
            if (panel.hit(origin, dir)) return panel
        }
        return null
    }

    override fun onAction(action: VRAction): Boolean {
        when (action) {
            VRAction.BACK -> {
                renderer.back()
                return true
            }
            VRAction.LEFT -> {
                moveSelection(-1)
                return true
            }
            VRAction.RIGHT -> {
                moveSelection(1)
                return true
            }
            VRAction.UP -> {
                moveSelection(-COLUMNS)
                return true
            }
            VRAction.DOWN -> {
                moveSelection(COLUMNS)
                return true
            }
            VRAction.MENU -> {
                // Keyboard shortcut for the importer, so it is reachable without
                // pointing the head at the Import card.
                beginImport()
                return true
            }
            VRAction.SELECT -> {
                val target = tiles.getOrNull(selected)?.panel ?: hovered ?: backCard
                target?.onSelect?.invoke()
                return true
            }
            else -> return false
        }
    }

    companion object {
        private const val COLUMNS = 3
        private const val ROWS = 3
        private const val PAGE_SIZE = COLUMNS * ROWS
        private const val WALL_RADIUS = 3.0f
        private const val COLUMN_STEP = 17.0
        private const val TILE_SIZE = 0.44f
        private const val ROW_TOP = 0.50f
        private const val ROW_STEP = 0.58f
    }
}
