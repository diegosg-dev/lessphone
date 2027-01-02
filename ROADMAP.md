# Roadmap

One promise: **you decide when your phone gets your attention.** Everything serves that, or stays out.

## 1.0: the whole promise, small

| | Status |
|---|---|
| "How long?" with one tap, and an easy way out | built |
| Minutes a day per app | built |
| One daily limit for all distracting apps together | built |
| Visits a day, other limits on weekends, a pause that grows with each visit | built, needs device testing |
| A day that starts later than midnight | built |
| Optional delayed opening with short sessions and custom minutes | built |
| Mandatory breaks up to four hours, adjustable extensions with a daily count per app | built, needs device testing |
| Optional adaptive pauses based on visits, screen time and extensions | built, needs device testing |
| Picture-in-picture settings and playback pause requests | needs device testing |
| Closed hours: weekly times when chosen apps stay shut | built |
| Shorts and Reels with limits of their own, behind a separate optional access | built, untested on a real phone |
| Websites in browser tabs with limits of their own, behind a separate optional access | built, browser-dependent — needs device testing across supported browsers |
| Quiet deliveries, with calls and alarms always let through and best-effort sign-in code detection | built |
| Block all distracting apps at once, for a while | built |
| Calls in a paused or blocked app get through | built, needs device testing |
| A guided first start, step by step, that can be taken again | built |
| Looser limits can wait a day | built |
| Today and the last seven days, counted on the phone | built |
| App shortcuts, "Add to home screen", phone settings in search, torch | built |
| Folders on home, and the next alarm under the date | built |
| Backup and restore to a file | built |
| Android 8 and later, tablets, foldables | built |
| English, Spanish, Portuguese, German and French | built, translations need a native reader |
| Pauses and limits beside another home screen | preview, needs device testing with other launchers |
| Hosted interactive web beta & secured feedback operations (`lessphone-beta`) | built, needs production verification & feedback triage |
| Beta release readiness (signed APK, R8 mapping archive, upgrade & safety smoke gates) | in progress (see `docs/beta-plan.md`) |
| Two weeks of daily use on real Samsung, Pixel and Xiaomi phones (plus Android 8/9 smoke test) | open |

## Later, if people ask

- A widget page
- A circular countdown for adaptive pauses

## Not planned

- Anything that needs the internet permission: accounts, sync, analytics, ads
- Reading general screen content, messages, or page text. The optional short video switch only checks whether the Shorts or Reels player view is open in YouTube or Instagram, and the optional website switch only reads the browser address bar in supported browsers while you limit a website (forgetting every other address immediately)
- Making LessPhone hard to uninstall. Limits are the user's own, and so is the way out
- Streaks, scores and reminders to use LessPhone
