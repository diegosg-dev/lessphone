# LessPhone Beta Plan

Approved scope, distribution, security, and release plan for the LessPhone beta.

## 1. Distribution Stages

- **Stage 1 — Public GitHub Prerelease Beta**
  - Direct signed Android APK published as a **public GitHub prerelease** (with the PolyForm Strict non-redistribution notice clearly attached).
  - Updated hosted interactive design test at `https://lessphone-beta.vps.sgdev.es`.
  - Accompanied by a **Tester Guide** covering:
    - Sideloading, Play Protect Enhanced Fraud Protection warnings, and Android *Restricted Settings* (enabling Accessibility for sideloaded APKs).
    - OEM battery-optimization / background-execution tweaks (especially Samsung and Xiaomi).
    - How to revert to the previous default home screen / launcher at any time.
- **Stage 2 — Wider Beta**
  - Google Play Closed Testing track (requires at least **12 opted-in testers continuously for 14 days** before production access).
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

### Stage 1 Pre-Build & Pre-Release Gates (Public GitHub Prerelease APK)

All items below must pass before cutting the final Stage 1 APK and publishing the public GitHub prerelease:

- [ ] **Support inbox pre-APK-build gate (`support@lessphone.app`):** Configure MX/SMTP records for `support@lessphone.app` *before* building the final APK, send an external test email, and verify inbound delivery and outbound reply routing work cleanly.
- [ ] **Public GitHub prerelease & license notice:** Publish the signed APK as a **public GitHub prerelease** with a prominent PolyForm Strict 1.0.0 non-redistribution notice (personal, noncommercial testing only; do not mirror or redistribute the APK or ship derivative builds).
- [ ] **Android Developer Verification:** Register package `app.lessphone` and its release signing key in Android Developer Verification (active in Brazil, Indonesia, Singapore, and Thailand, and expanding globally in 2027) so sideloaded installs are not blocked in covered regions.
- [ ] **Play Protect Enhanced Fraud Protection & browser-sideload test:** Check testers' countries for Play Protect Enhanced Fraud Protection coverage and verify a real **browser-sideloaded install** (not just `adb install`) on Android 13–16 to confirm exact warning prompts and the Restricted Settings unlock flow match [beta-tester-guide.md](beta-tester-guide.md).
- [ ] **Artifact integrity verification:** Verify the release APK signature (`apksigner verify`), signing certificate SHA-256 fingerprint, and APK SHA-256 checksum (publish the SHA-256 checksum in the GitHub prerelease notes).
- [ ] **Signing key backup & Play App Signing key strategy:** Confirm an offline, encrypted backup of the release keystore exists and decide the **Google Play App Signing key strategy** *before* Stage 1 grows (either enroll the same release key into Play App Signing so Stage 1 APK testers can upgrade seamlessly to Stage 2 Play builds without uninstalling and losing local screen-time history in `noBackupFilesDir`, or explicitly document and warn testers if a reinstall will be required).
- [ ] **Upgrade migration test (build 4 → build 5):** Install `1.0.0-beta.2` (`versionCode=5`) over an existing build `4` installation and verify `prefs.json` and screen-time history survive intact with no crashes or reset.
- [ ] **Release archive bundle:** Archive the exact signed APK, its matching R8 `mapping.txt`, and the exact Git commit SHA together in one immutable release folder/artifact.
- [ ] **Hosted beta data backup:** Back up `/data/feedback.json` on `lessphone-beta` before redeploying and confirm `/data` volume persistence across rebuilds.
- [ ] **Hosted admin auth verification:** Configure `FEEDBACK_ADMIN_TOKEN` on `lessphone-beta` and verify `/feedback` and `/api/feedback` reject unauthenticated requests (`401`) and accept valid admin credentials (`200`).
- [ ] **Hosted browser feedback smoke test:** On the live `lessphone-beta.vps.sgdev.es` deployment, verify the full browser lifecycle in a real browser: autosave/submit note → reload page and confirm draft & session persist → edit note (verify `200` update, not duplicate entry) → admin-delete or revoke session and confirm `403` stops silent re-upload across reload → clear & delete notes (both normal `200` delete and `403` honest warning).
- [ ] **Real-device safety smoke test checklist:**
  - [ ] Set LessPhone as default home screen and revert to the previous stock launcher cleanly.
  - [ ] Open Recents repeatedly with zero pause/block friction or navigation loops.
  - [ ] Reboot the device and verify launcher, permissions, and limits recover cleanly.
  - [ ] Deny Accessibility during setup and later revoke it mid-session — confirm graceful degradation with no crash or lockout.
  - [ ] Verify incoming/active calls (Phone & WhatsApp), alarms, and emergency dialer/UI are never blocked even when apps are paused or blocked.
  - [ ] Uninstall LessPhone cleanly and confirm Android restores the stock home screen automatically.

### Hotfix & Rollback Procedure (Android Blocks Downgrades)

Android rejects installing a lower `versionCode` over a newer build without uninstalling (which wipes local screen-time history). If a Stage 1 release introduces a critical regression or broken experimental feature:

1. **Triage & alert testers immediately:** Post a warning on the GitHub prerelease (and email/message affected testers) explaining how to switch off the affected optional service (`LessPhone: short videos`, `LessPhone: websites`, or Notification access) or revert default home via Android Settings without uninstalling.
2. **Ship a higher-`versionCode` hotfix:** Revert or feature-disable the offending behavior on the release branch, bump `lessphone.versionCode` (e.g., `5` → `6`, `1.0.0-beta.2` → `1.0.0-beta.3`), sign with the same keystore, archive the new `mapping.txt`, and publish the hotfix prerelease.
3. **Mark the broken prerelease:** Edit the broken prerelease notes to link directly to the higher-`versionCode` hotfix and remove or clearly flag the broken APK asset.

### Stage 1 Exit Gates (Required Before Stage 2)

- [ ] **Numeric soak thresholds & device matrix:** At least **12 active testers** (at least **2 each on Pixel, Samsung, and Xiaomi**, plus **Android 8/9** smoke-test coverage) completing at least **14 continuous days** of daily use.
- [ ] **Zero critical regressions:** **0** unresolved lockout bugs, **0** crash loops, **0** user data loss bugs, and **0** unaddressed P0/P1 reports across all core flows.
- [ ] **Lockout response SLA:** Named triage owner acknowledges any lockout or phone-usability report within **12 hours** and publishes either mitigation steps or a higher-`versionCode` hotfix within **24 hours**.
- [ ] **Dual-mode evidence:** Real-device test evidence recorded for both **default launcher mode** and **`Keep my own home screen` (beside-home) mode**.
- [ ] **Experimental feature rollback readiness:** Verified ability to ship a higher-`versionCode` hotfix disabling Shorts & Reels detection, Website tab detection, Notification batching, or `Keep my own home screen` if OEM or third-party app updates break them.
- [ ] **Named feedback triage owner:** Assign a named owner responsible for reviewing `support@lessphone.app` and `lessphone-beta` feedback submissions, triaging severity, and tracking fixes.

### Stage 2 Gates (Google Play Closed Testing)

- [ ] **Play Console 12-tester / 14-day closed test:** Enroll at least **12 opted-in testers** continuously for **14 days** on the Google Play Closed Testing track before applying for production access, using the Play App Signing key strategy decided before Stage 1 expanded.
- [ ] **Accessibility disclosure video (all 3 services):** Record and verify the Play Console prominent-disclosure walkthrough video covering `LessPhone`, `LessPhone: short videos`, and `LessPhone: websites` — showing each separate in-app disclosure, explicit refusal (`Not now`) path, and actual on-device behavior when enabled.
- [ ] **Policy & store reconciliation:** Reconcile the Play Console Data safety form, Play Store listing ([store.md](store.md)), and published Privacy Policy ([website/privacy/index.html](../website/privacy/index.html)) so every claim and permission matches the shipped binary.
- [ ] **Signed AAB & Play signing check:** Build and verify the release `.aab` against Google Play App Signing requirements and confirm `checkReleasePrivacy` passes with zero unapproved permissions.
- [ ] **Billing kept deferred:** Confirm Stage 2 builds remain 100% free and unlocked with no Google Play Billing or trial logic shipped until post-beta.
