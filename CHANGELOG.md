# Changelog

## v1.1.0
- Fixed 4K HEVC and large video stuttering with a zero-copy Hardware `SurfaceView` pipeline that switches seamlessly to the optimized OpenGL ES 2.0 shader surface only when color/saturation filters are active.
- Fixed missing audio on large movies (`DDP5.1.Atmos`, `E-AC-3`, `AC-3`, `DTS`, `TrueHD`) by integrating Jellyfin Media3 FFmpeg audio decoding and lazy audio-effect attachment.
- Optimized library scrolling with `DiffUtil` `ListAdapter`, memory-bounded thumbnail `LruCache`, and concurrency-limited thumbnail loading.
- Decluttered player UI by replacing the 9 bottom floating pills with a single **Options** button opening a unified 3-column Player Controls & Screen Options grid.
- Added **Multi-Color Theme Studio** with 8 curated color swatches plus a custom HSV color picker, and a **Dual-Tone Glass Header Card** on the Home page with an enable/disable toggle for crisp contrast in Light mode.
- Updated repository UI previews to showcase Material 3 design.

## v1.0.0
- Initial release of UltraMx Player powered by AndroidX Media3 (ExoPlayer) + custom OpenGL ES 2.0 real-time shader pipeline.
- Full MX Player feature set, Real-Time Video Filter Studio, Material 3 / ColorOS 17 Fluid multi-theming, and GitHub Releases OTA updater.
