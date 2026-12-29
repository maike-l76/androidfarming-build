# Windows Desktop Client

The Windows client lives under desktop/ and is built by .github/workflows/build-windows-desktop.yml.

Target: Windows 10/11 64-bit. Packaging: Electron, bundled Chromium and NSIS installer.

The desktop client has a separate secure local store and browser session partitions. Android encrypted data is not copied automatically because Android Keystore-protected credentials and WebView cookies are device-bound. The first desktop release includes account and saved-page management, independent browser windows, queued multi-window runs and encrypted metadata backup. Android-only services and Auto Clicker are not considered ported until implemented and tested on Windows.
