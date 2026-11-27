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
The optional LM Studio solver handles text image CAPTCHAs using a vision model
running on this computer. Start the LM Studio local server, enable **LM Studio**
in JDownloader's CAPTCHA solver settings, and place it before the dialog solver
in the solver order. The default endpoint is `127.0.0.1:1234` and the default
model is `allenai/olmocr-2-7b`; the port, model, timeout, and delay before the
next solver are configurable in the solver's settings. The model must be
available in LM Studio, which may take time to load it.

The solver submits its answer automatically, so recognition errors can cause
retries. Server errors and unusable responses are reported in the solver log,
and other enabled solvers can still run. It accepts a single alphanumeric
answer and does not handle click CAPTCHAs, reCAPTCHA, or other browser
challenges. The feature is disabled by default.

The checked-in Maven and Eclipse configurations exclude CAPTCHA source
packages. Include them in your IDE build and run the compiled sources to use
this solver; launching the updater-managed `svn_trunk/dev/JDownloader.jar`
does not use changes made here.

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
