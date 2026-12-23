# Local API examples

## Python

These scripts require Python 3 and a running **source-built** JDownloader
with its local API enabled. They use only Python's standard library. Run the
commands below from the repository root; replace the example URLs and IDs with
your own. No example performs relocation because that API is not implemented.
The client sends the required `X-AppWork: 1` header. Submitted jobs
automatically accept the deep-analysis fallback when the normal crawl finds
no supported links.

To submit four small public sample files without supplying URLs:

```powershell
python examples\local_api\add_sample_downloads.py
```

Add `--folder "C:\Downloads"` to choose a destination. The links use public
third-party servers; their availability can change. Submission is asynchronous
and JDownloader's existing automatic-start settings determine whether they
start downloading.

To submit your own links and manage downloads:

```powershell
python examples\local_api\add_downloads.py "https://example.com/file" --folder "C:\Downloads"
python examples\local_api\add_downloads.py "https://example.com/a" "https://example.com/b"
python examples\local_api\list_downloads.py
python examples\local_api\list_downloads.py --search "file name" --offset 0 --limit 50
python examples\local_api\verify_download.py 12345 --timeout 1800
python examples\local_api\retry_download.py 12345
python examples\local_api\remove_download.py 12345 --yes
```

`--folder` is optional and applies to all links in a submission. The returned
`jobId` identifies the asynchronous crawl, **not** a download entry. Use the
`id` from `list_downloads.py` for verify, retry and remove. Listings are paged
snapshots; request further pages with `--offset` if necessary.

Verification returns a checksum status, not a repair. Retry and removal are
queued, not confirmed as completed; retry may start other eligible downloads.
Removal keeps downloaded files. The scripts print JSON responses, including
non-success verification statuses, and return a nonzero exit code for HTTP,
connection, or input errors. Inspect the returned `status` to determine the
result of verification.

Each script accepts `--host` (default `127.0.0.1`), `--port` (default `9667`) and `--timeout` in seconds
(default `300`); verification of large files may need a longer timeout. Use
`--help` for details. To reach JDownloader on another machine, use for example
`python examples\local_api\list_downloads.py --host 192.168.1.10`.
Scripts ignore proxy settings. The API has no authentication or encryption;
any client that can connect can manage downloads. Restrict port `9667` to
trusted devices in your firewall.

## Shell

The scripts in `examples/local_api/sh` make REST calls with `curl` (7.76 or
newer). They require a POSIX shell; the two submission scripts also require
Python 3 to encode JSON. In Git Bash or another shell, from the repository root:

```sh
sh examples/local_api/sh/add_sample_downloads.sh
sh examples/local_api/sh/add_downloads.sh --folder 'C:\Downloads' 'https://example.com/a' 'https://example.com/b'
sh examples/local_api/sh/list_downloads.sh
sh examples/local_api/sh/list_downloads.sh 'file name' 0 50
sh examples/local_api/sh/verify_download.sh 12345
sh examples/local_api/sh/retry_download.sh 12345
sh examples/local_api/sh/remove_download.sh 12345 --yes
```

Omit `--folder` to use JDownloader's default. Use a destination absolute
on the machine running JDownloader. Set `JD_API_HOST` (default `127.0.0.1`),
`JD_API_PORT` (default `9667`), or
`JD_API_TIMEOUT` in seconds (default `300`) to override connection settings.
For example, `JD_API_TIMEOUT=1800 sh examples/local_api/sh/verify_download.sh 12345`.
For a remote JDownloader, use `JD_API_HOST=192.168.1.10 sh examples/local_api/sh/list_downloads.sh`.
The same asynchronous submission, retry, removal and verification limitations
described above apply. The scripts bypass proxies, return nonzero on HTTP or
connection errors, and print the server response, including verification statuses.
