JDownloader mirror
==================

Description
-----------
A daily auto-updated mirror of the JDownloader [SVN server](https://jdownloader.org/knowledge/wiki/development/get-started)


Credits & Licence
-----------------
The very same as https://jdownloader.org/  
I am neither affiliated with the (awesome) JDownloader project, nor with the [company making it](https://jdownloader.org/impressum)

LM Studio image CAPTCHA solver
------------------------------
The optional LM Studio solver handles text image CAPTCHAs locally. Start the
LM Studio server and enable **LM Studio** in JDownloader's CAPTCHA solver
settings. It tries `unlimited-ocr`, `allenai/olmocr-2-7b`, then
`google/gemma-3-12b`; the model IDs, port (default `1234`), and per-request
timeout can be changed in the solver's advanced settings. Each model must be
available to the server, and loading a model can take time.

On an error or unusable answer it tries the next model, then the manual image
dialog if available. When both are eligible, LM Studio is placed before the
dialog; other solvers keep their relative order. A download or crawler CAPTCHA
answer rejected by the site triggers a new attempt with the next model,
including one final attempt for manual entry after all three answers are
rejected. Retries obtain a new CAPTCHA and may be limited by the site or
JDownloader's retry limits; repeated wrong answers may cause a site to block an
IP. Rejection progress is kept in memory for up to 30 minutes per download or
crawler link and CAPTCHA type. Other enabled solvers, silent mode, challenge
timeouts, and the user's skip choices still apply. Automatic website-rejection
retries require the plugin to report an explicit CAPTCHA error. Account-check
retries depend on the plugin.

The solver accepts one alphanumeric answer and does not handle click CAPTCHAs,
reCAPTCHA, or other browser challenges. It is disabled by default. Launch the
compiled sources to use it: the updater-managed
`svn_trunk/dev/JDownloader.jar` does not use source changes.

IntelliJ desktop launch
-----------------------
Open the repository root in IntelliJ IDEA and select **JDownloader Desktop
(Sources)** after importing the root `pom.xml` as a Maven project. The
configuration uses the imported `svn-trunk` module and its Maven dependencies,
and builds before starting `org.jdownloader.launcher.JDLauncher`. It uses
`svn_trunk/dev` for JDownloader's runtime resources
and settings; that directory must already contain the installed runtime
libraries. An in-app restart can switch back to the updater-managed JAR, so
stop it and launch the IntelliJ configuration again when testing source changes.

Source distribution
-------------------
Build with JDK 8 and Maven from the repository root:

```bash
mvn -B -ntp clean verify
```

Extract `svn_trunk/target/svn-trunk-1.0-SNAPSHOT-distribution.zip`, then run
`run.sh` on Linux/macOS or `run.bat` on Windows. The archive contains the
source-built application, dependencies, plugins, and runtime resources; Java
must be installed separately. Keep the extracted directory together: plugins
and native libraries are loaded from files alongside the JAR. Settings and
downloads are not copied from an existing installation. The archive is large
because it includes the native tools available in the repository. Some tools,
including the Linux and Windows x64 FFmpeg executables, are absent from this
mirror and must be supplied separately for features that require them.

The **Package JDownloader** GitHub Actions workflow builds the same archive and
uploads it as an artifact. This is a source build, not an official JDownloader
release. Some obsolete source components remain excluded; an in-app update or
restart may switch to updater-managed code, so launch the script again to use
the source build.
