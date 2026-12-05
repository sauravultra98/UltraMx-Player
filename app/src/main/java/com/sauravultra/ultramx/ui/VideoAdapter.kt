package com.sauravultra.ultramx.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.StreamEntry
import com.sauravultra.ultramx.data.VideoFolder
import com.sauravultra.ultramx.data.VideoItem
import com.sauravultra.ultramx.databinding.ItemFolderBinding
import com.sauravultra.ultramx.databinding.ItemStreamBinding
import com.sauravultra.ultramx.databinding.ItemVideoBinding
import com.sauravultra.ultramx.databinding.ItemVideoGridBinding
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class FolderAdapter(
    private val prefs: PreferencesManager,
    private var palette: ThemePalette,
    private val onFolderClick: (VideoFolder) -> Unit
) : RecyclerView.Adapter<FolderAdapter.FolderVH>() {

    private var items: List<VideoFolder> = emptyList()

    fun submit(list: List<VideoFolder>, newPalette: ThemePalette) {
        items = list
        palette = newPalette
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FolderVH {
        val binding = ItemFolderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return FolderVH(binding)
    }

    override fun onBindViewHolder(holder: FolderVH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class FolderVH(private val b: ItemFolderBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(folder: VideoFolder) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            ThemeEngine.applyPillSurface(
                b.iconBadge,
                ColorUtils.setAlphaComponent(palette.primary, 36),
                ColorUtils.setAlphaComponent(palette.primary, 80),
                cornerDp = 14f,
                rippleTint = palette.primary
            )
            b.ivFolder.setColorFilter(palette.primary)
            b.tvFolderName.text = folder.name
            b.tvFolderName.setTextColor(palette.textPrimary)
            val countText = if (folder.videos.size == 1) "1 video" else "${folder.videos.size} videos"
            b.tvFolderMeta.text = "$countText • ${MediaScanner.formatSize(folder.totalSizeBytes)}"
            b.tvFolderMeta.setTextColor(palette.textSecondary)

            val hasUnwatched = folder.videos.any { !prefs.isWatched(it.uriString) }
            b.tvNewBadge.visibility = if (hasUnwatched) View.VISIBLE else View.GONE
            if (hasUnwatched) {
                ThemeEngine.applyPillSurface(b.tvNewBadge, palette.primary, palette.primary, 999f)
            }
            b.cardRoot.setOnClickListener { onFolderClick(folder) }
        }
    }
}

class VideoAdapter(
    private val prefs: PreferencesManager,
    private var palette: ThemePalette,
    private var isGrid: Boolean,
    private val scope: CoroutineScope,
    private val onVideoClick: (VideoItem, Int) -> Unit,
    private val onMoreClick: (VideoItem, View) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var items: List<VideoItem> = emptyList()

    fun submit(list: List<VideoItem>, newPalette: ThemePalette, gridMode: Boolean) {
        items = list
        palette = newPalette
        isGrid = gridMode
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = if (isGrid) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 1) {
            GridVH(ItemVideoGridBinding.inflate(inflater, parent, false))
        } else {
            ListVH(ItemVideoBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        if (holder is ListVH) holder.bind(item, position)
        else if (holder is GridVH) holder.bind(item, position)
    }

    override fun getItemCount(): Int = items.size

    inner class ListVH(private val b: ItemVideoBinding) : RecyclerView.ViewHolder(b.root) {
        private var thumbJob: Job? = null

        fun bind(video: VideoItem, pos: Int) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            b.tvVideoTitle.text = video.title
            b.tvVideoTitle.setTextColor(palette.textPrimary)
            b.tvVideoMeta.text = "${MediaScanner.formatSize(video.sizeBytes)} • ${video.folderName}"
            b.tvVideoMeta.setTextColor(palette.textSecondary)
            b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)
            b.tvResolution.text = video.resolutionBadge

            val watched = prefs.isWatched(video.uriString)
            b.tvNewTag.visibility = if (!watched) View.VISIBLE else View.GONE
            if (!watched) {
                ThemeEngine.applyPillSurface(b.tvNewTag, palette.primary, palette.primary, 999f)
            }

            val savedMs = prefs.getSavedPosition(video.uriString)
            if (savedMs > 1500L && video.durationMs > 0L) {
                b.progressWatched.visibility = View.VISIBLE
                b.progressWatched.progress = ((savedMs * 100) / video.durationMs).toInt().coerceIn(1, 100)
            } else {
                b.progressWatched.visibility = View.GONE
            }

            updateFavIcon(prefs.isFavorite(video.uriString))
            b.btnFavorite.setOnClickListener {
                val nowFav = prefs.toggleFavorite(video.uriString)
                updateFavIcon(nowFav)
            }
            b.btnMore.setColorFilter(palette.textSecondary)
            b.btnMore.setOnClickListener { onMoreClick(video, it) }
            b.cardRoot.setOnClickListener { onVideoClick(video, pos) }

            thumbJob?.cancel()
            b.ivThumb.setImageResource(R.drawable.ic_video)
            b.ivThumb.tag = video.id
            thumbJob = scope.launch(Dispatchers.Main) {
                val bmp = MediaScanner.loadThumbnail(b.root.context, video)
                if (bmp != null && b.ivThumb.tag == video.id) {
                    b.ivThumb.setImageBitmap(bmp)
                }
            }
        }

        private fun updateFavIcon(fav: Boolean) {
            b.btnFavorite.setImageResource(if (fav) R.drawable.ic_favorite else R.drawable.ic_favorite_border)
            b.btnFavorite.setColorFilter(if (fav) palette.primary else palette.textSecondary)
        }
    }

    inner class GridVH(private val b: ItemVideoGridBinding) : RecyclerView.ViewHolder(b.root) {
        private var thumbJob: Job? = null

        fun bind(video: VideoItem, pos: Int) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            b.tvVideoTitle.text = video.title
            b.tvVideoTitle.setTextColor(palette.textPrimary)
            b.tvVideoMeta.text = MediaScanner.formatSize(video.sizeBytes)
            b.tvVideoMeta.setTextColor(palette.textSecondary)
            b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)
            b.tvResolution.text = video.resolutionBadge

            val savedMs = prefs.getSavedPosition(video.uriString)
            if (savedMs > 1500L && video.durationMs > 0L) {
                b.progressWatched.visibility = View.VISIBLE
                b.progressWatched.progress = ((savedMs * 100) / video.durationMs).toInt().coerceIn(1, 100)
            } else {
                b.progressWatched.visibility = View.GONE
            }

            b.btnMore.setColorFilter(palette.textSecondary)
            b.btnMore.setOnClickListener { onMoreClick(video, it) }
            b.cardRoot.setOnClickListener { onVideoClick(video, pos) }

            thumbJob?.cancel()
            b.ivThumb.setImageResource(R.drawable.ic_video)
            b.ivThumb.tag = video.id
            thumbJob = scope.launch(Dispatchers.Main) {
                val bmp = MediaScanner.loadThumbnail(b.root.context, video)
                if (bmp != null && b.ivThumb.tag == video.id) {
                    b.ivThumb.setImageBitmap(bmp)
                }
            }
        }
    }
}

class StreamAdapter(
    private var palette: ThemePalette,
    private val onPlay: (StreamEntry) -> Unit,
    private val onDelete: (StreamEntry) -> Unit
) : RecyclerView.Adapter<StreamAdapter.StreamVH>() {

    private var items: List<StreamEntry> = emptyList()

    fun submit(list: List<StreamEntry>, newPalette: ThemePalette) {
        items = list
        palette = newPalette
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StreamVH {
        return StreamVH(ItemStreamBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: StreamVH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class StreamVH(private val b: ItemStreamBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(entry: StreamEntry) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            b.ivStreamIcon.setColorFilter(palette.primary)
            b.tvStreamTitle.text = entry.title
            b.tvStreamTitle.setTextColor(palette.textPrimary)
            b.tvStreamUrl.text = entry.url
            b.tvStreamUrl.setTextColor(palette.textSecondary)
            b.btnDeleteStream.setColorFilter(palette.textSecondary)
            b.cardRoot.setOnClickListener { onPlay(entry) }
            b.btnDeleteStream.setOnClickListener { onDelete(entry) }
        }
    }
}
