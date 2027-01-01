# Working on LessPhone

## Shared media & Drive folders (HomePC)

For promo videos, brand kits, business plans, and shared video workflows, check HomePC's 2 TB HDD (host path `/mnt/hdd`; check whether it is mounted in your container before using it):

- `/mnt/hdd/drive-mirror/SGDev Team/` (see `05 LessPhone/` and `07 Brand/`) — shared brand kits, business plans, and working method (two-way hourly sync with Google Drive; native Google Docs/Sheets skipped).
- `/mnt/hdd/drive-mirror/SGDev YouTube/` — channel assets, video projects, and shared `.agents/skills/` workflows (two-way hourly sync with Google Drive; native Google Docs/Sheets skipped).
- `/mnt/hdd/promo/` — large local-only promo videos, renders, and drafts that should not use Drive space (not synced).

Deleting a file inside `/mnt/hdd/drive-mirror/` moves it to Google Drive Trash on the next sync. Keep heavy drafts and renders in `/mnt/hdd/promo/`.

## Releases

With every release of LessPhone, also update the live interactive design-test / beta website (`https://lessphone-beta.vps.sgdev.es/`, VPSAgent app `lessphone-beta`, branch `lessphone-design-test`):

1. Rebuild both web targets and package the beta site from `web-demo/`:
   - `JAVA_HOME=~/toolchain/jdk python3 build.py`
   - `JAVA_HOME=~/toolchain/jdk ./gradlew jsBrowserDistribution`
   - `python3 beta/build.py`
2. Push the contents of `web-demo/build/beta/` to the root of `origin/lessphone-design-test`.
3. Rebuild/redeploy `lessphone-beta` on VPSAgent (preserving its `/data` volume where tester feedback is stored).
