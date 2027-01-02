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

## 6. Release Gates

### Stage 1 Pre-Invite Gates (Private APK Beta)

All items below must pass before sending APK links to external testers:

- [ ] **Access-controlled APK sharing:** Distribute the signed APK via an access-controlled channel (private GitHub Release or direct invite link), not an open public URL.
- [ ] **Artifact integrity verification:** Verify the release APK signature (`apksigner verify`), signing certificate SHA-256 fingerprint, and APK SHA-256 checksum.
- [ ] **Signing key backup & Play compatibility plan:** Confirm an offline, encrypted backup of the release keystore exists and document the key-continuity / Google Play App Signing plan for `applicationId=app.lessphone` so Stage 1 testers can upgrade cleanly or migrate smoothly to Stage 2.
- [ ] **Upgrade migration test (build 4 → build 5):** Install `1.0.0-beta.2` (`versionCode=5`) over an existing build `4` installation and verify `prefs.json` and screen-time history survive intact with no crashes or reset.
- [ ] **Release archive bundle:** Archive the exact signed APK, its matching R8 `mapping.txt`, and the exact Git commit SHA together in one immutable release folder/artifact.
- [ ] **Support inbox check:** Send an external test email to `support@lessphone.app` and confirm delivery and reply routing work.
- [ ] **Hosted beta data backup:** Back up `/data/feedback.json` on `lessphone-beta` before redeploying and confirm `/data` volume persistence across rebuilds.
- [ ] **Hosted admin auth verification:** Configure `FEEDBACK_ADMIN_TOKEN` on `lessphone-beta` and verify `/feedback` and `/api/feedback` reject unauthenticated requests (`401`) and accept valid admin credentials (`200`).
- [ ] **Real-device safety smoke test checklist:**
  - [ ] Set LessPhone as default home screen and revert to the previous stock launcher cleanly.
  - [ ] Open Recents repeatedly with zero pause/block friction or navigation loops.
  - [ ] Reboot the device and verify launcher, permissions, and limits recover cleanly.
  - [ ] Deny Accessibility during setup and later revoke it mid-session — confirm graceful degradation with no crash or lockout.
  - [ ] Verify incoming/active calls (Phone & WhatsApp), alarms, and emergency dialer/UI are never blocked even when apps are paused or blocked.
  - [ ] Uninstall LessPhone cleanly and confirm Android restores the stock home screen automatically.

### Stage 1 Exit Gates (Required Before Stage 2)

- [ ] **Soak duration & device matrix:** At least **2 weeks of daily use** across priority devices (**Pixel**, **Samsung**, and **Xiaomi**) plus **Android 8/9** smoke-test coverage.
- [ ] **Zero critical regressions:** Zero unresolved lockout bugs, crash loops, or user data loss issues.
- [ ] **Dual-mode evidence:** Real-device test evidence recorded for both **default launcher mode** and **`Keep my own home screen` (beside-home) mode**.
- [ ] **Experimental feature rollback plan:** Documented procedure to disable or ship a quick fix turning off Shorts & Reels detection, Website tab detection, Notification batching, or `Keep my own home screen` if OEM or third-party app updates break them.
- [ ] **Named feedback triage owner:** Assign a named owner responsible for reviewing `support@lessphone.app` and `lessphone-beta` feedback submissions, triaging severity, and tracking fixes.

### Stage 2 Gates (Google Play Closed Testing)

- [ ] **Accessibility disclosure video (all 3 services):** Record and verify the Play Console prominent-disclosure walkthrough video covering `LessPhone`, `LessPhone: short videos`, and `LessPhone: websites` — showing each separate in-app disclosure, explicit refusal (`Not now`) path, and actual on-device behavior when enabled.
- [ ] **Policy & store reconciliation:** Reconcile the Play Console Data safety form, Play Store listing ([store.md](store.md)), and published Privacy Policy ([website/privacy/index.html](../website/privacy/index.html)) so every claim and permission matches the shipped binary.
- [ ] **Signed AAB & Play signing check:** Build and verify the release `.aab` against Google Play App Signing requirements and confirm `checkReleasePrivacy` passes with zero unapproved permissions.
- [ ] **Billing kept deferred:** Confirm Stage 2 builds remain 100% free and unlocked with no Google Play Billing or trial logic shipped until post-beta.
