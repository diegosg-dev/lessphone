# LessPhone Beta Plan

Approved scope, distribution, security, and release plan for the LessPhone beta.

## 1. Distribution Stages

- **Stage 1 — Private Beta**
  - Direct signed Android APK published via GitHub Releases.
  - Updated hosted interactive design test at `https://lessphone-beta.vps.sgdev.es`.
  - Accompanied by a **Tester Guide** covering:
    - Sideloading and Android *Restricted Settings* (enabling Accessibility for sideloaded APKs).
    - OEM battery-optimization / background-execution tweaks (especially Samsung and Xiaomi).
    - How to revert to the previous default home screen / launcher at any time.
- **Stage 2 — Wider Beta**
  - Google Play Closed Testing track.
  - Requires completing the Play Console Accessibility API declaration and submitting the prominent-disclosure walkthrough video (see [store.md](store.md)).

## 2. Feature Scope

- Deliverables: Android beta APK and refreshed hosted web design test.
- Keep the following beta/experimental features enabled for real-device validation:
  - `Keep my own home screen` (companion mode alongside another launcher).
  - YouTube Shorts and Instagram Reels limits.
  - Website limits (with clear unsupported-browser warnings).
  - Notification batching (*Quiet deliveries*).

## 3. Pricing, Website & Policy

- **Pricing:** Beta is 100% free and fully unlocked. Google Play Billing and trial logic are deferred until post-beta.
- **Website & Privacy Policy:** Align the public website copy and privacy policy so they accurately reflect both the beta Android app (offline, no internet permission) and the hosted web design test (`lessphone-beta.vps.sgdev.es`).

## 4. Feedback, Diagnostics & Versioning

- **Hosted Feedback Security (`lessphone-beta.vps.sgdev.es`):**
  - Lock down `GET /feedback`, `GET /api/feedback`, and `DELETE /api/feedback/:id` behind admin authentication configured via `FEEDBACK_ADMIN_TOKEN` (fail-closed when unset).
  - Keep `POST /api/feedback` open for testers with write-only ownership (server-issued `id` + per-submission `editToken`), strict payload validation/bounds, a cap on total stored entries, and bounded per-IP rate limiting.
- **In-App Problem Reporting:**
  - Route "Report a problem" to `support@lessphone.app` with a clipboard copy fallback.
  - Attach non-PII diagnostics only (active service state, permission status, OEM/device/Android version info).
- **Versioning & Release Artifacts:**
  - Version beta builds as `1.0.0-beta.2` with a bumped `versionCode`.
  - Archive the R8 `mapping.txt` alongside each release for stack-trace deobfuscation.
  - Surface build version, privacy policy link, and support contact (`support@lessphone.app`) on the in-app `About` screen.

## 5. Cohort, Locales & Sharing Terms

- **Device Priority:** Validate on Pixel, Samsung, and Xiaomi devices first.
- **Locales:** Keep all 5 bundled locales (`en`, `es`, `pt`, `de`, `fr`), noting that non-English translations still need native-speaker review.
- **Sharing Notice:** Include a brief non-redistribution beta notice aligned with the [PolyForm Strict License 1.0.0](../LICENSE.md) (personal/noncommercial testing only; no redistribution or derivative works).
