Goba Keyboard (com.miftah.keyboard) - source only, version 2.40 (versionCode 51)
APK of this source: sha256 ca13e26431660bb6941436e7703df53c6fa90394faad40e7130fe112911aadc4

2.40 is one change: the clipboard panel stays open until he closes it.
  KeyboardService: picking an entry never closed the panel (commitRaw only calls
  commitText). It closed because onStartInputView() called showPanel(0) whenever the app restarted
  its input connection - which is exactly what a login form does when it jumps username -> password.
  Now a pick marks the panel sticky, and an input restart inside the same app within 15s of a pick
  restores the panel instead of the keyboard. It is cleared by the ABC chip, by tapping the toolbar
  clipboard key again (it is now a toggle), and by any field he taps later himself.
  Paste behaviour is unchanged: the same commitText call. Nothing else in the build was touched.

Tests (plain JVM, all pass):
  tests/PortableTest.java, tests/DiagFmtTest.java, tests/LayoutCheck.java
  tests/ReleaseBodyTest.java, tests/ReleaseInfoTest.java (updater, unchanged from 2.39)
