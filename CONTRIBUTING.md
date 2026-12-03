# Contributing to NixTV Home

Thanks for helping. A few things keep NixTV Home fast and safe:

- **Keep it light.** NixTV Home uses Android's built-in views only: no AndroidX, Leanback, Compose,
  WebView or Play Services. A new dependency needs a very good reason and measurements.
- **Measure on a slow TV or the emulator** before and after a change that could affect speed
  (`tools/perf_compare.py`). Numbers beat opinions.
- **Run the tests:** `./gradlew :app:testDebugUnitTest`. They include Robolectric screenshots of
  Home and Settings at 1920×1080 with a fake NixTV, written to `docs/ecrans`: for a UI change, look
  at what changed there. `tools/ui_check.py` still expects GlowHome's old English UI and needs
  updating before it can check NixTV Home on an emulator.
- **NixTV rows on an emulator:** `./gradlew :testfixture:assembleNixtvDebug` builds a fake NixTV
  (package `tv.nextv.app`, emulator only) whose favourite channels change programme every 3 minutes
  without notifying, and which shows what NixTV Home asked it to open. Install it next to NixTV Home.
- **Never test on a TV someone is watching.** The test scripts refuse real TVs, and
  `tools/aura-setup` stops if anything is playing. Please keep it that way.
- **Never commit signing keys** (`keystore/`) or your own device details (IP addresses, reports).

**Adding TV bloat to the cleanup list** (`tools/cleanup/packages.txt`): one line per package,
with what it does and what turning it off costs. Only add packages you've turned off on a real TV
without problems, and put anything that removes a feature under `optional`.

Reporting a problem on a specific TV? Use the "Problem on my TV" issue form and attach the
`aura-setup` report.
