Goba Keyboard (com.miftah.keyboard) - source only, version 2.38 (versionCode 49)
APK of this source: sha256 12cd2080b7defef0c9a2a40709a4baaf91b867504624f53a21d5dfdca4ae4fde

No keystore, no signing key, no passwords inside.
Build: cd miftah && gradle --no-daemon assembleRelease (signing key held outside this archive)

2.38 changes:
  - uniform key grid: every key is one column; the grid is as wide as the busiest row, the
    leftover width becomes equal gaps, the space bar spans what is left. Arabic = 11 columns
    (32.2dp at 360dp), English = 10 (35.4dp). The arrow row keeps its own even split.
  - ar-pc: ذ and ث left the first row (13 -> 11 keys) and became long-press alternatives on
    د and ت, together with the shadda and damma that used to sit on them as shift labels.
  - shift moved from the last letter row to the bottom row.
  - new setting (letter size) 85/100/115/130%, pref label_scale, default 100: scales the glyph
    only, never the key; the existing overflow guard still clamps a glyph wider than its key.

Tests (all pass):
  tests/LayoutCheck.java  every Arabic letter still reachable; nothing lost vs the 2.37 file
  tests/PortableTest.java settings allow-list (46 keys allowed, 10 refused)
  tests/DiagFmtTest.java  diagnostics line shape and path scrubbing
  tests/geom.py, tests/measure_letters.py  key widths and glyph clamping numbers
