# Aura Launcher

A minimalist, iOS-inspired Android home screen launcher built with **Kotlin**, **Jetpack Compose**, **Hilt**, **Coroutines/Flow**, and **DataStore**. Designed for generous whitespace, continuous-corner squircle icons, frosted-glass depth, and fluid spring physics.

## Features

- **Minimalist Design & Motion**
  - Light theme default inspired by modern iOS, plus Dark mode, System follow, and Android 12+ Material You dynamic color.
  - Smooth spring animations for icon presses, folder zoom-ins, page swipes, and app drawer transitions.
  - Subtle organic **breathing parallax** and pager-linked wallpaper shift.
- **Squircle Icons & Frosted Glass**
  - Parametric superellipse squircle mask (`SquircleShape`) applied uniformly across adaptive icons, legacy icons, and third-party icon packs.
  - Real GPU-accelerated blur via `RenderEffect` on Android 12+ (API 31+), with a translucent frosted fallback on Android 11 (API 30).
- **Typography (Swappable Font Config)**
  - Bundles **Inter** (SIL OFL) locally in `res/font/inter.ttf` with tight letter-spacing and iOS-inspired hierarchy.
  - Swap to any licensed font in one line via `LAUNCHER_PRIMARY_FONT_FAMILY` in `ui/theme/Type.kt`.
- **Home Screen**
  - Configurable app grid (4–5 columns × 5–7 rows, default `4×6`) with swipeable pages and animated pill page indicator dots.
  - Fixed floating frosted-glass **Dock** (4–5 apps) respecting system navigation bar insets.
  - **Folders** with miniature 2×2 squircle previews, spring zoom-in overlay, inline renaming, and ungrouping.
  - **App Widgets** backed by `AppWidgetHost` / `AppWidgetManager` with inline edit-mode resizing.
  - **Wallpaper Picker** supporting bundled high-resolution art (Aurora, Dusk, Mist), custom photos via zero-permission Android Photo Picker (`PickVisualMedia`), and System/Live wallpapers with Blur, Dim, and Breathing Parallax controls.
  - Context menus on icon long-press (Open, App Info, Pin to Dock, New/Add to Folder, Remove from Home, Hide App, Uninstall) and quick customization sheet on empty-space long-press.
- **App Drawer & Universal Search**
  - Swipe up from Home or tap the floating Search pill to open the frosted drawer.
  - Toggle between **Grid** and **Alphabetical List** views with a tactile **A–Z fast-scroll index**.
  - Universal search surfaces installed **Apps**, **Settings shortcuts**, **Contacts** (with inline `READ_CONTACTS` runtime permission request), and **Web search** fallback.
- **Premium Extras & Privacy**
  - **Icon Pack Support**: discovers ADW/Nova/Apex/GO icon packs and parses `appfilter.xml`.
  - **Hidden Apps & Optional PIN Lock**: 4-digit PIN stored securely as a salted SHA-256 hash (`SecurityHelper`) in DataStore.
  - **Gestures**: swipe down for notification shade, swipe up for app drawer, double-tap empty space to lock screen (via optional `AuraAccessibilityService`).
  - **Settings**: grouped inset list with Appearance, Layout, Gestures, Hidden Apps & Security, and About sections.

## Screenshots

| Home Screen (Light) | App Drawer & Search | Folder Zoom | Settings |
| :---: | :---: | :---: | :---: |
| _Placeholder — add screenshot_ | _Placeholder — add screenshot_ | _Placeholder — add screenshot_ | _Placeholder — add screenshot_ |

## Setup & Build

### Prerequisites
- Android Studio Ladybug / Meerkat or newer
- JDK 11+
- Android SDK 37 (minSdk 30 / Android 11)

### Build from CLI
```bash
git clone <YOUR_REPO_URL>
cd aura-launcher
./gradlew assembleDebug
```

Install onto a connected device or emulator:
```bash
./gradlew installDebug
```

To use Aura as your default home screen:
1. Open **Aura** → **Settings** → **About** → **Set as Default Launcher**.
2. (Optional) Enable **Aura Gesture Actions** in Android **Accessibility Settings** to support instant double-tap screen lock and notification shade expansion.

## Architecture Overview

Aura follows **MVVM + Repository** architecture with unidirectional data flow:

```text
app/src/main/java/com/example/
├── AuraApplication.kt              # @HiltAndroidApp entry point
├── MainActivity.kt                 # Edge-to-edge host, AppWidgetHost lifecycle, root overlays
├── di/
│   └── AppModule.kt                # Hilt singletons (DataStore, Moshi)
├── domain/
│   └── LauncherModels.kt           # Immutable UI & layout models
├── data/
│   ├── AppRepository.kt            # PackageManager queries, icon rendering, live package receiver, widgets
│   ├── IconPackManager.kt          # Third-party icon pack discovery & appfilter.xml parser
│   ├── LauncherPreferencesRepository.kt # DataStore prefs + Moshi JSON layout persistence
│   ├── SearchRepository.kt         # Contacts, Settings shortcuts, and web search
│   └── SecurityHelper.kt           # Salted SHA-256 PIN hashing & constant-time verification
├── service/
│   └── AuraAccessibilityService.kt # Global lock-screen & notification-shade gestures
└── ui/
    ├── theme/                      # Color, Type (Inter), Theme, SquircleShape, GlassModifiers
    ├── viewmodel/                  # LauncherViewModel (StateFlow)
    ├── components/                 # AppIconTile, SquircleIconImage, PageIndicator
    ├── home/                       # HomeScreen, DockBar, FolderOverlay, ContextMenuOverlay, WallpaperLayer, WidgetHostView, EmptySpaceSheet
    ├── drawer/                     # AppDrawerSheet, FastScrollIndex
    └── settings/                   # SettingsScreen, WallpaperPickerSheet, WidgetPickerSheet, PinLockDialog
```

### Why Jetpack Compose?
Jetpack Compose pairs cleanly with declarative `StateFlow` updates, provides spring-based animations out of the box (`spring()`, `AnimatedVisibility`, `HorizontalPager`), simplifies custom continuous-corner clipping (`SquircleShape`) and `RenderEffect` blur (`graphicsLayer`), and eliminates XML boilerplate across overlays and settings screens.

## License

MIT License — replace or update as needed before distribution.
