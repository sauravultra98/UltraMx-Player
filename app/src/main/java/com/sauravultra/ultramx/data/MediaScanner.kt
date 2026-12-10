package com.sauravultra.ultramx.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

object MediaScanner {

    private val thumbCache = object : LruCache<Long, Bitmap>(
        ((Runtime.getRuntime().maxMemory() / 1024L) / 14L).toInt().coerceIn(4096, 24576)
    ) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.byteCount / 1024
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val thumbDispatcher = Dispatchers.IO.limitedParallelism(3)

    suspend fun scanLibrary(context: Context, sortOrder: SortOrder): Pair<List<VideoFolder>, List<VideoItem>> =
        withContext(Dispatchers.IO) {
            val videos = mutableListOf<VideoItem>()
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.TITLE,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.BUCKET_ID,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.MIME_TYPE
            )

            // Scan each mounted external volume so videos on secondary/adopted storage
            // are not omitted by devices whose default external URI only exposes primary storage.
            val volumeNames = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { MediaStore.getExternalVolumeNames(context).toList() }
                    .getOrDefault(emptyList())
                    .ifEmpty { listOf("external") }
            } else listOf("external")
            val seenUris = HashSet<String>()

            for (volumeName in volumeNames) {
                val queryUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(volumeName)
                } else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

                try {
                    context.contentResolver.query(
                        queryUri, projection, null, null,
                        "${MediaStore.Video.Media.DATE_ADDED} DESC"
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                        val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                        val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                        val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                        val bucketNameCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                        val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                        val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                        val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                        val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)

                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idCol)
                            val contentUri = ContentUris.withAppendedId(queryUri, id)
                            val uriString = contentUri.toString()
                            if (!seenUris.add(uriString)) continue

                            val displayName = cursor.getString(nameCol) ?: "Video"
                            val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                                ?: displayName.substringBeforeLast('.')
                            val path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                            val bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) ?: "root" else "root"
                            val folderName = if (bucketNameCol >= 0) {
                                cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: "Internal Storage"
                            } else "Internal Storage"
                            // Duration is a Long in milliseconds; intentionally no duration cap.
                            val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                            // Keep zero-size entries: downloaders/recorders can be indexed before
                            // MediaStore has finished updating their size metadata.
                            val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                            val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                            val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                            val dateAdded = cursor.getLong(dateCol)
                            val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "video/*" else "video/*"

                            videos.add(
                                VideoItem(
                                    id = id,
                                    title = title,
                                    displayName = displayName,
                                    uriString = uriString,
                                    path = path,
                                    folderName = folderName,
                                    bucketId = "$volumeName:$bucketId",
                                    durationMs = durationMs,
                                    sizeBytes = sizeBytes,
                                    width = width,
                                    height = height,
                                    dateAddedSec = dateAdded,
                                    mimeType = mime
                                )
                            )
                        }
                    }
                } catch (_: SecurityException) {
                    // A removable volume may be unavailable or outside granted storage access.
                } catch (_: IllegalArgumentException) {
                    // Ignore vendor-reported volume names unsupported by this MediaStore.
                }
            }

            // SAF fallback for downloader folders that are absent from MediaStore.
            val treeUriString = context.getSharedPreferences("ultramx_prefs", Context.MODE_PRIVATE)
                .getString("video_tree_uri", null)
            if (!treeUriString.isNullOrBlank()) runCatching {
                val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString))
                val visited = HashSet<String>()
                fun scanTree(folder: DocumentFile, depth: Int) {
                    if (depth > 12 || !folder.isDirectory || !visited.add(folder.uri.toString())) return
                    folder.listFiles().forEach { doc ->
                        if (doc.isDirectory) scanTree(doc, depth + 1)
                        else if (!doc.isDirectory && (doc.type?.startsWith("video/") == true ||
                            doc.name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT) in
                            setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "ts", "m4v", "flv"))) {
                            val uri = doc.uri
                            val uriString = uri.toString()
                            if (!seenUris.add(uriString)) return@forEach
                            val name = doc.name ?: "Video"
                            var duration = 0L
                            var width = 0
                            var height = 0
                            runCatching {
                                val retriever = android.media.MediaMetadataRetriever()
                                try {
                                    retriever.setDataSource(context, uri)
                                    duration = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                    width = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                                    height = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                                } finally { retriever.release() }
                            }
                            val folderName = doc.parentFile?.name ?: root?.name ?: "1DM"
                            val id = (uriString.hashCode().toLong() and 0x7fffffffL).coerceAtLeast(1L)
                            videos.add(VideoItem(
                                id = id, title = name.substringBeforeLast('.'), displayName = name,
                                uriString = uriString, path = "", folderName = folderName,
                                bucketId = "saf:" + folderName + ":" + uriString.substringBeforeLast('/'),
                                durationMs = duration, sizeBytes = doc.length().coerceAtLeast(0L),
                                width = width, height = height,
                                dateAddedSec = (doc.lastModified() / 1000L).coerceAtLeast(0L),
                                mimeType = doc.type ?: "video/*"
                            ))
                        }
                    }
                }
                root?.let { scanTree(it, 0) }
            }
            val sortedVideos = sortVideos(videos, sortOrder)
            val folders = sortedVideos
                .groupBy { it.bucketId }
                .map { (bucketId, list) ->
                    val first = list.first()
                    val folderPath = first.path.substringBeforeLast('/', first.folderName)
                    VideoFolder(
                        bucketId = bucketId,
                        name = first.folderName,
                        path = folderPath,
                        videos = sortVideos(list, sortOrder),
                        totalSizeBytes = list.sumOf { it.sizeBytes },
                        latestDateSec = list.maxOfOrNull { it.dateAddedSec } ?: 0L
                    )
                }
            val sortedFolders = when (sortOrder) {
                SortOrder.DATE_DESC -> folders.sortedByDescending { it.latestDateSec }
                SortOrder.DATE_ASC -> folders.sortedBy { it.latestDateSec }
                SortOrder.NAME_ASC -> folders.sortedBy { it.name.lowercase(Locale.ROOT) }
                SortOrder.NAME_DESC -> folders.sortedByDescending { it.name.lowercase(Locale.ROOT) }
                SortOrder.SIZE_DESC -> folders.sortedByDescending { it.totalSizeBytes }
                SortOrder.DURATION_DESC -> folders.sortedByDescending { f -> f.videos.sumOf { it.durationMs } }
            }

            Pair(sortedFolders, sortedVideos)
        }

    fun sortVideos(videos: List<VideoItem>, order: SortOrder): List<VideoItem> {
        return when (order) {
            SortOrder.DATE_DESC -> videos.sortedByDescending { it.dateAddedSec }
            SortOrder.DATE_ASC -> videos.sortedBy { it.dateAddedSec }
            SortOrder.NAME_ASC -> videos.sortedBy { it.displayName.lowercase(Locale.ROOT) }
            SortOrder.NAME_DESC -> videos.sortedByDescending { it.displayName.lowercase(Locale.ROOT) }
            SortOrder.SIZE_DESC -> videos.sortedByDescending { it.sizeBytes }
            SortOrder.DURATION_DESC -> videos.sortedByDescending { it.durationMs }
        }
    }

    suspend fun loadThumbnail(context: Context, video: VideoItem): Bitmap? {
        if (video.id <= 0L) return null
        thumbCache.get(video.id)?.let { return it }
        return withContext(thumbDispatcher) {
            thumbCache.get(video.id)?.let { return@withContext it }
            val uri = Uri.parse(video.uriString)
            var bmp: Bitmap? = null
            val mmr = android.media.MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                val targetUs = if (video.durationMs > 4000L) {
                    (video.durationMs * 120L).coerceIn(3_000_000L, 25_000_000L)
                } else {
                    1_000_000L
                }
                bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    mmr.getScaledFrameAtTime(
                        targetUs,
                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        320,
                        200
                    )
                } else {
                    mmr.getFrameAtTime(targetUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    mmr.release()
                } catch (_: Exception) {
                }
            }

            if (bmp == null) {
                bmp = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.contentResolver.loadThumbnail(uri, Size(280, 170), null)
                    } else {
                        @Suppress("DEPRECATION")
                        ThumbnailUtils.createVideoThumbnail(video.path, MediaStore.Images.Thumbnails.MINI_KIND)
                    }
                } catch (_: Exception) {
                    null
                }
            }

            if (bmp != null) {
                thumbCache.put(video.id, bmp)
            }
            bmp
        }
    }

    private val fpsCache = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val fpsDispatcher = Dispatchers.IO.limitedParallelism(1)

    suspend fun loadVideoFps(context: Context, video: VideoItem): Int {
        if (video.id <= 0L) return 0
        fpsCache[video.id]?.let { return it }
        return withContext(fpsDispatcher) {
            fpsCache[video.id]?.let { return@withContext it }
            var fps = 0
            val extractor = android.media.MediaExtractor()
            try {
                extractor.setDataSource(context, Uri.parse(video.uriString), null)
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(android.media.MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("video/") && fmt.containsKey(android.media.MediaFormat.KEY_FRAME_RATE)) {
                        fps = fmt.getInteger(android.media.MediaFormat.KEY_FRAME_RATE)
                        break
                    }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    extractor.release()
                } catch (_: Exception) {
                }
            }
            fpsCache[video.id] = fps
            fps
        }
    }

    fun findSidecarSubtitles(videoPath: String): List<File> {
        if (videoPath.isBlank()) return emptyList()
        val videoFile = File(videoPath)
        val parent = videoFile.parentFile ?: return emptyList()
        if (!parent.exists() || !parent.canRead()) return emptyList()
        val baseName = videoFile.nameWithoutExtension.lowercase(Locale.ROOT)
        val exts = setOf("srt", "vtt", "ass", "ssa", "ttml")
        return parent.listFiles()?.filter { file ->
            file.isFile &&
                file.extension.lowercase(Locale.ROOT) in exts &&
                file.nameWithoutExtension.lowercase(Locale.ROOT).startsWith(baseName)
        } ?: emptyList()
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = ms / 1000L
        val seconds = (totalSeconds % 60L).toInt()
        val minutes = ((totalSeconds / 60L) % 60L).toInt()
        val hours = (totalSeconds / 3600L).toInt()
        val sb = StringBuilder(8)
        if (hours > 0) {
            sb.append(hours).append(':')
        }
        if (minutes < 10) sb.append('0')
        sb.append(minutes).append(':')
        if (seconds < 10) sb.append('0')
        sb.append(seconds)
        return sb.toString()
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    data class TransferResult(
        val success: Boolean,
        val pendingDeleteUri: Uri? = null,
        val errorMessage: String? = null
    )

    suspend fun copyOrMoveVideo(
        context: Context,
        video: VideoItem,
        targetFolderPath: String,
        targetFolderName: String,
        isMove: Boolean,
        onProgress: ((Long, Long) -> Unit)? = null
    ): TransferResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val srcUri = Uri.parse(video.uriString)
        val fileName = video.displayName.ifBlank { "${video.title}.mp4" }
        val mime = video.mimeType.ifBlank { "video/mp4" }
        val totalBytes = video.sizeBytes.coerceAtLeast(0L)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relPath = buildRelativePath(targetFolderPath, targetFolderName)
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, mime)
                    put(MediaStore.Video.Media.RELATIVE_PATH, relPath)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext TransferResult(false, errorMessage = "Failed to create destination file")

                try {
                    resolver.openInputStream(srcUri)?.use { input ->
                        resolver.openOutputStream(destUri)?.use { output ->
                            copyStreamWithProgress(input, output, totalBytes, onProgress)
                        } ?: return@withContext TransferResult(false, errorMessage = "Could not open destination stream")
                    } ?: return@withContext TransferResult(false, errorMessage = "Could not read source video")

                    val doneValues = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    resolver.update(destUri, doneValues, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(destUri, null, null) }
                    return@withContext TransferResult(false, errorMessage = e.localizedMessage)
                }

                if (isMove) {
                    return@withContext try {
                        val deleted = resolver.delete(srcUri, null, null)
                        if (deleted > 0) {
                            TransferResult(true)
                        } else {
                            TransferResult(true, pendingDeleteUri = srcUri)
                        }
                    } catch (_: SecurityException) {
                        TransferResult(true, pendingDeleteUri = srcUri)
                    }
                }
                TransferResult(true)
            } else {
                val destDir = if (targetFolderPath.isNotBlank()) {
                    File(targetFolderPath)
                } else {
                    File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), targetFolderName)
                }
                if (!destDir.exists()) destDir.mkdirs()
                var destFile = File(destDir, fileName)
                if (destFile.exists()) {
                    val base = destFile.nameWithoutExtension
                    val ext = destFile.extension
                    destFile = File(destDir, "${base}_${System.currentTimeMillis()}.$ext")
                }
                val srcFile = File(video.path)
                if (srcFile.exists()) {
                    val srcLen = srcFile.length().coerceAtLeast(totalBytes)
                    srcFile.inputStream().use { input ->
                        destFile.outputStream().use { output ->
                            copyStreamWithProgress(input, output, srcLen, onProgress)
                        }
                    }
                    if (isMove) {
                        srcFile.delete()
                        runCatching { resolver.delete(srcUri, null, null) }
                    }
                } else {
                    resolver.openInputStream(srcUri)?.use { input ->
                        destFile.outputStream().use { output ->
                            copyStreamWithProgress(input, output, totalBytes, onProgress)
                        }
                    }
                    if (isMove) {
                        runCatching { resolver.delete(srcUri, null, null) }
                    }
                }
                MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mime), null)
                TransferResult(true)
            }
        } catch (e: Exception) {
            TransferResult(false, errorMessage = e.localizedMessage)
        }
    }

    private suspend fun copyStreamWithProgress(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        totalBytes: Long,
        onProgress: ((Long, Long) -> Unit)?
    ) {
        val buffer = ByteArray(64 * 1024)
        var copied = 0L
        var lastEmitMs = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            copied += read
            val now = android.os.SystemClock.uptimeMillis()
            if (onProgress != null && (now - lastEmitMs >= 80L || (totalBytes > 0L && copied >= totalBytes))) {
                lastEmitMs = now
                withContext(Dispatchers.Main) {
                    onProgress(copied, totalBytes)
                }
            }
        }
        output.flush()
        if (onProgress != null) {
            withContext(Dispatchers.Main) {
                onProgress(copied, totalBytes.coerceAtLeast(copied))
            }
        }
    }

    private fun buildRelativePath(targetFolderPath: String, targetFolderName: String): String {
        val marker = "/storage/emulated/0/"
        val idx = targetFolderPath.indexOf(marker)
        val raw = if (idx >= 0) {
            targetFolderPath.substring(idx + marker.length).trim('/')
        } else {
            "${Environment.DIRECTORY_MOVIES}/$targetFolderName".trim('/')
        }
        val top = raw.substringBefore('/').lowercase(Locale.ROOT)
        val allowedRoots = setOf("movies", "dcim", "pictures", "download", "documents")
        val normalized = if (top in allowedRoots) raw else "${Environment.DIRECTORY_MOVIES}/$targetFolderName"
        return "$normalized/"
    }
}
