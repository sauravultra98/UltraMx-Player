# Changelog

## v1.3.0
- Unified ALL popups and dialogs across the entire app (Subtitles, Audio & Equalizer, Speed, Sleep Timer, Media Info, View/Sort/Layout Options, Theme Color Picker, Properties, Delete) under `ThemeEngine.showStyledDialog` with matching Material 3 / ColorOS 17 surfaces, thick pill sliders, and zero clipping.
- Shortened player bottom seekbar width by 30% with thick pill styling.
- Restored bottom navigation tabs (`Folders`, `Videos`, `Streams`) on Home, removed top count tiles, and added an MX-style **View Mode / Layout / Sort / Fields** options sheet.
- Improved video format & codec compatibility by enabling `setEnableDecoderFallback(true)`, `DefaultExtractorsFactory.setConstantBitrateSeekingEnabled(true)`, automatic HW-to-SW fallback on playback errors, and single-threaded FPS metadata probing.

## v1.2.0
- Soft-UI redesign, thick pill progress bars, landscape default, 3-slider-per-page Filter Studio, separate floating Rotate & Color buttons, folder card border options, and MX Pro FPS/Quality/Size metadata.

## v1.1.0
- Zero-copy Hardware `SurfaceView` 4K pipeline + Jellyfin Media3 FFmpeg audio (`DDP5.1.Atmos`, `E-AC-3`, `AC-3`, `DTS`, `TrueHD`), Multi-Color Theme Studio, Dual-Tone Glass Header Card, and single **Options** player menu.
