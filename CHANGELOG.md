# Preview 2.4 — website icon candidate

- Optional website favicon lookup on profile save.
- Theme-colored globe fallback and local icon cache.
- Dismissible per-site notice; restore notices and clear cache in Privacy.
- Direct HTTPS, same-origin lookup, bounded requests and image decoding. Internet permission added for opt-in lookup.
- Existing sharing and menu features retained. Physical testing pending.

# Preview 2.3 — navigation candidate

- Left-side navigation menu on Home and QR screens.
- Direct appearance controls, privacy controls, device compatibility checks and help.
- Existing Preview 2.2 features retained; opening the menu stops NFC sharing.
- Multiple profiles and scanning tools remain planned.

# Preview 2.2 — QA candidate

- Tap the profile card to edit.
- Remember NFC confirmation for the exact URL; reset when URL changes.
- Five persistent app themes.
- Compact pixel-aligned QR rendering.
- Side navigation and additional utilities are planned, not included.

# Preview 2.1 — UI development candidate

- EX.IGNOTO-styled profile and NFC confirmation dialogs.
- Rounded fields, clearer safety copy and real session countdown.
- Smaller branded QR card; preserved standard black-and-white QR and quiet zone.
- Save QR as PNG via the system file picker.

# Preview 2 — development candidate

- Editable local display name and HTTPS website.
- Dynamic QR with a standard quiet zone; same URL for NFC, share and copy.
- Read-only, explicitly activated NFC sessions with a 60-second limit.
- Conservative URL syntax checks and full destination visibility; no safety certification.
- Added protocol and QR round-trip tests; physical-device testing pending.

# Changelog

## Preview 1 — 0.3.1-preview

- First public-preview source snapshot.
- Native Android interface with animated NFC readiness radar.
- Read-only NFC URL sharing and two offline QR modes for https://example.org/.
- Generic demo identity; editable profiles are not implemented.
- Separate preview-release signing key.
- APK built, signed and installed on a physical Android device; active radar and demo identity confirmed visually.
- Full NFC/QR interoperability and public binary release remain pending.
