# EX.IGNOTO Connect — Preview 1

Native Android NFC readiness radar and read-only NFC URL sharing, offline QR and native link sharing. This first public preview (Android version 0.3.1-preview) uses a generic sample identity and https://example.org/ only. Editable profiles and user-generated QR are future features. No real identity information is bundled. No internet permission or external application libraries.

## Release status

The preview APK was built, signed and installed on a physical Android device. Its generic identity card and active radar were confirmed visually. End-to-end NFC and QR interoperability testing remains pending. This repository begins with a clean source snapshot, not the earlier development history.

## Build

Windows PowerShell, JDK 17, Android SDK API 36, Build Tools 36.0.0. Adjust SDK/JDK paths in build.ps1 for your environment.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -PreviewRelease
```

The preview signing key is generated outside this project in LocalAppData under EXIGNOTO-Signing. Choose a strong unique password at the keytool prompts, keep the key and password private and backed up, and never upload them. Distribute only the resulting verified APK after testing. Preview signing is different from the local development key; Android will not install it over a differently signed existing copy. Use a separate test device or remove the old prototype only if you accept the loss of its local data.

## Test

Verify standby/active radar, NFC read with a compatible receiving phone, QR decoding, share/copy and background deactivation. Broader device interoperability is unverified. This is a demo, not a universal identity app or app-store release.

EX.IGNOTO — Engineering beyond the known.
