# Texts for Google Play

Drafts. Nothing here has been submitted.

## Listing (English)

**Short description (80 characters at most):** Your apps as words, time limits that work, notifications when you want them.

**Full description:**

LessPhone is a home screen without icons, badges or feeds. Your apps are words, and a few of them can share a folder. The rest is up to you.

HOW LONG?
Pick a level, light to strict, for the apps that distract you. They pause before they open, then LessPhone asks how long, and tells you when time is up. Every number can be changed. Leaving is always the big button. You can also give an app a number of minutes a day, or close it at certain hours. Choose a break when time runs out or allow extra time after a pause. With notification access, LessPhone can ask the app to pause playback.

SHORT VIDEOS
Give YouTube Shorts and Instagram Reels limits of their own, and keep the rest of both apps.

WEBSITES
Pause, limit or block a website like an app, installed or in a browser tab.

QUIET DELIVERIES
Let notifications wait and arrive together, a few times a day. Calls, alarms, navigation and sign-in codes always get through.

YOURS
One calm look, with gestures you can set yourself. No ads, no account, and no internet permission: nothing can leave your phone.

FREE FOR 7 DAYS
Everything is on for a week, without choosing a plan first. After that, pay monthly, yearly or once for good. Without a plan the home screen stays free, and pauses, limits and blocks stop.

LessPhone uses the AccessibilityService API to notice which app is open, so it can ask how long, enforce the limits you set, count time per app, and lock the screen with a double tap. That service cannot read what is on your screen. A second, separate service can be switched on to notice YouTube Shorts and Instagram Reels: it checks whether their player is open, in those two apps only, and reads no text. A third can be switched on for websites: it looks at the address bar of browsers, only while you limit a website, and keeps no addresses. Every access is optional.

## Ficha (español)

**Descripción breve:** Tus apps en palabras, límites de tiempo y notificaciones cuando tú quieras.

## Accessibility declaration

- **Is it an accessibility tool?** No.
- **What it is used for:** app functionality. Detects which app is in front, to show the time prompt the user asked for, enforce limits the user set, and count time on the device; performs the "lock screen", "recents", "notifications" and "quick settings" actions on a user gesture.
- **Second service, "LessPhone: short videos":** declares `canRetrieveWindowContent="true"` with `packageNames` limited to YouTube and Instagram. It looks for the view id of the short video player so that limits the user set apply to it, and performs "back" when the user chooses to leave. It has its own consent page (`ShortsAccessPage`) and is off by default.
- **Third service, "LessPhone: websites":** declares `canRetrieveWindowContent="true"` with `packageNames` limited to the browsers in `core/Sites.kt`. It reads the address bar to see whether a website the user limits is open, keeps nothing else, and goes back, or opens an empty tab, when the user chooses to leave. It has its own consent page (`SitesAccessPage`) and is off by default.
- **Overlay:** the main service draws a thin line over an app while a time the user chose is running. It cannot be touched and can be turned off.
- **What they do not do:** the main service declares `canRetrieveWindowContent="false"`. None performs taps or typing, or gets in the way of uninstalling or switching it off.
- **Video to record:** Settings > More settings > Permissions > Accessibility access; the full text on the consent page; "Not now"; then "Open accessibility settings", switching it on, and the prompt appearing over an app.

## Products

The ids are fixed in `core/Pass.kt` and can never be changed or used again in the Play Console.

| Id | Kind | Set up as |
|---|---|---|
| `lessphone_monthly` | Subscription | one base plan, renews every month |
| `lessphone_yearly` | Subscription | one base plan, renews every year |
| `lessphone_lifetime` | One-time product | bought once |

No free trial or other offer in the Play Console: the seven free days are in the app, for everyone, before anything is chosen. A trial there would add a second week. Prices are only set in the Play Console; the app shows what Google Play says.

To test: upload to internal testing, add the testers under **Licence testing**, and install from the Play Store link. A file installed by hand cannot buy anything. Try each plan, cancelling one, a payment that is declined, and restoring on a second phone. To see the end of the free week, move the phone's date forward.

## Data safety form

No data collected. No data shared. The app has no internet permission. Still to check when filling it in: what the form asks about purchases, which are made in the Google Play app.
