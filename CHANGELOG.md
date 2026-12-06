# Changelog

## v1.4.0
- Made player bottom seekbar block compact (`wrap_content` with `250dp` thick pill seekbar) and flush with the bottom edge; made player top bar flush with the top edge.
- Made **Display Color & Saturation** and **Player Options** popups compact centered modals (`440dp`) matching the Audio & Equalizer popup proportions.
- Fixed black video thumbnails by extracting keyframes at 12% of video duration (3s–25s) via `MediaMetadataRetriever`.
- Added **KMPlayer-style Quick Filter Chips** (`All`, `Watched`, `My List`, `4K / HD`, `File Explorer`) on the home page.
- Updated home header with a circular Profile/Settings avatar on the left and a rounded **Search + Menu** pill on the right.

## v1.3.0
- Unified all popups/dialogs under `ThemeEngine.showStyledDialog`, restored bottom tabs, added MX View/Sort/Fields sheet, and enabled decoder fallback & constant-bitrate seeking.

## v1.2.0
- Soft-UI redesign, thick pill progress bars, landscape default, 3-slider-per-page Filter Studio, separate floating Rotate & Color buttons, folder card border options, and MX Pro FPS/Quality/Size metadata.
