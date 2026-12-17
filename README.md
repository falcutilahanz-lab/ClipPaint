# ClipPaint Studio (Android)

Native **Kotlin + Jetpack Compose + Material 3** 2D animation & illustration studio converted from ClipPaint Studio HTML5.

## Features
- **Zero-Lag Dual-Layer Rendering Engine**
  - Baked offscreen `Bitmap` canvas cache (recomposited only when strokes finish, layers change, or frames switch)
  - Active stroke overlay drawing only the live segment during drag
  - Cached multi-frame **Reference Overlay** (`#38BDF8` blue tint with progressive fade)
  - Raw `MotionEvent` input capturing `getHistoricalX/Y()`, pressure sensitivity, and stylus tilt
  - Weighted moving-average **Stabilizer** (`0`–`10`)
  - **2-finger tap Undo**, **3-finger tap Redo**, and **pinch-to-zoom + 2-finger pan**
- **10 Brush Variants** with live previews: Ballpen, Pencil HB, Pencil 6B, Charcoal, Pixel, Pixel dither, Calligraphy, Marker, Airbrush, Spray
- **Layers Drawer**: Add, Duplicate, Move Up/Down, Merge Down, Rename, Delete, Visibility, Opacity, Blend Modes (`Normal`, `Multiply`, `Screen`, `Overlay`), Alpha Lock, Clipping Mask
- **2-Row Timeline Dock**: Frame thumbnails with hold & keyframe badges, loop range bars, motion keyframe interpolation (`START` / `END`), Undo Delete Frame snackbar
- **Full-Screen Audio Recorder, Trim & Multi-Track Lanes**: `AudioRecord` PCM capture with live animated waveform, `MM:SS.mmm` timer, Start/End trim preview, auto-fill blank frames (up to 120), horizontal drag-to-snap clips, per-track volume/mute/rename/reorder/delete
- **Wobble Effect**: Animated boiling-line displacement mesh warp (live preview + preserved in GIF and MP4 exports)
- **Exports**: Offline LZW **Animated GIF**, **MP4 Video** (`MediaCodec` + `MediaMuxer` with mixed unmuted audio), **PNG Sprite Sheet + JSON metadata**, **Single Frame PNG**, and **Project Save/Load (`.json`)**

## Tech Stack
- Kotlin `2.0.21`
- Android Gradle Plugin `8.7.3` (Gradle `8.10.2`)
- Jetpack Compose BOM `2024.12.01` + Material 3
- `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`
- GitHub Actions CI automatically builds `app-debug.apk` on every push

## Build with GitHub Actions
1. Create a new GitHub repository.
2. Upload/drag-and-drop all extracted files from the root of this zip into the repository and commit.
3. Open the **Actions** tab → **Build ClipPaint Studio APK**.
4. Once green, download the **`ClipPaintStudio-debug-apk`** artifact at the bottom of the run summary.
5. Extract `app-debug.apk` and install it on your Android device.
