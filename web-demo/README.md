# Browser demo

LessPhone's own screens and rules, compiled for the browser and run in a simulated phone. The other apps,
Android's settings and the usage history are stand-ins with made-up data.

## Build

```sh
JAVA_HOME=~/toolchain/jdk python3 build.py
```

The result is `lessphone-demo.html`, one file of about 6 MB that works offline in Chrome or Edge. It is not in git.

## When the app changes

`build.py` copies the app's code into `gen/`. The stand-ins for Android are in `src/`, and `demo/Phone.kt` follows
`LauncherModel` and `LessPhoneService` by hand. If the build fails after a change to `LauncherHost`, update them.

## Mobile design test

To update the hosted mobile design test (`https://lessphone-beta.vps.sgdev.es/`):

```sh
JAVA_HOME=~/toolchain/jdk python3 build.py
JAVA_HOME=~/toolchain/jdk ./gradlew jsBrowserDistribution
python3 beta/build.py
```

This packages both the Kotlin/JS bundle (used on Safari/iOS and as fallback) and the
WasmJS bundle, patches the WebKit Skiko tail-call wrappers, pre-compresses static assets,
and bundles the Node.js feedback server in `build/beta/`. The standalone deployment uses
the contents of `build/beta/` at the root of the `lessphone-design-test` branch. VPSAgent
runs it as `lessphone-beta` with persistent `/data` storage. Rebuild that app after
updating the deployment branch (including with every LessPhone release).

The site is public and requests no indexing. Notes auto-save to the server (`POST /api/feedback`)
and are persisted in `/data/feedback.json` with server-issued IDs, per-submission edit tokens,
entry caps, and per-IP rate limiting. Local storage and share/copy remain available as a fallback.

### Admin authentication (required on VPSAgent)

Set `FEEDBACK_ADMIN_TOKEN` on the `lessphone-beta` VPSAgent app before deploying:

- `FEEDBACK_ADMIN_TOKEN` (**required**): secret token protecting `GET /feedback`, `GET /api/feedback`,
  and `DELETE /api/feedback/:id`. Accepted as HTTP Basic Auth password (any username, e.g. `admin`)
  or `Authorization: Bearer <token>`. When unset or empty, admin endpoints fail closed with `503`.
- Optional limits: `FEEDBACK_MAX_ENTRIES` (default `500`), `FEEDBACK_RATE_MAX` (default `60`),
  `FEEDBACK_RATE_WINDOW_MS` (default `900000`), `FEEDBACK_RATE_MAX_KEYS` (default `10000`).
