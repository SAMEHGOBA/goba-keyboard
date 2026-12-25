Goba Keyboard (com.miftah.keyboard) - source only, version 2.39 (versionCode 50)
APK of this source: sha256 b5246a14d123af409a08154c93424beeb4f923ca8377f0bb532e9d3ca0d9ffc0

2.39 adds the in-app updater and the two permissions it needs:
  INTERNET                 one GET to api.github.com/repos/SAMEHGOBA/goba-keyboard/releases/latest
                           and one download from github.com. Nothing about the person is sent.
  REQUEST_INSTALL_PACKAGES so the system installer can be handed the downloaded APK.
The privacy text in the app was changed in the same build to say exactly that.

Updater rules (ReleaseBody.java): a bare 'versionCode: N' line only; no line, an unparseable
value, or two different numbers all mean say nothing; equal or lower means say nothing.

Tests (plain JVM, all pass):
  tests/ReleaseBodyTest.java  the parsing rules
  tests/ReleaseInfoTest.java  the whole decision on real-shaped GitHub JSON
  tests/LiveCheck.java        run it against a live payload: java -cp out LiveCheck live.json 50
  tests/PortableTest.java, tests/DiagFmtTest.java, tests/LayoutCheck.java
