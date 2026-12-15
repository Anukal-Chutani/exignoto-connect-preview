# EX.IGNOTO Connect — Preview 2.5.1 (development candidate)

## Preview 2.5.1 — Elastic Refresh

The Home content follows the downward gesture with increasing resistance. The indicator grows and fades in; a light haptic tick signals the refresh threshold. Releasing below the threshold cancels and returns the content to its resting position. Releasing past the threshold holds the content down during the opted-in favicon lookup, then animates it back. Physical gesture testing is pending.

## Preview 2.5 — Refresh & Icon Improvements

Pull down from the top of Home and release to retry the website icon lookup. Fetch website icon when saving must be enabled. The existing cached icon remains if the retry fails. Removed the white icon backing and enlarged the artwork within the existing frame. Direct icon lookup now accepts limited HTTPS redirects between a host and its www alias, reads a bounded prefix of large HTML pages, and decodes common uncompressed 24/32-bit ICO entries. No external favicon proxy. SVG and unrelated cross-domain icons remain unsupported. Test Google, X, the portfolio, offline behavior, and refresh gestures on a physical phone before publishing.

## Website icons

The profile card shows a themed globe by default. Enable Fetch website icon when saving in Edit profile to opt into a direct HTTPS favicon lookup. Supported raster and ICO icons from the website or its www alias can be cached locally; SVG, unrelated cross-origin resources and unsupported formats fall back to the globe. A failed lookup does not prove that a website lacks a favicon. The notice can be hidden per website and restored in Privacy. Switching website origin clears the icon and hidden notice. The app requests Internet permission for this optional lookup; no third-party favicon proxy, account or analytics. Sharing still works offline. A favicon is not proof of website identity or safety. Physical lookup and UI testing are pending.

## Side navigation

Tap the menu in the top-left of Home or QR. Working actions include Home, Edit profile, QR, Copy and Share, Appearance, Privacy and NFC confirmation, Device compatibility, NFC settings, and Help & about. Opening the drawer stops active NFC sharing. Multiple profiles and scanning tools remain planned.

An offline Android link-sharing utility. Edit a display name and website, then share the same URL through read-only NFC Type 4 NDEF, a dynamically generated black-and-white QR code, Android Share or clipboard.

## Preview 2.2 QA candidate

Tappable profile card, remembered NFC confirmation for the exact saved URL, five persistent appearance themes, and pixel-aligned QR rendering. The side menu was absent in 2.2 and added in 2.3. The 60-second manually activated NFC session and URL validation remain in place.

## Preview 2.1 UI

Branded dark dialogs, rounded input fields, a shorter NFC confirmation, live countdown and an updated QR card. Save the standard QR as PNG through the Android system file picker; no broad storage permission is required. Cloud builds use the separate `io.exignoto.connect.preview251` package and a disposable test signing key, not the public release key. The previous Preview 1 and 2 test installs can remain installed. Each disposable-key rebuild is not upgrade-compatible with the previous build of the same test package.

## Safety and privacy

- Only HTTPS domain URLs with optional paths; maximum 240 ASCII characters. No IP literals, local-looking domains, credentials, ports, query strings, fragments or punycode labels.
- No URL reputation verification, DNS lookup or ownership verification. A valid HTTPS URL can still be malicious. Do not use the app to impersonate, deceive or distribute harmful content; recipients should check destinations.
- The complete destination is visible on the card and QR page. NFC requires explicit confirmation and expires after 60 seconds or when the app leaves the foreground.
- Profiles remain in private local preferences. No accounts, analytics, payment emulation, writable NFC records or app-managed redirects. Internet permission is used for optional direct favicon lookup only.
- QR creation uses ZXing Core 3.5.3 (Apache-2.0). This dependency is downloaded from Maven Central by the build script; upstream attribution and license are included in APK assets. No dependency is fetched at app runtime.

## Build and test

Windows PowerShell, JDK 17, Android API 36 and Build Tools 36.0.0. Adjust SDK/JDK paths in build.ps1 as necessary. Build downloads the pinned QR library and license on first use and runs TagTest and LinkTest before signing.

```powershell
powershell -NoProfile -File .\build.ps1
```

The debug APK uses a different signing identity than the public Preview 1 APK. Use a separate test device if possible; don't uninstall an existing app without accepting local data loss. For a release-signed test build use the existing preview signing key with the -PreviewRelease flag. Never upload the key or its password.

## Release gate

This branch is an unverified development candidate, not a published release. Before publishing: compile and pass the included tests, install on Android, confirm save/reset persistence, scan QR on another device and verify NFC returns exactly the displayed URL, check background deactivation and the 60-second limit, confirm invalid URL rejection and test device compatibility. Review library distribution notices and final APK size.

EX.IGNOTO — Engineering beyond the known. Build. Ship. Evolve.
