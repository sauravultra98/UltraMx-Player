package com.sauravultra.ultramx.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.UltraMxApp
import com.sauravultra.ultramx.data.DesignStyle
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.OtaReleaseInfo
import com.sauravultra.ultramx.data.SortOrder
import com.sauravultra.ultramx.data.VideoFolder
import com.sauravultra.ultramx.data.VideoItem
import com.sauravultra.ultramx.databinding.ActivityMainBinding
import com.sauravultra.ultramx.ota.OtaCheckResult
import com.sauravultra.ultramx.ota.OtaUpdateManager
import com.sauravultra.ultramx.player.PlayerActivity
import com.sauravultra.ultramx.player.PlayerHolder
import com.sauravultra.ultramx.theme.ColorPickerDialogHelper
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private enum class Tab { FOLDERS, VIDEOS, STREAMS }

    private lateinit var b: ActivityMainBinding
    private val prefs get() = UltraMxApp.instance.prefs

    private var currentTab = Tab.FOLDERS
    private var activeFolder: VideoFolder? = null
    private var allFolders: List<VideoFolder> = emptyList()
    private var allVideos: List<VideoItem> = emptyList()
    private var searchQuery: String = ""
    private var availableOtaRelease: OtaReleaseInfo? = null

    private lateinit var palette: ThemePalette
    private lateinit var folderAdapter: FolderAdapter
    private lateinit var videoAdapter: VideoAdapter
    private lateinit var streamAdapter: StreamAdapter

    private val mediaPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[mediaPermission] == true || hasMediaPermission()) {
            loadLibrary()
        } else {
            updateEmptyState(hasPermission = false)
        }
    }

    private val openDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            launchPlayerUri(uri, uri.lastPathSegment ?: "Local Video")
        }
    }

    private val deleteRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            loadLibrary()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        palette = ThemeEngine.resolvePalette(this, prefs)

        folderAdapter = FolderAdapter(prefs, palette) { folder ->
            activeFolder = folder
            renderCurrentView()
        }

        videoAdapter = VideoAdapter(
            prefs = prefs,
            palette = palette,
            isGrid = prefs.isGridView,
            scope = lifecycleScope,
            onVideoClick = { video, _ ->
                val list = currentDisplayedVideos()
                val idx = list.indexOfFirst { it.uriString == video.uriString }.coerceAtLeast(0)
                launchPlayer(list, idx)
            },
            onMoreClick = { video, anchor -> showVideoMenu(video, anchor) }
        )

        streamAdapter = StreamAdapter(
            palette = palette,
            onPlay = { entry -> launchPlayerUri(Uri.parse(entry.url), entry.title) },
            onDelete = { entry ->
                prefs.removeRecentStream(entry.url)
                streamAdapter.submit(prefs.getRecentStreams(), palette)
            }
        )

        b.streamsRecyclerView.layoutManager = LinearLayoutManager(this)
        b.streamsRecyclerView.adapter = streamAdapter
        b.recyclerView.setItemViewCacheSize(24)

        setupListeners()
        setupBackNavigation()
        applyTheme()

        if (hasMediaPermission()) {
            loadLibrary()
        } else {
            requestMediaPermissions()
        }

        if (prefs.autoCheckOta) {
            checkOtaSilently()
        }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        if (hasMediaPermission()) {
            loadLibrary()
        }
        updateFluidCloudBanner()
    }

    private fun setupListeners() {
        b.btnQuickTheme.setOnClickListener {
            prefs.designStyle = if (prefs.designStyle == DesignStyle.COLOROS_17_FLUID) {
                DesignStyle.MATERIAL_3
            } else {
                DesignStyle.COLOROS_17_FLUID
            }
            applyTheme()
            renderCurrentView()
        }

        b.btnQuickColor.setOnClickListener {
            ColorPickerDialogHelper.showThemeColorDialog(this, prefs) {
                applyTheme()
                renderCurrentView()
            }
        }

        b.btnSearchToggle.setOnClickListener {
            val showing = b.searchBarCard.visibility == View.VISIBLE
            b.searchBarCard.visibility = if (showing) View.GONE else View.VISIBLE
            if (showing) {
                searchQuery = ""
                b.etSearch.setText("")
                renderCurrentView()
            } else {
                b.etSearch.requestFocus()
            }
        }

        b.btnClearSearch.setOnClickListener {
            b.etSearch.setText("")
            searchQuery = ""
            renderCurrentView()
        }

        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                renderCurrentView()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        b.btnSort.setOnClickListener { anchor ->
            val popup = PopupMenu(this, anchor)
            SortOrder.entries.forEachIndexed { idx, order ->
                val item = popup.menu.add(0, idx, idx, order.label)
                if (prefs.sortOrder == order) item.isChecked = true
            }
            popup.menu.setGroupCheckable(0, true, true)
            popup.setOnMenuItemClickListener { menuItem ->
                prefs.sortOrder = SortOrder.entries[menuItem.itemId]
                loadLibrary()
                true
            }
            popup.show()
        }

        b.btnViewToggle.setOnClickListener {
            prefs.isGridView = !prefs.isGridView
            updateViewToggleIcon()
            renderCurrentView()
        }

        b.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        b.btnBackToFolders.setOnClickListener {
            activeFolder = null
            renderCurrentView()
        }

        b.swipeRefresh.setOnRefreshListener {
            if (hasMediaPermission()) loadLibrary() else {
                b.swipeRefresh.isRefreshing = false
                requestMediaPermissions()
            }
        }

        b.navFolders.setOnClickListener {
            currentTab = Tab.FOLDERS
            activeFolder = null
            renderCurrentView()
            updateNavSelection()
        }

        b.navVideos.setOnClickListener {
            currentTab = Tab.VIDEOS
            activeFolder = null
            renderCurrentView()
            updateNavSelection()
        }

        b.navStreams.setOnClickListener {
            currentTab = Tab.STREAMS
            renderCurrentView()
            updateNavSelection()
        }

        b.btnPlayStream.setOnClickListener {
            val url = b.etStreamUrl.text?.toString()?.trim().orEmpty()
            if (url.isBlank()) {
                Toast.makeText(this, "Enter a video or stream URL", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val title = b.etStreamTitle.text?.toString()?.trim().orEmpty().ifBlank { url }
            prefs.addRecentStream(title, url)
            streamAdapter.submit(prefs.getRecentStreams(), palette)
            launchPlayerUri(Uri.parse(url), title)
        }

        b.btnOpenFile.setOnClickListener {
            openDocumentLauncher.launch(arrayOf("video/*"))
        }

        b.btnEmptyPrimary.setOnClickListener {
            if (!hasMediaPermission()) requestMediaPermissions()
            else loadLibrary()
        }

        b.btnEmptySecondary.setOnClickListener {
            openDocumentLauncher.launch(arrayOf("video/*"))
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (b.searchBarCard.visibility == View.VISIBLE) {
                    b.searchBarCard.visibility = View.GONE
                    searchQuery = ""
                    b.etSearch.setText("")
                    renderCurrentView()
                } else if (currentTab == Tab.FOLDERS && activeFolder != null) {
                    activeFolder = null
                    renderCurrentView()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun hasMediaPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, mediaPermission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMediaPermissions() {
        val perms = mutableListOf(mediaPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun loadLibrary() {
        b.swipeRefresh.isRefreshing = true
        lifecycleScope.launch {
            val (folders, videos) = MediaScanner.scanLibrary(this@MainActivity, prefs.sortOrder)
            allFolders = folders
            allVideos = videos
            if (activeFolder != null) {
                activeFolder = folders.firstOrNull { it.bucketId == activeFolder?.bucketId }
            }
            b.swipeRefresh.isRefreshing = false
            renderCurrentView()
            updateFluidCloudBanner()
        }
    }

    private fun applyTheme() {
        palette = ThemeEngine.resolvePalette(this, prefs)
        ThemeEngine.applyRootBackground(b.rootContainer, palette)
        ThemeEngine.applyDualToneGlassHeader(b.dualToneHeaderCard, palette, prefs.dualToneHeaderEnabled)

        b.tvAppTitle.setTextColor(palette.textPrimary)
        b.tvDesignSubtitle.text = if (palette.isFluid) "ColorOS 17 Fluid Glass" else "Material 3 Expressive"
        b.tvDesignSubtitle.setTextColor(palette.textSecondary)

        b.btnQuickTheme.text = if (palette.isFluid) "ColorOS 17" else "Material 3"
        b.btnQuickTheme.setTextColor(palette.primary)
        ThemeEngine.applyPillSurface(
            b.btnQuickTheme,
            palette.primaryContainer,
            ColorUtils.setAlphaComponent(palette.primary, 100),
            cornerDp = 999f,
            rippleTint = palette.primary
        )
        ThemeEngine.attachSpringTouch(b.btnQuickTheme, palette.isFluid)

        b.btnQuickColor.setColorFilter(palette.primary)
        listOf(b.btnSearchToggle, b.btnSort, b.btnViewToggle, b.btnSettings, b.btnBackToFolders, b.btnClearSearch)
            .forEach { it.setColorFilter(palette.textPrimary) }

        ThemeEngine.applyPillSurface(b.otaBadgeDot, Color.parseColor("#EF4444"), Color.WHITE, 999f)

        ThemeEngine.applyCardSurface(b.searchBarCard, palette, cornerDp = 999f, elevated = true, clickableRipple = false)
        b.ivSearchIcon.setColorFilter(palette.textSecondary)
        b.etSearch.setTextColor(palette.textPrimary)
        b.etSearch.setHintTextColor(palette.textSecondary)

        b.tvFolderBreadcrumb.setTextColor(palette.textPrimary)
        b.tvFolderCount.setTextColor(palette.textSecondary)

        ThemeEngine.applyCardSurface(b.streamInputCard, palette, clickableRipple = false)
        b.tvStreamHeader.setTextColor(palette.textPrimary)
        b.tvStreamHint.setTextColor(palette.textSecondary)
        b.tvRecentStreamsLabel.setTextColor(palette.textPrimary)
        b.btnPlayStream.setBackgroundColor(palette.primary)
        listOf(b.etStreamTitle, b.etStreamUrl).forEach { et ->
            ThemeEngine.applyCardSurface(et, palette, cornerDp = 14f, elevated = true, clickableRipple = false)
            et.setTextColor(palette.textPrimary)
            et.setHintTextColor(palette.textSecondary)
        }

        ThemeEngine.applyCardSurface(b.emptyStateCard, palette, clickableRipple = false)
        b.ivEmptyIcon.setColorFilter(palette.primary)
        b.tvEmptyTitle.setTextColor(palette.textPrimary)
        b.tvEmptyBody.setTextColor(palette.textSecondary)
        b.btnEmptyPrimary.setBackgroundColor(palette.primary)

        // Adaptive Bottom Dock: ColorOS 17 Floating Glass Capsule vs Material 3 Full-Width Bar
        val d = resources.displayMetrics.density
        val lp = b.bottomNavContainer.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
        if (palette.isFluid) {
            lp.marginStart = (18 * d).toInt()
            lp.marginEnd = (18 * d).toInt()
            lp.bottomMargin = (14 * d).toInt()
            ThemeEngine.applyCardSurface(b.bottomNavContainer, palette, cornerDp = 999f, elevated = true, clickableRipple = false)
        } else {
            lp.marginStart = 0
            lp.marginEnd = 0
            lp.bottomMargin = 0
            b.bottomNavContainer.setBackgroundColor(palette.surfaceElevated)
            b.bottomNavContainer.elevation = 8f * d
        }
        b.bottomNavContainer.layoutParams = lp

        updateViewToggleIcon()
        updateNavSelection()
        updateFluidCloudBanner()
    }

    private fun updateViewToggleIcon() {
        b.btnViewToggle.setImageResource(if (prefs.isGridView) R.drawable.ic_list else R.drawable.ic_grid)
    }

    private fun updateNavSelection() {
        val tabs = listOf(
            Triple(Tab.FOLDERS, b.navFolders, Pair(b.ivNavFolders, b.tvNavFolders)),
            Triple(Tab.VIDEOS, b.navVideos, Pair(b.ivNavVideos, b.tvNavVideos)),
            Triple(Tab.STREAMS, b.navStreams, Pair(b.ivNavStreams, b.tvNavStreams))
        )
        tabs.forEach { (tab, container, icons) ->
            val selected = currentTab == tab
            val (iv, tv) = icons
            val color = if (selected) palette.primary else palette.textSecondary
            iv.setColorFilter(color)
            tv.setTextColor(color)
            if (selected) {
                ThemeEngine.applyPillSurface(
                    container,
                    ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 42 else 28),
                    Color.TRANSPARENT,
                    cornerDp = 999f,
                    rippleTint = palette.primary
                )
            } else {
                container.background = null
            }
            ThemeEngine.attachSpringTouch(container, palette.isFluid)
        }
    }

    private fun renderCurrentView() {
        if (currentTab == Tab.STREAMS) {
            b.swipeRefresh.visibility = View.GONE
            b.emptyStateCard.visibility = View.GONE
            b.folderHeaderBar.visibility = View.GONE
            b.streamsContainer.visibility = View.VISIBLE
            streamAdapter.submit(prefs.getRecentStreams(), palette)
            return
        }

        b.streamsContainer.visibility = View.GONE
        b.swipeRefresh.visibility = View.VISIBLE

        if (!hasMediaPermission()) {
            updateEmptyState(hasPermission = false)
            return
        }

        val q = searchQuery.lowercase(Locale.ROOT)
        if (currentTab == Tab.FOLDERS && activeFolder == null) {
            b.folderHeaderBar.visibility = View.GONE
            val filtered = if (q.isEmpty()) allFolders else allFolders.filter {
                it.name.lowercase(Locale.ROOT).contains(q)
            }
            if (filtered.isEmpty()) {
                updateEmptyState(hasPermission = true)
            } else {
                b.emptyStateCard.visibility = View.GONE
                b.recyclerView.layoutManager = LinearLayoutManager(this)
                b.recyclerView.adapter = folderAdapter
                folderAdapter.submit(filtered, palette)
            }
        } else {
            val folder = activeFolder
            if (folder != null) {
                b.folderHeaderBar.visibility = View.VISIBLE
                b.tvFolderBreadcrumb.text = folder.name
                b.tvFolderCount.text = "${folder.videos.size} items"
            } else {
                b.folderHeaderBar.visibility = View.GONE
            }

            val videos = currentDisplayedVideos()
            if (videos.isEmpty()) {
                updateEmptyState(hasPermission = true)
            } else {
                b.emptyStateCard.visibility = View.GONE
                b.recyclerView.layoutManager = if (prefs.isGridView) {
                    GridLayoutManager(this, 2)
                } else {
                    LinearLayoutManager(this)
                }
                b.recyclerView.adapter = videoAdapter
                videoAdapter.submit(videos, palette, prefs.isGridView)
            }
        }
    }

    private fun currentDisplayedVideos(): List<VideoItem> {
        val base = activeFolder?.videos ?: allVideos
        val q = searchQuery.lowercase(Locale.ROOT)
        return if (q.isEmpty()) base else base.filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.folderName.lowercase(Locale.ROOT).contains(q)
        }
    }

    private fun updateEmptyState(hasPermission: Boolean) {
        b.emptyStateCard.visibility = View.VISIBLE
        if (!hasPermission) {
            b.tvEmptyTitle.text = "Media Access Required"
            b.tvEmptyBody.text = getString(R.string.permission_rationale)
            b.btnEmptyPrimary.text = getString(R.string.grant_permission)
        } else {
            b.tvEmptyTitle.text = "No Videos Found"
            b.tvEmptyBody.text = "Pull down to refresh or open any video file directly."
            b.btnEmptyPrimary.text = "Refresh Library"
        }
    }

    private fun updateFluidCloudBanner() {
        val ota = availableOtaRelease
        if (ota != null) {
            b.otaBadgeDot.visibility = View.VISIBLE
            b.fluidCloudCard.visibility = View.VISIBLE
            ThemeEngine.applyCardSurface(b.fluidCloudCard, palette, cornerDp = 999f, elevated = true)
            b.ivFluidCloudIcon.setImageResource(R.drawable.ic_update)
            b.ivFluidCloudIcon.setColorFilter(palette.primary)
            b.tvFluidCloudTitle.text = "UltraMx v${ota.versionName} Available"
            b.tvFluidCloudTitle.setTextColor(palette.textPrimary)
            b.tvFluidCloudSubtitle.text = "Tap to view changelog & install OTA APK"
            b.tvFluidCloudSubtitle.setTextColor(palette.textSecondary)
            b.tvFluidCloudAction.text = "Update"
            ThemeEngine.applyPillSurface(b.tvFluidCloudAction, palette.primary, palette.primary, 999f)
            b.fluidCloudCard.setOnClickListener {
                OtaBottomSheet(this, ota).show()
            }
            return
        }

        b.otaBadgeDot.visibility = View.GONE
        val lastUri = prefs.getLastPlayedUri()
        val matched = allVideos.firstOrNull { it.uriString == lastUri }
        if (matched != null) {
            b.fluidCloudCard.visibility = View.VISIBLE
            ThemeEngine.applyCardSurface(b.fluidCloudCard, palette, cornerDp = 999f, elevated = true)
            b.ivFluidCloudIcon.setImageResource(R.drawable.ic_play)
            b.ivFluidCloudIcon.setColorFilter(palette.primary)
            b.tvFluidCloudTitle.text = matched.title
            b.tvFluidCloudTitle.setTextColor(palette.textPrimary)
            val savedMs = prefs.getSavedPosition(matched.uriString)
            b.tvFluidCloudSubtitle.text = if (savedMs > 1500L) {
                "Resume at ${MediaScanner.formatDuration(savedMs)}"
            } else {
                "Recently played • ${matched.folderName}"
            }
            b.tvFluidCloudSubtitle.setTextColor(palette.textSecondary)
            b.tvFluidCloudAction.text = "Resume"
            ThemeEngine.applyPillSurface(b.tvFluidCloudAction, palette.primary, palette.primary, 999f)
            b.fluidCloudCard.setOnClickListener {
                val idx = allVideos.indexOfFirst { it.uriString == matched.uriString }.coerceAtLeast(0)
                launchPlayer(allVideos, idx)
            }
        } else {
            b.fluidCloudCard.visibility = View.GONE
        }
    }

    private fun checkOtaSilently() {
        lifecycleScope.launch {
            val res = OtaUpdateManager.checkForUpdates()
            if (res is OtaCheckResult.UpdateAvailable) {
                availableOtaRelease = res.release
                updateFluidCloudBanner()
            }
        }
    }

    private fun showVideoMenu(video: VideoItem, anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 1, 0, "Play / Resume")
        popup.menu.add(0, 2, 1, "Start from Beginning")
        popup.menu.add(0, 3, 2, if (prefs.isFavorite(video.uriString)) "Remove Favorite" else "Add to Favorites")
        popup.menu.add(0, 4, 3, "Properties")
        popup.menu.add(0, 5, 4, "Share")
        popup.menu.add(0, 6, 5, "Delete")
        popup.setOnMenuItemClickListener { item ->
            val list = currentDisplayedVideos()
            val idx = list.indexOfFirst { it.uriString == video.uriString }.coerceAtLeast(0)
            when (item.itemId) {
                1 -> launchPlayer(list, idx, forceStartOver = false)
                2 -> launchPlayer(list, idx, forceStartOver = true)
                3 -> {
                    prefs.toggleFavorite(video.uriString)
                    videoAdapter.notifyDataSetChanged()
                }
                4 -> showPropertiesDialog(video)
                5 -> {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = video.mimeType.ifBlank { "video/*" }
                        putExtra(Intent.EXTRA_STREAM, Uri.parse(video.uriString))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(share, "Share Video"))
                }
                6 -> deleteVideo(video)
            }
            true
        }
        popup.show()
    }

    private fun showPropertiesDialog(video: VideoItem) {
        val details = """
            File: ${video.displayName}
            Folder: ${video.folderName}
            Resolution: ${video.width} × ${video.height} (${video.resolutionBadge})
            Duration: ${MediaScanner.formatDuration(video.durationMs)}
            Size: ${MediaScanner.formatSize(video.sizeBytes)}
            Type: ${video.mimeType}
            Path: ${video.path.ifBlank { video.uriString }}
        """.trimIndent()
        AlertDialog.Builder(this)
            .setTitle("Video Properties")
            .setMessage(details)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun deleteVideo(video: VideoItem) {
        val uri = Uri.parse(video.uriString)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pending = MediaStore.createDeleteRequest(contentResolver, listOf(uri))
            deleteRequestLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        } else {
            AlertDialog.Builder(this)
                .setTitle("Delete Video?")
                .setMessage(video.displayName)
                .setPositiveButton("Delete") { _, _ ->
                    try {
                        contentResolver.delete(uri, null, null)
                        loadLibrary()
                    } catch (e: Exception) {
                        Toast.makeText(this, e.localizedMessage ?: "Delete failed", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun launchPlayer(list: List<VideoItem>, index: Int, forceStartOver: Boolean = false) {
        PlayerHolder.playlist = list
        PlayerHolder.currentIndex = index
        val target = list[index]
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URI, target.uriString)
            putExtra(PlayerActivity.EXTRA_TITLE, target.title)
            putExtra(PlayerActivity.EXTRA_PATH, target.path)
            putExtra(PlayerActivity.EXTRA_START_OVER, forceStartOver)
        })
    }

    private fun launchPlayerUri(uri: Uri, title: String) {
        PlayerHolder.playlist = emptyList()
        PlayerHolder.currentIndex = 0
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URI, uri.toString())
            putExtra(PlayerActivity.EXTRA_TITLE, title)
        })
    }
}
