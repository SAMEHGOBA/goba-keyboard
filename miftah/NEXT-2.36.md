# Next build (2.36) — queued by main, Dec 20 11:18

Not to be built until main asks. Main shipped 2.35 to Sam itself.

## 1) Export writes a diagnostics line
When a settings export happens, append one line to the app's diagnostics report:
- that an export happened
- when (timestamp)
- how many keys were written
- how many were held back

No file paths, no filenames, no key values, no clipboard content. Nothing about the destination.

## 2) Import writes a diagnostics line
- how many keys were refused
- their kind (e.g. clipboard text / image file / reminder time / unknown), not their values
- how many were applied

## Facts
- The keyboard app has **no diagnostics report yet** (no Diag/diagnose class, nothing in SettingsActivity).
  So 2.36 has to add one: a small local, append-only text file in getFilesDir(), no network,
  viewable from Settings, with its own "clear" button. Reuse the pattern the video player uses if
  main points at it.
- Keep import refusing excluded fields even from old files — main confirmed, and asked for no
  "flexibility" in a later release.
- Main told Sam: restoring an old full copy will not bring shortcuts back; take a fresh copy.

## Standing rules still in force
- Same package com.miftah.keyboard, same keystore, bump versionCode + versionName each round.
- No INTERNET permission. APK only. Never send a keystore or a key plus its password.
- Layout frozen; Material 3 Expressive app-wide.
- Every report: Egyptian Arabic draft note, and say "مش متجرب على موبايل حقيقي".
- Allow-list by default in any export, never "everything except a few".

## Exact format (main, Dec 20 11:19 — follow the video player)
Files: `Diag.java` (writes + sends) + `DiagActivity.java` (screen). Entry: its own icon in the
app drawer + a «ابعت التقرير» button. Send via FileProvider, ACTION_SEND, type text/plain,
file named `diag.txt` in filesDir.

File order:
1. app name + version
2. Android version + device
3. date
4. important permissions: GRANTED / DENIED
5. a heading line for the settings keys, then one line per key: `name : type` — no values at all;
   any key that looks like a path or a secret is scrubbed
6. last crash, scrubbed
7. breadcrumbs, scrubbed

Scrub rule: any path, content:// or file:// becomes `<path>` before writing.

Export/import lines, exactly:
    <Date> op=export applied=<N> refused=<N> result=<ok|fail>
    <Date> op=import applied=<N> refused=<N> result=<ok|fail>
No file name, no path, no values.

Extras:
- «امسح السجل» button on the diagnostics screen (the video player gets it too, so both match).
- The export/import lines go in the file that gets sent, not only on screen. The video player's gap
  was screen-only lines; do not repeat it.

Retention: every file has a cap and starts over from the beginning when it passes it, like the
player (16 KB breadcrumbs, 8 KB each of the others). No network. The file goes away with app data.

## Keyboard-specific gaps to close in 2.36
- No diagnostics at all today: no Diag, no breadcrumbs ring buffer, no FileProvider (only
  ImageProvider for emoji). All new.
- The drawer icon question: SettingsActivity is already the single LAUNCHER icon named
  "Goba Keyboard". A second drawer icon means two Goba icons for a keyboard app. Ask main:
  second icon, or a «التشخيص» row inside settings.
- Breadcrumbs need a small in-memory ring (no disk write per key) flushed to diag.txt on send.
  Proposed events: service created, keyboard shown, language switched, clipboard copy blocked by
  Safe, export, import, crash.

## STATUS: 2.36 built and reported to main (Dec 20 11:26)
- /downloads/miftah-v2.36.apk, versionCode 47, 7,263,458 bytes,
  sha256 9e04554dabd172cd736802babd1e1fcf58e63fb5e65a5867e5e913ff4dab2ddb,
  source zip /downloads/miftah-source-236-d45ed6ca8c.zip
- New: Diag.java, DiagFmt.java (pure, testable), DiagActivity.java, res/xml/diag_paths.xml
  (scoped to diag.txt only), manifest activity + FileProvider, settings row «التشخيص».
- Backup logs op lines; KeyboardService crumbs + crash hook; crumbs buffered (flush at 2 KB).
- Tests: /home/sandbox/ptest/PortableTest.java and DiagFmtTest.java, both ALL PASS on JVM.
- Open questions with main: (a) clipboard key NAMES appear in the report (values never) — main may
  want them hidden; (b) whether to send Sam a render of the diagnostics screen before it ships.
- The diagnostics screen itself has not been run on a device: only code-reviewed.

## STATUS: 2.37 built and reported (Dec 20 11:30)
- /downloads/miftah-v2.37.apk, versionCode 48, 7,263,610 bytes,
  sha256 1d72b6c5ec5b29777c689c3c67b46d9374385971a2376a1fdeb36afe23ae1f6b,
  source /downloads/miftah-source-237-f9d87bab94.zip
- crumbNow() writes through for export start / import start / lang / service created / secret clip
  skipped; crash() flushes first. 'keyboard shown' stays buffered on purpose.
- Screen order fixed: buttons above the report (they were below 56 key lines, off screen);
  permissions one per line; em dash removed from the device line.
- Renders: /downloads/diag-2.37-screen.png and diag-2.37-full.png, drawn from the same dp/sp
  numbers by /tmp/render_diag.py. NOT device screenshots (no emulator, no layoutlib here).
- Standing: 2.36 frozen on disk, ships with the next build after 2.37 if main asks.
- Main's standing rule now: every new scrubbing guard ships with a test that tries to break it.

## Lesson (Dec 20 11:30): no fabricated data in a render
The 2.37 render showed a made-up NPE ("ClipPanel.x ... ClipPanel.java:214") that main read as a real
crash. It could not have happened: ClipPanel has no field x and no refresh() method, and
updateTopRow is at KeyboardService:395. Fix: Sample.java prints "-- last crash -- none" and the
images are named *-sample-*. In any render, sample data must be obviously sample, and I say which
values are real (the 56 key names/types are) and which are not (ops numbers, dates, device model).
Also true: this app logged no crashes before 2.36, so there is no crash history for it at all.

## Main's rule (Dec 20 11:30), binding on every artifact
Any image or report carrying sample data must make the sample obvious: either values clearly marked
sample/example/test, or a banner line on the image saying it is sample data with no real crash and no
real operations. A fabricated crash in a render is worse than saying "I don't know", because it turns
into real work chasing a bug that never existed.
Applied: render_diag.py draws a red banner «بيانات عيّنة: مفيش كراش حقيقي ولا عمليات حقيقية»;
2.37 source zip rebuilt as miftah-source-237-94df9bdf8d.zip (old f9d87bab94 deleted).

## Archive refresh (Dec 20 14:19)
- /downloads/miftah-source-and-keystore-c6a0faadcb.tgz — 1,977,649 bytes, 158 entries,
  sha256 c6a0faadcbb01d905e6f05f1c6ed6eb4a67e85e3309ba251a7871186e28e2456
  (source 2.37/48 + keystore + .bak + miftah.pass + README with alias/password/cert/build line)
- Key verified three ways: keytool on the key inside the archive, same value as the shipped APK
  cert, and re-signing the APK with the archived key reproduces 5812d2ce... exactly.
- Storage truth: key lives at ~/secrets (survived since Nov 25), archive in /downloads, both in the
  same sandbox = one failure domain. No third copy. Offered main an AES-256 .enc with the passphrase
  in Sam's vault; waiting for his yes before sending anything.
- Stale duplicate still on disk: miftah-source-and-keystore-9e788f87ce.tgz (2.34, same key). Asked
  main whether to delete.

## Encrypted key archive (Dec 20 14:20) — done
- /downloads/miftah-source-and-keystore-ba8bcaba2e.tgz.enc — 1,977,680 bytes,
  sha256 ba8bcaba2e59337d0509f434e8d774fbc6dcc497d36473b2ea5bef3bf95f4792
  openssl AES-256-CBC + PBKDF2 200k + salt; plaintext archive was c6a0faadcb... (2.37 source + key)
- Passphrase: generated by a program, never printed, handed to the vault with --password-path
  (vault deleted the file). Entry: login «Goba Keyboard key archive passphrase», password only.
  copy_url given to main: app.instinct.com/session/vault/copy?r=request_N7EZZEENLFMPDU66XAP6OIOHQTCLSB2A
- Verified BEFORE handing over the passphrase: wrong passphrase rejected; no plaintext/passphrase
  inside the .enc; decrypt is byte-identical; the keystore inside signs an APK with 5812d2ce...
- Consequence to remember: I can no longer decrypt it (no vault read in my surface). Any re-check
  needs whoever can read the vault.
- Plaintext archive stays at /downloads/miftah-source-and-keystore-c6a0faadcb.tgz; old 2.34 archive
  kept on main's instruction (never delete archives). Key stays in ~/secrets, untouched.

## Key-size plan (Dec 20 15:35) — awaiting main's decision, nothing built
Sam's complaint is real: KeyboardView.layoutKeys divides each row separately, so a 13-key row gives
27.2dp and a 10-key row 35.4dp at 360dp. Measured today (360dp): AR number 35.4 / rows 27.2, 32.2,
27.7 (⇧⌫ 38.7) / bottom 32.5 / arrows 80.5. EN: 35.4 / 35.4, 39.3, 36.1 (⇧⌫ 50.6).
Proposal A (recommended): fixed column grid per language (AR 13, EN 10), every key one column,
leftover spread as equal gaps, space bar spans the rest, arrow row exempt. Result: AR 27.2
everywhere, EN 35.4 everywhere (400dp: 30.3 / 39.4).
Cost stated to main: AR row 2 loses 16% width; the number row shrinks unless exempted; EN rows 2-3
narrow. Anything wider than 27.2 needs 1-2 Arabic letters moved off the 13-key row (long-press) —
needs explicit approval, not done.
Item 3: new setting «حجم الحروف» 85/100/115/130%, scales the glyph only, auto-shrink still clamps.
Renders: /downloads/keys-before-360dp.png, keys-after-360dp.png from /tmp/render_size2.py (parses the
real layout files; widths computed with the code's own math). Two open questions sent to main:
exempt the number row or not; approve moving letters or stay at 27.2.

## Key size, round 2 (Dec 20 15:37) — numbers sent, still no build
Found and measured: the overflow guard clamps the four widest letters TODAY. At 27.2dp keys the
usable text width is 17.2dp; ض ص are 22.8dp and ش س 20.8dp at the 23dp font, so they are drawn ~25%
smaller than the rest. That is part of what Sam sees as "small letters".
- B: row 1 13→11 (ذ, ث move), 12-column grid → 29.5dp (+8.5%). Four letters still clamped at 100%.
- C: same + shift moves to the bottom row → 11 columns → 32.2dp (+18.4%, equal to today's roomiest
  row). Only ض ص clamp, by ~3%. This is the recommendation if moving shift is acceptable.
- Why ذ and ث: rarest in Egyptian writing, and Egyptian pronunciation makes them natural long-press
  partners of د and ت (ذ→د, ث→ت). Teal dot in the render marks the host keys.
- Glyph height at 100%: 7.2–22.2dp of a 50dp row; at 130%: 9.5–29dp.
- Renders: /downloads/keys-bigger-360dp.png from /tmp/render_big.py; measurements from
  /tmp/measure_letters.py (Noto Naskh Arabic, ±1dp vs the theme font).
Awaiting main's pick of A / B / C before any code.

## STATUS: 2.38 built and reported (Dec 20 20:31)
- /downloads/miftah-v2.38.apk, versionCode 49, 7,264,790 bytes,
  sha256 12cd2080b7defef0c9a2a40709a4baaf91b867504624f53a21d5dfdca4ae4fde
- source /downloads/miftah-source-238-97bbea1582.zip; render /downloads/keys-2.38-final.png
- Uniform grid in KeyboardView.layoutKeys: cols = busiest row (AR 11 -> 32.2dp, EN 10 -> 35.4dp),
  leftover as equal gaps, space spans the rest, arrow row exempt. Shift moved to the bottom row.
- ar-pc row 1 13 -> 11: ذ and ث on long-press of د and ت, and their shift marks (ّ ُ) moved with them.
- New pref label_scale (85/100/115/130, default 100) in settings > fonts; glyph only.
- LayoutCheck test caught the lost ّ and ُ before the build. All three tests pass.
- Conflict flagged to main: he wrote "12 columns" but also "same numbers as render C" (C is 11
  columns / 32.2dp). Built what Sam approved; awaiting his word if he truly wanted 12.
- Incident: the first failed build left the 2.37 APK copied as miftah-v2.38.apk for ~30s; deleted,
  and the build script now copies only after BUILD SUCCESSFUL.

## Repo images (Dec 22 05:40)
Repo: https://github.com/SAMEHGOBA/goba-keyboard — same app (com.miftah.keyboard, "Goba Keyboard").
Three renders in /downloads: repo-1-typing-ar.png (1080x2160), repo-2-settings-letter-size.png
(1080x1200), repo-3-layout.png (1080x1314), from /tmp/render_repo.py.
Told main plainly: these are drawn from the build's layout files + the code's own geometry + ThemeDef
colours, not device screenshots (no emulator). Window chrome is drawn for context and is not the app.
Declared deviations: no section number «٤)» (no Arabic-Indic digits in the font), font extensions as a
Latin tag, settings image is a crop of the fonts section, and the «تطوير Sameh Goba» row was left out
because it carries a real name. No suggestion strip drawn (suggestions come from the user's dictionary
at runtime). Sample text labelled «نص عيّنة للعرض».

## Export kit delivered (Dec 25 11:59)
/downloads/export-kit-3971b6b7d6.zip — sha256 3971b6b7d6887dc22272995d7594629cda0ad090019acb24347567628173dde9
Standalone, no Android import: ExportPolicy, SecretFilter, SettingsBundle, BundleZip, Counts, Json
(hand-written JSON so the rules are testable on a plain JVM). WARNING-AR.txt has the exact Arabic
strings. README.md has the integration note; the headline mistake is "every pref except a few".
Test: /downloads/export-kit/test/ExportKitTest.java, ALL PASS — and it caught that a "Bearer <jwt>"
value slipped through because the JWT check was anchored at the start; fixed in looksSecret.
The keyboard still uses its own copy (Backup/Portable/Safe); offered to switch it to the shared kit
in a later build so there is one source of truth. Nothing rebuilt this round.
Also flagged: 2.38's export row still says «ملف JSON فيه كل إعداداتك», stale after the allow-list.

## Updater (Dec 25 13:52) — code ready, BLOCKED on a permission decision
Main's spec: read a bare `versionCode: N` line from the GitHub release body, offer only when strictly
greater, download, hand off via FileProvider + ACTION_VIEW, never silent.
Written and tested: updater-staging/ReleaseBody.java + ReleaseBodyTest.java (21 cases, ALL PASS) —
no line / unparseable / two different numbers / equal or lower all produce silence; a markdown list
item does not count as a bare line.
NOT done, deliberately: no manifest change, no build. The updater needs INTERNET plus
REQUEST_INSTALL_PACKAGES, and the keyboard has zero network permissions; its own privacy row says
«التطبيق مفيهوش صلاحية إنترنت أصلاً». Sam's call, not main's and not mine.
Live repo check: v2.38 has one asset goba-keyboard-2.38.apk (7,264,790 bytes) and NO versionCode line,
so the first updater release must be published fresh.
Options given to main: (a) both permissions + corrected privacy text in the same build; (b) no
updater, just a browser link to the releases page.
