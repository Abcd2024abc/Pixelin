# Pixelin

<p align="left">
  <a href="docs/README_CN.md">简体中文</a> ｜ 
  <a href="docs/README_JP.md">日本語</a> ｜ 
  <strong>English</strong>
</p>

---

## Introduction

Pixelin is an Android pixel art editor for drawing, layer management, frame-by-frame animation, and palette editing. The interface is available in Simplified Chinese, English, and Japanese. Built with Kotlin, the app is inspired by [Aseprite](https://github.com/aseprite/aseprite), with interaction flows adapted for mobile devices.

> Pixelin is under active development. Features and the interface may change.

---

## Features

- **Drawing**: Brush, eraser, fill, eyedropper, selection, and move tools, plus line, curve, rectangle, ellipse, and isometric drawing tools.
- **Editing**: Undo/redo, canvas zoom and fit, pixel grid, and multiple display themes.
- **Layers**: Create, duplicate, rename, and merge layers; adjust visibility and opacity; and organize layers into groups.
- **Animation**: Manage frames and frame durations, preview animations, use onion skinning, and add frame tags.
- **Palettes**: Use built-in palettes, edit colors, create custom palettes, or import JASC-PAL, GIMP Palette, hex color lists, and RGB text.
- **Files**: Import PNG, JPEG, and WebP images; save editable projects in Pixelin's native `.pixelin` format; and export PNG images.

Importing Aseprite files and exporting GIFs or sprite sheets are not currently supported.

---

## Build and Run

For a prebuilt version, check this repository's **[Releases](https://github.com/Abcd2024abc/Pixelin/releases)**.

Device requirement: Android 7.0 (API 24) or later.

### Requirements

- Android Studio, or a command-line Gradle environment
- Android SDK: API 37
- JDK 25
- Internet access for the initial download of Gradle, Android plugins, and dependencies

Open the repository root in Android Studio and wait for Gradle sync to finish, then run the `app` configuration. Alternatively, build from the repository root:

```powershell
# Windows: build a Debug APK
.\gradlew.bat :app:assembleDebug

# Run local unit tests
.\gradlew.bat :app:testDebugUnitTest
```

On macOS or Linux, use `./gradlew` instead of `.\gradlew.bat`.

The Debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

The project uses Gradle Wrapper 9.9.2 and Android Gradle Plugin 9.5.1.

---

## Issues and Feature Requests

If you find a bug or have an idea for an improvement, please open an issue in this repository.

## Documentation

- [Tool Documentation](docs/TOOL_DOCS_EN.md)