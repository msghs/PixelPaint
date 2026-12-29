# PixelPaint X (Android)

Native Android rewrite of [msghs/pixx](https://github.com/msghs/pixx) built with **Kotlin** and **Jetpack Compose**, preserving the original dark slate studio interface, `Minecraftia` pixel font, and pixel-art icons.

## Features
- **Drawing & Pixel Tools**: Brush (Pixel-Perfect L-corner filter, circle/square tips, custom brush presets from selection), Eraser, Spray Eraser, Dither Brush (Bayer 4×4), Random Spray, Gradient Dither, Flood Fill, Magic Wand (contiguous/global + tolerance), Eyedropper (plus long-press loupe), Line/Rectangle/Oval/Polygon (two-tone & Aseprite angle snap), Bézier Curve, Rect/Lasso/Point Selection, Move & Flip, Symmetry/Mirror axes, Grid overlay, Crop to Selection, and Fx brushes (Blur, Sharpen, Smudge, Dodge, Burn, Sponge).
- **Layers & Blending**: Multi-layer stack with nested folders, clipping masks, lock/visibility toggles, reordering, merge down, stamp visible, flip/invert, opacity slider, background modes (White/Light/Dark/Transparent), and all 28 blend modes.
- **Color & Palettes**: Aseprite-style Discrete/Smooth color wheel, value bar, tint/shade/tone/alpha strip, HEX/HSV+A inputs, draggable Shading panel (`Shade`, `Lightness`, `Saturation`, `Hue`, `Mix 1-2`), and 7 built-in palettes plus custom palette management and PAL/GPL/HEX/ASE import/export.
- **Filters & Color Modes**: 13 live-preview filters (Blur, Lens Blur, Tilt-Shift, Gaussian Blur, Motion Blur, Contrast, Curves with interactive Hermite editor, Levels, Hue/Saturation, Replace Color, Greyscale, Noise, and Camera Raw Color Mixer) plus RGB, CMYK preview, Grayscale, and Indexed color conversion.
- **Animation & Workspace**: Multi-tab canvas workspace with recent thumbnails, frame-by-frame animation timeline (FPS, hold duration, loop/ping-pong, onion skinning), and zero-permission Storage Access Framework import/export for PNG, JPG, JPEG, WebP, SVG, OpenRaster (`.ora`), and sprite sheets.

## Notes
- Binary PSD, Aseprite (`.aseprite`), and animated GIF encoders/decoders from the Godot version are not yet ported; PNG, JPG, JPEG, WebP, SVG, OpenRaster (`.ora`), and PNG sprite-sheet export are supported.
- Uses DataStore and app-internal storage for settings, custom palettes, brush presets, and recent workspace snapshots.
