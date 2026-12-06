package com.sauravultra.ultramx.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.data.FolderCardStyle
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
) : ListAdapter<VideoFolder, FolderAdapter.FolderVH>(FOLDER_DIFF) {

    fun submit(list: List<VideoFolder>, newPalette: ThemePalette) {
        val themeChanged = palette != newPalette
        palette = newPalette
        submitList(list) {
            if (themeChanged) notifyDataSetChanged()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FolderVH {
        val binding = ItemFolderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return FolderVH(binding)
    }

    override fun onBindViewHolder(holder: FolderVH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class FolderVH(private val b: ItemFolderBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(folder: VideoFolder) {
            when (prefs.folderCardStyle) {
                FolderCardStyle.CARD_BORDER -> {
                    ThemeEngine.applyCardSurface(b.cardRoot, palette, showBorder = true)
                }
                FolderCardStyle.CARD_BORDERLESS -> {
                    ThemeEngine.applyCardSurface(b.cardRoot, palette, showBorder = false)
                }
                FolderCardStyle.FLAT_ROW -> {
                    b.cardRoot.background = null
                    b.cardRoot.elevation = 0f
                }
            }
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

    companion object {
        private val FOLDER_DIFF = object : DiffUtil.ItemCallback<VideoFolder>() {
            override fun areItemsTheSame(oldItem: VideoFolder, newItem: VideoFolder) =
                oldItem.bucketId == newItem.bucketId

            override fun areContentsTheSame(oldItem: VideoFolder, newItem: VideoFolder) =
                oldItem == newItem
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
) : ListAdapter<VideoItem, RecyclerView.ViewHolder>(VIDEO_DIFF) {

    fun submit(list: List<VideoItem>, newPalette: ThemePalette, gridMode: Boolean) {
        val layoutChanged = palette != newPalette || isGrid != gridMode
        palette = newPalette
        isGrid = gridMode
        submitList(list) {
            if (layoutChanged) notifyDataSetChanged()
        }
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
        val item = getItem(position)
        if (holder is ListVH) holder.bind(item, position)
        else if (holder is GridVH) holder.bind(item, position)
    }

    inner class ListVH(private val b: ItemVideoBinding) : RecyclerView.ViewHolder(b.root) {
        private var thumbJob: Job? = null
        private var fpsJob: Job? = null

        fun bind(video: VideoItem, pos: Int) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette, showBorder = prefs.folderCardStyle == FolderCardStyle.CARD_BORDER)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            b.tvVideoTitle.text = video.title
            b.tvVideoTitle.setTextColor(palette.textPrimary)

            val showPro = prefs.showVideoProMeta
            b.tvResolution.visibility = if (showPro) View.VISIBLE else View.GONE
            b.tvResolution.text = video.resolutionBadge
            b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)

            val sizeText = MediaScanner.formatSize(video.sizeBytes)
            b.tvVideoMeta.text = if (showPro) {
                "${video.resolutionBadge} • $sizeText • ${video.folderName}"
            } else {
                video.folderName
            }
            b.tvVideoMeta.setTextColor(palette.textSecondary)

            val watched = prefs.isWatched(video.uriString)
            b.tvNewTag.visibility = if (!watched) View.VISIBLE else View.GONE
            if (!watched) {
                ThemeEngine.applyPillSurface(b.tvNewTag, palette.primary, palette.primary, 999f)
            }

            val savedMs = prefs.getSavedPosition(video.uriString)
            if (savedMs > 1500L && video.durationMs > 0L) {
                b.progressWatched.visibility = View.VISIBLE
                b.progressWatched.progress = ((savedMs * 100) / video.durationMs).toInt().coerceIn(1, 100)
                b.progressWatched.progressTintList = android.content.res.ColorStateList.valueOf(palette.primary)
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

            fpsJob?.cancel()
            if (showPro) {
                fpsJob = scope.launch(Dispatchers.Main) {
                    val fps = MediaScanner.loadVideoFps(b.root.context, video)
                    if (fps > 0 && b.ivThumb.tag == video.id) {
                        b.tvVideoMeta.text = "${video.resolutionBadge} • ${fps}fps • $sizeText • ${video.folderName}"
                    }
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
        private var fpsJob: Job? = null

        fun bind(video: VideoItem, pos: Int) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette, showBorder = prefs.folderCardStyle == FolderCardStyle.CARD_BORDER)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            b.tvVideoTitle.text = video.title
            b.tvVideoTitle.setTextColor(palette.textPrimary)

            val showPro = prefs.showVideoProMeta
            b.tvResolution.visibility = if (showPro) View.VISIBLE else View.GONE
            b.tvResolution.text = video.resolutionBadge
            b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)
            val sizeText = MediaScanner.formatSize(video.sizeBytes)
            b.tvVideoMeta.text = if (showPro) "${video.resolutionBadge} • $sizeText" else video.folderName
            b.tvVideoMeta.setTextColor(palette.textSecondary)

            val savedMs = prefs.getSavedPosition(video.uriString)
            if (savedMs > 1500L && video.durationMs > 0L) {
                b.progressWatched.visibility = View.VISIBLE
                b.progressWatched.progress = ((savedMs * 100) / video.durationMs).toInt().coerceIn(1, 100)
                b.progressWatched.progressTintList = android.content.res.ColorStateList.valueOf(palette.primary)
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

            fpsJob?.cancel()
            if (showPro) {
                fpsJob = scope.launch(Dispatchers.Main) {
                    val fps = MediaScanner.loadVideoFps(b.root.context, video)
                    if (fps > 0 && b.ivThumb.tag == video.id) {
                        b.tvVideoMeta.text = "${fps}fps • $sizeText"
                    }
                }
            }
        }
    }

    companion object {
        private val VIDEO_DIFF = object : DiffUtil.ItemCallback<VideoItem>() {
            override fun areItemsTheSame(oldItem: VideoItem, newItem: VideoItem) =
                oldItem.id == newItem.id && oldItem.uriString == newItem.uriString

            override fun areContentsTheSame(oldItem: VideoItem, newItem: VideoItem) =
                oldItem == newItem
        }
    }
}

class StreamAdapter(
    private var palette: ThemePalette,
    private val onPlay: (StreamEntry) -> Unit,
    private val onDelete: (StreamEntry) -> Unit
) : ListAdapter<StreamEntry, StreamAdapter.StreamVH>(STREAM_DIFF) {

    fun submit(list: List<StreamEntry>, newPalette: ThemePalette) {
        val themeChanged = palette != newPalette
        palette = newPalette
        submitList(list) {
            if (themeChanged) notifyDataSetChanged()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StreamVH {
        return StreamVH(ItemStreamBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: StreamVH, position: Int) {
        holder.bind(getItem(position))
    }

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

    companion object {
        private val STREAM_DIFF = object : DiffUtil.ItemCallback<StreamEntry>() {
            override fun areItemsTheSame(oldItem: StreamEntry, newItem: StreamEntry) =
                oldItem.url == newItem.url

            override fun areContentsTheSame(oldItem: StreamEntry, newItem: StreamEntry) =
                oldItem == newItem
        }
    }
}
