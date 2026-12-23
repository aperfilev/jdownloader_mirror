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

For the packaged application instead, select **JDownloader Desktop
(Packaged)**. It runs Maven `verify` with the `local-package-run` profile,
extracts the distribution to `.local-jdownloader/JDownloader` at the repository
root, and launches its source-built JAR. Select JDK 8 for the Maven runner.
The run stays active until JDownloader exits; a build or launch failure stops
the configuration. Settings and the download list persist in that ignored
directory, independently of `svn_trunk/dev`. Packaging overwrites files included
in the archive but does not remove older files from the runtime directory.
Stop any running instance using that directory before launching it again.
This is an incremental build; stale build outputs may require a separate clean
build. The source-distribution limitations below also apply.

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

Local download API
------------------
The source-built application starts an HTTP server on all network interfaces
on port `9667` by default. From another machine, replace `127.0.0.1` in the
examples below with the JDownloader machine's LAN IP address.
Submit links as a JSON string (separate multiple links with newlines):

```bash
curl -X POST http://127.0.0.1:9667/downloads -H "X-AppWork: 1" -H "Content-Type: application/json" -d '{"links":"https://example.com/file"}'
```

For example, in Windows PowerShell, including an optional destination:

```powershell
$body = @{ links = "https://example.com/file"; downloadFolder = "C:\Downloads" } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:9667/downloads" -Headers @{ "X-AppWork" = "1" } -ContentType "application/json" -Body $body
```

`links` is required and must be a non-empty string. `downloadFolder`, when
provided, must be an absolute path on the machine running JDownloader. It
applies to all links in that submission and overrides LinkGrabber's
destination rules; submit links separately when they need different folders.

On successful submission, HTTP 200 returns JSON such as
`{"jobId":"12345","status":"accepted"}`. This means the asynchronous
LinkGrabber crawl was queued, not that a link was found or downloaded. The job
ID is distinct from a download ID. Discovered links are automatically confirmed
into the download list using the normal LinkGrabber processing rules. Offline
links can remain in LinkGrabber; filters, duplicate handling, CAPTCHA prompts
and other existing settings still apply. The request does not explicitly start
downloads, but an already-running downloader or the user's automatic-start/force
settings can start them. If the normal crawl finds no supported links but has
unhandled links, API submissions automatically accept the deep-analysis
fallback instead of showing the confirmation dialog. Other jobs retain their
usual behavior, and deep analysis does not guarantee a downloadable link.

To list the download list, use `GET /downloads`. The optional `search` query
parameter performs a case-insensitive substring search across link names,
package names, hosts, and URLs. `offset` defaults to 0; `limit` defaults to
100 and may be 1–500. Results are a JSON array with string `id`, `packageId`
and `jobId` fields, destination, progress, and state. A `null` job ID means
the download was not tagged with a submission job. Pagination reflects the
live list, so concurrent changes can shift results.

The following actions use `POST` with an `application/json` body of `{}`:

| Path | Behavior |
|---|---|
| `/downloads/{id}/retry` | Queue a resume/retry without resetting files, then start the normal download scheduler. This may also start other eligible downloads. Disabled or finished entries return HTTP 409. |
| `/downloads/{id}/remove` | Queue removal from the download list; downloaded files are kept. |
| `/downloads/{id}/verify` | Check a finished file against its available checksum without changing its state. This reads the file synchronously and may take a long time. |

Retry and removal return `{"status":"accepted"}` when queued, not when
completed. A nonexistent ID returns HTTP 404. Verification returns `match`,
`mismatch`, `no_checksum`, or `file_missing` in its `status` field. Running or
unfinished links return HTTP 409; a file that changes while being checked returns
409 with `changed`. A checksum calculation error returns HTTP 500. The
verification result is a snapshot, not a guarantee against later file changes.

Advanced Settings exposes `RemoteAPIConfig.localdownloadapienabled`,
`RemoteAPIConfig.localdownloadapiport`, and
`RemoteAPIConfig.localdownloadapilocalhostonly` (defaults: enabled, `9667`,
and `false`); set the last to `true` to restrict the API to localhost. Changes
require a restart. Startup errors such as a port conflict are logged. The
endpoint accepts at most 1 MiB, requires `Content-Length` and uncompressed
`application/json` for POST requests, requires `X-AppWork: 1` for all requests,
and rejects browser-origin requests. In localhost-only mode it also rejects
non-loopback Host headers. Invalid input returns HTTP 400, an unsupported
content type returns 415, and an oversized request returns 413. **There is no
authentication or encryption:** any client that can connect can view and
manage downloads. Binding all interfaces is not LAN-only; firewall and router
rules determine whether the API is reachable from untrusted networks or the
internet. Restrict port `9667` to trusted devices in your firewall, and do not
port-forward it.
This endpoint is separate from the deprecated API and is available only in the
source-built application.

Relocating existing entries and their files is not yet implemented in this
local API. JDownloader stores destination folders at the package level, and
its existing move operation can skip active links or leave files in place when
file moving is disabled. Partial downloads may also have separate `.jdresume`
metadata. A per-download API move must coordinate these cases without reporting
success before the files and download entry agree on their destination.

Python command-line examples for submission, listing/searching, retrying,
removing, and checksum verification are in `examples/local_api`. They use
Python 3 and the standard library only. See
[`examples/local_api/README.md`](examples/local_api/README.md) for commands.
For endpoint details, examples, field definitions, and response statuses, see
[`.docs/local_download_api.md`](.docs/local_download_api.md).
