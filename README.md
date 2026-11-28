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

The current Maven setup is incomplete: its compiler exclusions and suppressed
errors can leave `target/classes` empty. A run configuration cannot replace a
successful build; a missing launcher after building must be resolved in the
Build output, not by running the updater JAR.
