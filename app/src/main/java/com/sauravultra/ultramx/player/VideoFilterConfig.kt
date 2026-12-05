package com.sauravultra.ultramx.player

import org.json.JSONObject

data class VideoFilterConfig(
    val saturation: Float = 1.0f,     // 0.0 .. 2.0 (default 1.0)
    val brightness: Float = 0.0f,     // -0.5 .. 0.5 (default 0.0)
    val contrast: Float = 1.0f,       // 0.5 .. 1.5 (default 1.0)
    val vibrance: Float = 0.0f,       // -0.5 .. 1.0 (default 0.0)
    val warmth: Float = 0.0f,         // -1.0 .. 1.0 (default 0.0)
    val tint: Float = 0.0f,           // -1.0 .. 1.0 (default 0.0)
    val gamma: Float = 1.0f,          // 0.5 .. 1.8 (default 1.0)
    val sharpness: Float = 0.0f,      // 0.0 .. 1.0 (default 0.0)
    val vignette: Float = 0.0f        // 0.0 .. 1.0 (default 0.0)
) {
    fun isDefault(): Boolean {
        return kotlin.math.abs(saturation - 1f) < 0.01f &&
            kotlin.math.abs(brightness) < 0.01f &&
            kotlin.math.abs(contrast - 1f) < 0.01f &&
            kotlin.math.abs(vibrance) < 0.01f &&
            kotlin.math.abs(warmth) < 0.01f &&
            kotlin.math.abs(tint) < 0.01f &&
            kotlin.math.abs(gamma - 1f) < 0.01f &&
            kotlin.math.abs(sharpness) < 0.01f &&
            kotlin.math.abs(vignette) < 0.01f
    }

    fun toJsonString(): String {
        return JSONObject().apply {
            put("saturation", saturation.toDouble())
            put("brightness", brightness.toDouble())
            put("contrast", contrast.toDouble())
            put("vibrance", vibrance.toDouble())
            put("warmth", warmth.toDouble())
            put("tint", tint.toDouble())
            put("gamma", gamma.toDouble())
            put("sharpness", sharpness.toDouble())
            put("vignette", vignette.toDouble())
        }.toString()
    }

    companion object {
        fun fromJsonString(raw: String?): VideoFilterConfig {
            if (raw.isNullOrBlank()) return VideoFilterConfig()
            return try {
                val obj = JSONObject(raw)
                VideoFilterConfig(
                    saturation = obj.optDouble("saturation", 1.0).toFloat().coerceIn(0f, 2f),
                    brightness = obj.optDouble("brightness", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                    contrast = obj.optDouble("contrast", 1.0).toFloat().coerceIn(0.5f, 1.5f),
                    vibrance = obj.optDouble("vibrance", 0.0).toFloat().coerceIn(-0.5f, 1f),
                    warmth = obj.optDouble("warmth", 0.0).toFloat().coerceIn(-1f, 1f),
                    tint = obj.optDouble("tint", 0.0).toFloat().coerceIn(-1f, 1f),
                    gamma = obj.optDouble("gamma", 1.0).toFloat().coerceIn(0.5f, 1.8f),
                    sharpness = obj.optDouble("sharpness", 0.0).toFloat().coerceIn(0f, 1f),
                    vignette = obj.optDouble("vignette", 0.0).toFloat().coerceIn(0f, 1f)
                )
            } catch (_: Exception) {
                VideoFilterConfig()
            }
        }
    }
}

enum class VideoFilterPreset(val label: String, val config: VideoFilterConfig) {
    ORIGINAL("Original", VideoFilterConfig()),
    VIVID_HDR(
        "Vivid HDR",
        VideoFilterConfig(
            saturation = 1.32f,
            brightness = 0.03f,
            contrast = 1.14f,
            vibrance = 0.28f,
            gamma = 1.05f,
            sharpness = 0.25f
        )
    ),
    CINEMA(
        "Cinema",
        VideoFilterConfig(
            saturation = 1.08f,
            brightness = -0.02f,
            contrast = 1.18f,
            warmth = 0.22f,
            gamma = 0.95f,
            vignette = 0.30f
        )
    ),
    ANIME(
        "Anime",
        VideoFilterConfig(
            saturation = 1.38f,
            contrast = 1.10f,
            vibrance = 0.42f,
            warmth = -0.06f,
            sharpness = 0.35f
        )
    ),
    NIGHT_COMFORT(
        "Night Eye",
        VideoFilterConfig(
            saturation = 0.92f,
            brightness = -0.06f,
            contrast = 0.95f,
            warmth = 0.55f,
            gamma = 1.08f
        )
    ),
    BW_NOIR(
        "B&W Noir",
        VideoFilterConfig(
            saturation = 0.0f,
            contrast = 1.25f,
            sharpness = 0.20f,
            vignette = 0.35f
        )
    )
}
