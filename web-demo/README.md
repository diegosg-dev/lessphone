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
