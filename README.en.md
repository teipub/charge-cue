# ChargeCue

[한국어](README.md) | **English**

A desktop app that shows the battery levels of your Bluetooth devices (headsets, mice, keyboards, and more) in the system tray / menu bar, and notifies you when a device needs charging or has finished charging. (Kotlin Multiplatform + Compose Desktop)

The UI is available in Korean and English and follows your system language.

## Installation

Download the file for your OS from [Releases](../../releases/latest) and install it.

| OS | File |
| --- | --- |
| macOS (Apple Silicon only) | `ChargeCue-<version>-arm64.dmg` |
| Windows | `ChargeCue-<version>-x64.msi` |
| Linux (Debian/Ubuntu) | `charge-cue_<version>_amd64.deb` |

### macOS: unsigned app
The app is not signed or notarized, so Gatekeeper may block it the first time you open it.
Right-click ChargeCue in `/Applications` and choose **Open**, or run the following command in Terminal.

```sh
xattr -dr com.apple.quarantine /Applications/ChargeCue.app
```

### Windows: unsigned installer
The installer has no code signature, so you may see warnings when downloading and installing it. The file itself is fine.

1. **Download blocked** (Edge: "… isn't commonly downloaded")
   - Click **`…` → Keep** next to the warning.
   - If another warning appears, choose **Show more → Keep anyway**.
2. **Installation blocked** (the blue "Windows protected your PC" dialog)
   - Choose **More info → Run anyway**.

You only need to do this once, on the first install.

### Linux: tray and battery notes
- GNOME does not show tray icons by default. You need the AppIndicator extension (e.g. `gnome-shell-extension-appindicator`).
- To read battery levels of headsets and similar devices through BlueZ, you may need `Experimental = true` in `/etc/bluetooth/main.conf` (restart the `bluetooth` service afterwards).

## Development

```sh
./gradlew :desktopApp:run        # Run the app
./gradlew :shared:jvmTest        # Run tests
./gradlew :shared:probe          # Run the battery collection probe once
./gradlew :shared:probe -PprobeArgs="--watch"        # Watch for changes
./gradlew :shared:probe -PprobeArgs="--dump <dir>"   # Dump raw data
```

Packaging only works on the matching OS: `./gradlew :desktopApp:packageDmg|packageMsi|packageDeb` (set the version with `-PappVersion=1.0.7`; defaults to `<appVersionBase>.0`).

## Releases

Pushing to `main` makes GitHub Actions run tests and builds on all three OSes. If they all succeed, a release is created automatically with the tag `v<appVersionBase>.<run_number>`. If any of them fails, no release is created. Pushes that only change documentation are skipped. To bump the major/minor version, edit `appVersionBase` in `gradle.properties`. See chapter 9 of [docs/PRD.md](docs/PRD.md) (Korean) for details.

## License

[MIT](LICENSE)
