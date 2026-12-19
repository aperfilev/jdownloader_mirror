# Maven Setup for JDownloader Mirror

This workspace contains Maven POMs for the four SVN dumps:

- `svn_utils` – AppWork utilities library
- `svn_browser` – JD Browser components
- `svn_MyJDownloaderClient` – MyJDownloader client
- `svn_trunk` – JDownloader2 desktop application

## Build and package

From the workspace root:

```bash
mvn -B -ntp clean verify
```

This compiles all modules in dependency order:
`svn_utils` → `svn_browser` → `svn_MyJDownloaderClient` → `svn_trunk`.

Extract `svn_trunk/target/svn-trunk-1.0-SNAPSHOT-distribution.zip` and start
`run.sh` or `run.bat` from the extracted directory. The Maven `-all.jar`
contains the compiled application and Java dependencies, but it is not a
standalone distribution: the plugin scanner and native integrations require
the accompanying files in the ZIP. A Java runtime is required.

The `Package JDownloader` GitHub Actions workflow builds and uploads the ZIP.

For a local packaged launch, import the root POM in IntelliJ and run
**JDownloader Desktop (Packaged)** with a JDK 8 Maven runner. The configuration
uses `verify -Plocal-package-run` to build the ZIP, extract it to
`.local-jdownloader/JDownloader`, and launch the bundled source-built JAR.
The runtime directory is separate from Maven's `target` directories, so
settings and the download list survive clean builds. Archive files are
overwritten on each launch, but files no longer present in the archive are not
removed. In-app updates or restarts may switch to updater-managed code.
Stop the existing instance before launching it again. The build is incremental;
stale build outputs may require a separate clean build.

### Notes

* The original project is Eclipse-based and has bundled third-party JARs under
  `svn_trunk/ressourcen/libs`. Maven uses these files and the repository's
  non-standard source roots (`src-closed`, `translations`, and `themes`).

* Java 1.8 is now used for source/target compatibility. The code compiles with Java 8; original sources were Java 6 compatible.

* The Eclipse `.classpath` references local projects `/JDBrowser`, `/MyJDownloaderClient`, `/AppWorkUtils`. These are mapped to the Maven modules above.

* The ZIP does not contain a Java runtime or user settings. It includes the
  native tools present in the mirror, but Linux and Windows x64 FFmpeg
  executables are missing from the repository and must be supplied separately
  for features that require them. Native integrations can have additional
  operating-system requirements.

### Windows desktop source scope

`svn_trunk` directly declares MigLayout Swing/core 5.3 and JNA/JNA Platform
5.13.0, matching `svn_utils`. The desktop sources use these APIs themselves,
so they do not rely solely on transitive dependency resolution through the
utility module for layout and Windows native integration.

The Linux anti-standby implementation requires the bundled D-Bus Java library
and its `unix.jar`, `hexdump.jar`, and `debug-disable.jar` helpers. These are
declared as local Maven dependencies, matching the original Eclipse classpath,
so the Linux class can compile even on Windows. Running that implementation
on Linux still requires its native Unix-socket library and a session D-Bus service.

The event scripter's JavaScript editor uses the bundled
`ressourcen/libs/jsyntaxpane.jar`, declared as a local Maven dependency.
It supplies the syntax kits and script actions used by `JavaScriptEditorDialog`.

The Synthetica base library and bundled `syntheticaSimple2D.jar` theme are
separate Maven dependencies. The theme supplies `SyntheticaSimple2DLookAndFeel`
and the `simple2D` painter classes used by the custom desktop theme; the base
JAR alone does not provide them.

The SVG factory and renderer are compiled in `svn_utils` using the bundled
`libs/jsvg.jar`. Both the compiled utility classes and this JAR must be on the
desktop runtime classpath.

The desktop Maven build copies non-Java files from `svn_trunk/src` to the
matching package paths in `target/classes`, including the chat extension's
stylesheets. After changing the Maven project, reload it in IntelliJ and build
the project before running the desktop configuration.

The desktop compiler configuration excludes superseded paid CAPTCHA engines,
their old settings panels and per-provider toolbar actions, the unused
LetitBit account builder, account-info action, and CLR conversion action.
Current paid CAPTCHA solvers use host plugins; the current toolbar uses
`CaptchaToggleSolverServicesAction` and
`CaptchaToggleUseAvailableSolverAccountsAction`. Legacy solver configuration
interfaces remain included so existing settings can still be migrated.
Maven and IntelliJ use matching explicit file exclusions for this legacy code.
The unused `AbstractDialogHandler` is also excluded: current CAPTCHA dialog
handlers extend the three-parameter `ChallengeDialogHandler` directly.
The unreferenced legacy `AbstractBrowserSolver`, `KeyCaptchaDialogSolver`,
`KeyCaptchaJACSolver`, and `jd.captcha.CaptchaSolverSettingsMigration` are
excluded as well. The newer migration implementation under
`org.jdownloader.captcha.v2`, the current browser solver, and KeyCaptcha dialog handlers
remain included.

The old reCAPTCHA v1, SweetCaptcha, AreYouAHuman, and ConfidentCaptcha source
implementations are outside this desktop build scope. The legacy `LoadTo`
host plugin is explicitly excluded in both compilers because it still calls
reCAPTCHA v1. KeyCaptcha
challenges and API responses remain included, using the current validation
and response APIs without obsolete response priorities.

UPnP's bundled `seamless-http.jar` is a separate dependency from
`seamless-util.jar`; it supplies `org.seamless.http.Headers` used by Cling.

The active CAPTCHA core (including LM Studio) and FlatLaf icon factory are no
longer blanket-excluded. The old Apple EAWT adapter remains excluded: Windows
does not provide `com.apple.eawt`. Calls into that adapter are reflective, and
the Java 9+ macOS AWT integration is unchanged. This desktop setup does not
include the Java 8-and-older EAWT adapter in its output.

Maven fails on compilation errors instead of producing success-shaped
partial output. Other existing build exclusions and runtime-resource requirements
remain. Reload Maven
and perform a clean rebuild after changing scope, so old excluded `.class` files
do not survive in the output. Saved custom toolbar entries for removed legacy
actions should be replaced with the generic solver actions above.

* `jd.nutils.SimpleFTP` is built from the repository source; Maven no longer
  needs an installed `dev/libs/JDUtils.jar`.

* `svn_trunk` also uses the bundled `ressourcen/libs/Filters.jar` as a
  system-scoped Maven dependency. It supplies the `com.jhlabs.image` filters
  used by CAPTCHA image processing and must exist before Maven import.

* The bundled `ressourcen/libs/htmlunit-core-js.jar` is also required by
  `svn_trunk` for `net.sourceforge.htmlunit.corejs.javascript` classes.
  Maven references this local JAR separately from Rhino's `js.jar`.

* The chat extension requires the bundled `ressourcen/libs/irclib.jar`,
  declared as a system-scoped dependency for `org.schwering.irc.lib` classes.

* `BCSSLSocketStreamFactory` is enabled as Java source, rather than loaded
  from the installed `Core.jar`. It uses the bundled Bouncy Castle libraries
  already declared in `svn_trunk/pom.xml`.

* The desktop build excludes the HTTP connection, HTTP server, and OS test
  packages in `svn_utils`. Their certificate-generation helper uses private
  `sun.security.x509` APIs unavailable to the normal Java 8-compatible build
  on modern JDKs. These exclusions are also configured for IntelliJ's compiler;
  production SSL and certificate handling remain included.

* On JDK 9+, the `modern-jdk` Maven profile excludes
  `OracleWorkaroundJarHandler`, a private-JDK-API workaround that
  `JarHandlerWorkaround.init()` only activates on Java 8 and older.
  The current IntelliJ compiler configuration also excludes this file for
  the modern-JDK desktop setup. For a Java 8 IDE build, remove that file
  exclusion; Maven builds running on Java 8 retain the handler automatically.

* IntelliJ also excludes the obsolete
  `org.appwork.jna.processes.JNAWindowsProcessHandler` and its
  `TestJNAWIndowqsProcessHandler` test, matching the existing Maven exclusions.
  The application factory uses the current handlers under
  `org.appwork.processes.windows.jna`, which remain included.
