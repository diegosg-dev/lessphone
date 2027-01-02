# LessPhone Beta Tester Guide

Thanks for testing the **LessPhone Android beta** (`v1.0.0-beta.2`, build `5`, distributed via public GitHub prerelease). This guide covers installation, permissions, device-specific setup, what to test, and how to switch back or share feedback.

> **Beta builds are 100% free and fully unlocked.** There are no trials, subscriptions, or payment prompts in this build.

---

## What LessPhone Is & Privacy Guarantee

LessPhone is a calm, text-only Android home screen and focus tool (Android 8+). It shows your chosen apps as plain words and adds gentle friction—pauses, time limits, blocked hours, and grouped notifications—to apps and feeds that steal your attention.

- **Zero internet access:** LessPhone does **not** request Android's `INTERNET` permission (verified automatically at build time). The app itself cannot send usage stats, settings, crash logs, or personal data off your device.
- **No accounts, no ads, no analytics.**
- **Local storage & Android backup:** Screen time history, active sessions, held notification hashes, and crash logs are stored in `noBackupFilesDir` and stay strictly on your phone (excluded from cloud backups). Your settings file (`prefs.json`—pinned apps, folders, gestures, limits, limited websites, schedules, and allowed contact names) can participate in Android's built-in Google cloud backup or device transfer if you have Android backup enabled, protected by your screen lock (`clientSideEncryption`). Reinstalling LessPhone may therefore restore your backed-up settings.
- **Optional permissions:** Every permission is optional and off by default.
- **Languages:** Bundled in English, Spanish, Portuguese, German, and French (note: non-English translations are still being reviewed by native speakers—feedback is very welcome).

---

## What to Test

### Core Launcher & Focus Limits
- **Home screen & navigation:** Pin up to 10 apps or folders, swipe up to search apps/Android settings/web, swipe left for all apps, hold an app to limit/block/rename/hide it, and hold an empty spot on Home to open **Settings**.
- **Distracting apps (`Settings → Distracting apps`):** Try the **Light**, **Medium**, **Strict**, or **Custom** presets, the pause before opening, "How long?" duration prompt, the thin time-left line at the top of the screen, and **More limits** (shared daily limit, visits per day, adaptive pauses, extra time, weekend rules).
- **Daily limits & Blocked hours:** Per-app daily budgets, scheduled **Blocked hours** (night/work/morning), and **Wait a day to loosen limits**.
- **Screen time (`Settings → Screen time`):** Today's usage, 7-day history, and **Clear history**.
- **Gestures & shortcuts:** Swipes, taps, and bottom bar corners (`Settings → Gestures`).

### Beta / Experimental Features (Please Stress-Test!)
1. **Keep my own home screen (preview)**
   - Available during initial setup or under **Settings → More settings → Keep my own home screen (preview)**.
   - Runs LessPhone's pauses, limits, and screen time alongside your existing launcher. Requires **Accessibility access**.
2. **Short videos (YouTube Shorts & Instagram Reels)**
   - Limits Shorts and Reels independently while keeping the rest of YouTube and Instagram usable (messages, search, subscriptions, full videos).
   - Uses a separate, optional switch called **`LessPhone: short videos`** scoped only to YouTube and Instagram.
3. **Websites in browser tabs**
   - Add websites under **Distracting apps → Add a website** or **Daily limits → Add a website** (e.g., `x.com`, `reddit.com`).
   - Websites you installed to your home screen as apps (PWAs) work like normal apps without the extra websites switch (they still require main **Accessibility access** for pauses/limits from outside LessPhone).
   - For normal browser tabs, website limits depend on both **enabled permissions** (main **Accessibility access** plus the separate **`LessPhone: websites`** switch) and **browser support**.
   - **Supported browsers:** **Chrome** (including Chrome Beta), **Samsung Internet**, **Microsoft Edge**, **Brave**, **Vivaldi**, **Opera**, and **DuckDuckGo**. Other browsers (such as Firefox) are not currently supported for tab-level website detection, and a browser update can temporarily break address-bar detection until LessPhone is updated.
4. **Grouped notifications (*Quiet deliveries*)**
   - Under **Settings → Grouped notifications** (requires **Notification access**).
   - Holds non-urgent notifications until your scheduled arrival times, while letting calls, alarms, timers, and navigation through immediately.
   - **Sign-in / 2FA codes:** LessPhone also tries to let sign-in and verification codes through right away, but detection is **heuristic (best-effort across supported languages, not guaranteed for every message)**. If you are expecting a code, check **Waiting now** or set critical authenticator, banking, or messaging apps to **Right away**.
   - Also powers notification dots beside apps and pausing floating/picture-in-picture videos when time is up.

---

## Installing the APK & Enabling Restricted Settings (Android 13–16)

1. **Install the APK:** Download the signed `v1.0.0-beta.2` APK from the official **public GitHub prerelease** and open it. If Android prompts you, allow **Install unknown apps** for your browser or file manager. (In regions where Play Protect Enhanced Fraud Protection is active, you may see an extra sideload confirmation prompt when installing from a browser.)
2. **Start setup:** Open LessPhone and walk through the **Setup guide** (or open **Settings → More settings → Permissions** later).
3. **Unlock "Restricted settings" for sideloaded APKs:**
   Because this beta APK is installed outside Google Play, Android blocks Accessibility and Notification access switches by default.

   1. Open Android's **Accessibility** settings (via LessPhone's prompt or **Android Settings → Accessibility → Installed apps / Downloaded apps**).
   2. Tap **`LessPhone`** (or **`LessPhone: short videos`** / **`LessPhone: websites`**) and **tap the disabled/greyed-out toggle once**.
      > **Important (Android 14+, Samsung, Xiaomi):** Tapping the greyed-out toggle once triggers Android's *"Restricted setting"* popup. On many devices, the **Allow restricted settings** option in App info will **not** appear until you trigger this popup first. Dismiss the popup.
   3. Open **App info** for LessPhone (tap **App info** in LessPhone's setup screen, or go to **Android Settings → Apps → LessPhone**).
   4. Tap the **⋮ (3-dot menu)** in the top-right corner and choose **Allow restricted settings**, then confirm with your PIN or biometric.
   5. Return to **Accessibility** (and **Notification access**, if you enabled Grouped notifications) and turn the switch **On**.

   *Note on Android 16 Advanced Protection:* If Google's **Advanced Protection** mode is enabled on your phone, Android may keep Accessibility access blocked for sideloaded apps. LessPhone will still pause apps you open directly from LessPhone's home screen.

---

## Device-Specific Setup Notes (Pixel, Samsung, Xiaomi)

Some phones aggressively stop background apps, which can cause time limits or Accessibility services to stop working silently.

### Google Pixel (Stock Android)
- Go to **Settings → More settings → Permissions → Battery use** (or **App info → App battery usage → Allow background usage**) and choose **Unrestricted**.
- Follow the Android 13–16 *Allow restricted settings* steps above.

### Samsung (One UI)
1. **Unrestricted battery:** Open **App info → Battery** and select **Unrestricted**.
2. **Exclude from Deep Sleeping apps:** Open **Android Settings → Battery → Background usage limits**:
   - Tap **Never auto sleeping apps** → **+** → add **LessPhone**.
   - Check **Sleeping apps** and **Deep sleeping apps** and remove LessPhone if it appears there.
3. If the *Restricted setting* menu item is missing in App info, tap the disabled **Accessibility** switch for LessPhone once first, then re-open App info → **⋮**.

### Xiaomi (HyperOS / MIUI)
1. **Autostart:** Open **App info → Autostart** (or **Background autostart**) and turn it **On**.
2. **Battery saver:** Open **App info → Battery saver** and select **No restrictions**.
3. **Background pop-ups:** Open **App info → Other permissions** and allow **Display pop-up windows while running in the background** (and **Display pop-up window** / **Show on Lock screen** if listed) so pause prompts and "Time's up" screens appear reliably over other apps.
4. *(Optional)* If HyperOS still turns off Accessibility services after a few hours, open **Recents**, press and hold LessPhone, and tap the **Lock** icon.

---

## Switching Back or Uninstalling Cleanly

You are never locked into LessPhone. Your apps, icons, and phone data stay untouched.

- **Switch back to your previous home screen (without uninstalling):**
  - From LessPhone: hold an empty spot on Home → **More settings → Permissions → Default home screen** → pick your previous launcher (e.g., Pixel Launcher, One UI Home, System launcher).
  - Or from Android Settings: **Android Settings → Apps → Default apps → Home app** → pick your previous launcher.
  - Want to keep your old home screen *and* LessPhone's limits? Turn on **More settings → Keep my own home screen (preview)**.
- **Uninstall completely:**
  - Uninstall LessPhone via **Android Settings → Apps → LessPhone → Uninstall**.
  - Android immediately restores your default home screen, and all locally stored LessPhone settings, schedules, and screen time records are deleted. (If Android's built-in cloud backup is enabled on your phone, Google Backup may still retain your screen-lock-encrypted `prefs.json` settings copy until cleared or overwritten; screen time history is never backed up to the cloud.)
  - *(Optional)* Before reinstalling or resetting, you can save your settings to a local file via **More settings → Backup → Save to a file** (unencrypted JSON; excludes screen time history).

---

## Sharing Bugs & Feedback

- **Report a bug from the app:**
  1. Open **Settings → More settings → Report a problem**.
  2. Review the exact text—LessPhone sends nothing automatically. It contains only non-personal diagnostics: app version, Android version, device model, home mode, service/permission states, battery optimization state, and the last crash trace (if any).
  3. Tap **Share report** to email it to **[support@lessphone.app](mailto:support@lessphone.app)**, or tap **Copy report** and paste it into an email with a quick note about what happened and what you expected.
- **Interactive browser design test:**
  - Want to try flows safely in a browser or leave structured UI notes? Visit **[https://lessphone-beta.vps.sgdev.es/](https://lessphone-beta.vps.sgdev.es/)**.
- **General feedback & questions:** Email **[support@lessphone.app](mailto:support@lessphone.app)**.

---

## Sharing & License Notice

This beta build is provided for personal, noncommercial testing under the [PolyForm Strict License 1.0.0](../LICENSE.md). You are welcome to point others to the official GitHub prerelease page, but please do not redistribute or mirror the APK elsewhere or publish modified or derivative versions.
