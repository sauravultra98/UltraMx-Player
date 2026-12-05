package com.sauravultra.ultramx.data

import android.graphics.Color
import java.io.Serializable

enum class DesignStyle(val label: String, val subtitle: String) {
    COLOROS_17_FLUID("ColorOS 17 Fluid", "Luminous glass, floating capsules & spring physics"),
    MATERIAL_3("Material 3", "Clean tonal surfaces, crisp cards & Material You")
}

enum class ThemeBrightness(val label: String) {
    SYSTEM("Follow System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black")
}

enum class AccentPreset(
    val label: String,
    val primaryHex: Int,
    val secondaryHex: Int,
    val containerLightHex: Int,
    val containerDarkHex: Int
) {
    AQUA_GLASS(
        "Aqua Glass",
        Color.parseColor("#0EA5E9"),
        Color.parseColor("#38BDF8"),
        Color.parseColor("#E0F2FE"),
        Color.parseColor("#0C4A6E")
    ),
    EMERALD_SILK(
        "Emerald Silk",
        Color.parseColor("#10B981"),
        Color.parseColor("#34D399"),
        Color.parseColor("#D1FAE5"),
        Color.parseColor("#064E3B")
    ),
    VIOLET_MIST(
        "Violet Mist",
        Color.parseColor("#8B5CF6"),
        Color.parseColor("#A78BFA"),
        Color.parseColor("#EDE9FE"),
        Color.parseColor("#3B0764")
    ),
    SUNSET_AMBER(
        "Sunset Amber",
        Color.parseColor("#F59E0B"),
        Color.parseColor("#FBBF24"),
        Color.parseColor("#FEF3C7"),
        Color.parseColor("#78350F")
    )
}

enum class DecoderMode(val badge: String, val title: String) {
    HW_PLUS("HW+", "Hardware+ (GPU Shader Pipeline)"),
    HW("HW", "Hardware Standard"),
    SW("SW", "Software Fallback")
}

enum class AspectMode(val label: String) {
    FIT("Fit"),
    FILL("Crop"),
    STRETCH("Stretch"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
    ORIGINAL("100%")
}

enum class SortOrder(val label: String) {
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First"),
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    SIZE_DESC("Largest Size"),
    DURATION_DESC("Longest Duration")
}

data class VideoItem(
    val id: Long,
    val title: String,
    val displayName: String,
    val uriString: String,
    val path: String,
    val folderName: String,
    val bucketId: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long,
    val mimeType: String
) : Serializable {
    val resolutionBadge: String
        get() = when {
            height >= 2160 || width >= 3840 -> "4K"
            height >= 1440 || width >= 2560 -> "2K"
            height >= 1080 || width >= 1920 -> "1080p"
            height >= 720 || width >= 1280 -> "720p"
            height > 0 -> "${height}p"
            else -> "HD"
        }
}

data class VideoFolder(
    val bucketId: String,
    val name: String,
    val path: String,
    val videos: List<VideoItem>,
    val totalSizeBytes: Long,
    val latestDateSec: Long
)

data class StreamEntry(
    val title: String,
    val url: String,
    val addedAtMs: Long
)

data class SubtitleStyleConfig(
    val fontSizeSp: Float = 18f,
    val bottomPaddingPercent: Int = 8,
    val bgAlphaPercent: Int = 45,
    val textColorHex: Int = Color.WHITE,
    val bold: Boolean = false
)

data class OtaReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkName: String,
    val apkUrl: String,
    val changelog: String,
    val publishedAt: String
)
