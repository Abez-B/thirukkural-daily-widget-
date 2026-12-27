<div align="center">

<img src="fastlane/metadata/android/en-US/images/newicon.png" alt="Thirukkural Daily Widget" width="100" />

# Thirukkural Daily Widget

**A minimal, cross-platform daily Thirukkural widget.**  
One Kural. Every day. All 1,330 couplets rendered cleanly.

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://github.com/Abez-B/thirukkural-daily-widget-/blob/main/LICENSE)
[![F-Droid](https://img.shields.io/f-droid/v/com.abezb.thirukuraldaily.svg?logo=f-droid)](https://f-droid.org/packages/com.abezb.thirukuraldaily/)
[![GitHub Release](https://img.shields.io/github/v/release/Abez-B/thirukkural-daily-widget-)](https://github.com/Abez-B/thirukkural-daily-widget-/releases)
[![GitHub Stars](https://img.shields.io/github/stars/Abez-B/thirukkural-daily-widget-?style=flat)](https://github.com/Abez-B/thirukkural-daily-widget-/stargazers)

</div>

---

<div align="center">
  <img src="banner.png" alt="Thirukkural Daily Widget Banner" width="100%" />
</div>

---

## Screenshots

<table>
  <tr>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1-main_widget_view.jpg" width="200"/><br/><sub><b>Widget View</b></sub></td>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2-widget_customization.jpg" width="200"/><br/><sub><b>Customization</b></sub></td>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3-multiple_widget_sizes.jpg" width="200"/><br/><sub><b>Explore All Kurals</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4-android_usage.jpg" width="200"/><br/><sub><b>Android</b></sub></td>
    <td align="center"><img src="screenshots/windows-kural.png" width="200"/><br/><sub><b>Desktop / Windows</b></sub></td>
    <td align="center"><img src="screenshots/linux-kural.jpg" width="200"/><br/><sub><b>Linux</b></sub></td>
  </tr>
</table>

---

## Features

- **Daily Kural**: Cycles through all 1,330 Kurals over 1,330 days using date math. No repeats and no internet required.
- **Browse All 1,330 Kurals**: Explore hierarchically by Paal, Adhigaram, and Kural, or search by Kural number, Tamil text, or English translation.
- **Strict 2-Line Format**: Every couplet is rendered in its classical 2-line structure (4 seers on line 1, 3 seers on line 2) with uniform font sizing.
- **Random Kural**: Tap the shuffle button to explore any Kural, with persistent back-navigation history.
- **Offline First**: Works without an internet connection. No cloud, no trackers, no analytics.
- **Deep Customization**: 8 themes (Ink, AMOLED, Parchment, Stone, Palm Leaf, Ghost, Paper, and Sakura), 25+ Tamil fonts, 6 English fonts, and separate font size sliders for Kural and explanation.
- **Multiple Widget Sizes**: 4x3 and 4x4 home-screen widgets with adjustable height and justified explanations.
- **Expert Commentary**: Includes Kalaingar Urai, Parimezhalagar, M. Varadharajanar, Solomon Pappaiya, and English translations.
- **Battery Friendly**: No background service or wake-locks.
- **Open Source**: No ads, no telemetry, MIT licensed.

---

## Platforms

| Platform | Status | Notes |
|---|---|---|
| **Android** | Stable | Home screen widget with full customization and offline browser |
| **Linux (Wayland)** | Stable | `eww` widget for Hyprland / Sway |
| **Linux (X11)** | Stable | `conky` widget fallback |
| **Windows** | Stable | Rainmeter skin |

---

## Installation

### Android

<a href="https://f-droid.org/packages/com.abezb.thirukuraldaily/">
  <img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">
</a>

Or download the latest APK from the [GitHub Releases](https://github.com/Abez-B/thirukkural-daily-widget-/releases) page.

**Setup:**
1. Install the APK.
2. Long-press an empty spot on your home screen -> **Widgets** (or hold the preview inside the app).
3. Find **Thirukkural Daily** (4x3 or 4x4) and place it on your screen.
4. Tap the widget to open the app and customize your theme, fonts, and commentary.

---

### Linux (Eww / Wayland)

```bash
git clone https://github.com/Abez-B/thirukkural-daily-widget-.git
cd thirukkural-daily-widget-
./install.sh
```

**Requirements:** `python3`, [`eww`](https://github.com/elkowar/eww)

After installing:
```bash
eww daemon && eww open kural
```

> **Hyprland tip:** Add `exec-once = eww daemon && eww open kural` to your `hyprland.conf` to launch on boot.

---

### Linux (Conky / X11)

`conky_minimal.conf` uses `kural_flashcard.py` (with Catppuccin colors, strict 2-line 4+3 seer formatting, bottom-right placement, and 60s midnight refresh):

**Requirements:** `python3`, `conky`, and the bundled `Kabilar.ttf` (`TAU-Kabilar`) font.

```bash
# 1. Install the Tamil font (if not already installed)
mkdir -p ~/.local/share/fonts && cp Kabilar.ttf ~/.local/share/fonts/ && fc-cache -fv

# 2. Ensure kural_flashcard.py points to your thirukural.db & kural_cycle.json (default: ~/Projects/kural_widget)
mkdir -p ~/Projects/kural_widget
cp kural_flashcard.py thirukural.db kural_cycle.json ~/Projects/kural_widget/ 2>/dev/null || \
  cp kural_flashcard.py android/app/src/main/assets/thirukural.db kural_cycle.json ~/Projects/kural_widget/

# 3. Launch Conky
conky -c conky_minimal.conf &
```

> **Tip:** Add `conky -c /path/to/conky_minimal.conf &` to your `~/.xinitrc` or desktop autostart to launch on login.

---

### Windows (Rainmeter)

1. Install [Rainmeter](https://www.rainmeter.net/).
2. Download the `.rmskin` from [Releases](https://github.com/Abez-B/thirukkural-daily-widget-/releases).
3. Double-click to install and activate the skin.

---

## Contributing

Contributions are welcome:

- [Report a bug](https://github.com/Abez-B/thirukkural-daily-widget-/issues)
- [Request a feature](https://github.com/Abez-B/thirukkural-daily-widget-/issues/new?template=feature_request.md)
- [Submit a Pull Request](https://github.com/Abez-B/thirukkural-daily-widget-/pulls)

Please follow the existing project architecture and keep changes minimal and maintainable.

---

## License

This project is licensed under the **MIT License**.  
See the [LICENSE](LICENSE) file for details.

---

<div align="center">
  Made by <a href="https://bharath.is-cool.dev/">Bharath</a>
</div>
