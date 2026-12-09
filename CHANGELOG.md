# Changelog

Each `## <version>` section becomes the notes of that GitHub release.

## 1.0.5

InstaGlass has been rewritten from scratch. It looks the same, but the bar and the pill now move as one piece and the module does much less work while you use Instagram.

### Fixed
- **The bar no longer jumps** when you switch tabs and scroll right after opening Instagram with its floating bar. InstaGlass no longer touches the layout of Instagram's floating bar, so there's nothing left to fight over.
- **The selected-tab highlight stays inside the capsule** while the bar shrinks on scroll.
- **Light theme** (#5): the capsule was always dark. The theme now comes from Instagram's background instead of the bar's.
- **No flash of Instagram's own bar** when it opens: the glass is set up before the first frame.

### Changed
- The pill and the bar's spring-back run on Android's RenderThread, so they keep moving while Instagram is busy opening a tab. The *Pill on its own thread* and *Bounce on the RenderThread* settings are now a single one: **Animate on the RenderThread**.
- Dragging the pill squashes the bar and the pill much less vertically.
- Lighter on the phone: the glass shows what's behind it without redrawing it every frame, and the hooks that run on every layout are only added when Reels needs them.

### Known issues
- A reel opened from the feed can show black space at the bottom. A fix is in progress.

## 1.0.4

Hotfix for Instagram's new floating tab bar.

### Why this hotfix
Instagram 452 added its own floating tab bar (a pill without blur), switched on per account from Instagram's servers. With it, Instagram lays out the bar differently, and InstaGlass pinned the capsule to the very bottom of the screen, under the gesture bar. InstaGlass now detects Instagram's floating bar and places the capsule where Instagram puts its own. With the classic bar nothing changes.

### Known issues
With Instagram's floating bar, some animations may not work properly yet, mostly during the first seconds after opening Instagram:
- The bar can jump when you switch tabs and scroll right away.
- The selected-tab highlight can stick out of the capsule while the bar shrinks on scroll.

They settle after a few seconds. A fix is in progress.

## 1.0.3

### Fixed
- **Line through the middle of the bar** (#1): with a wide *Lens width* (more than about half the capsule height), the top and bottom lens bands met in the middle and drew a visible line. The lens is now capped at half the shape.

### Changed
- The status card says **"Module enabled"** instead of "Working": the app can tell the module is enabled in LSPosed / Vector, not that it is running inside Instagram.
