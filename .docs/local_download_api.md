# Local Download API

## Overview

The source-built JDownloader application exposes a local HTTP API for submitting links and managing entries in the download list.

- Base URL: `http://127.0.0.1:9667` locally, or `http://<JDownloader-LAN-IP>:9667` remotely
- Default port: `9667`
- Allowed hosts: any nonempty Host header by default
- Binding: all network interfaces by default
- Authentication: none
- Methods: `GET` and `POST`
- Response format: JSON

**The API has no authentication or encryption.** Any client that can connect can
view and manage downloads. All-interface binding can expose the API beyond the
LAN: restrict port `9667` to trusted devices with a firewall and do not
port-forward it. Network firewall settings can also block LAN access.

The server is configured in Advanced Settings with:

- `RemoteAPIConfig.localdownloadapienabled`
- `RemoteAPIConfig.localdownloadapiport`
- `RemoteAPIConfig.localdownloadapilocalhostonly` (default `false`; set to `true` to bind only to localhost)

Changing these settings requires a restart.

## Common request requirements

Every request must include:

```http
X-AppWork: 1
Host: 127.0.0.1:9667
```

Browser-origin requests are rejected. In localhost-only mode, requests with a
non-loopback `Host` header are also rejected. In all-interface mode, the Host
header can contain the JDownloader machine's LAN address or hostname.

POST requests must also:

- Use `Content-Type: application/json`
- Include `Content-Length`
- Send an uncompressed UTF-8 JSON object
- Be no larger than 1 MiB

The API returns `application/json; charset=utf-8` responses.

## Submit downloads

### Request

```http
POST /downloads
Content-Type: application/json
X-AppWork: 1

{
  "links": "https://example.com/file",
  "downloadFolder": "C:\\Downloads"
}
```

### Body fields

| Field | Required | Description |
|---|---:|---|
| `links` | Yes | Non-empty string containing one or more links. Separate multiple links with newline characters. |
| `downloadFolder` | No | Absolute destination path on the machine running JDownloader. Applies to every link in this submission. |

A relative `downloadFolder` is rejected. If no folder is supplied, JDownloader applies its normal LinkGrabber destination rules.

### PowerShell example

```powershell
$body = @{
    links = "https://example.com/a`nhttps://example.com/b"
    downloadFolder = "C:\Downloads"
} | ConvertTo-Json

Invoke-RestMethod `
  -Method POST `
  -Uri "http://127.0.0.1:9667/downloads" `
  -Headers @{ "X-AppWork" = "1" } `
  -ContentType "application/json" `
  -Body $body
```

### curl example

```bash
curl -X POST "http://127.0.0.1:9667/downloads" \
  -H "X-AppWork: 1" \
  -H "Content-Type: application/json" \
  -d '{"links":"https://example.com/a\nhttps://example.com/b","downloadFolder":"C:\\Downloads"}'
```

### Success response

```json
{
  "jobId": "12345",
  "status": "accepted"
}
```

The response confirms that the asynchronous LinkGrabber crawl was queued. It does not confirm that JDownloader found a supported link or started downloading it.

The `jobId` identifies the crawl job, not an entry in the download list. Use the `id` returned by `GET /downloads` for retry, remove, and verify operations.

## List downloads

### Request

```http
GET /downloads?search=file&offset=0&limit=100
X-AppWork: 1
Host: 127.0.0.1:9667
```

All query parameters are optional.

| Parameter | Default | Rules | Description |
|---|---:|---|---|
| `search` | none | Text | Case-insensitive substring search across name, package name, host, and URL. |
| `offset` | `0` | `0`–`999999999` | Number of matching entries to skip. |
| `limit` | `100` | `1`–`500` | Maximum number of entries to return. |

### Example response

```json
[
  {
    "id": "42",
    "packageId": "7",
    "jobId": "12345",
    "name": "example.zip",
    "packageName": "example",
    "host": "example.com",
    "url": "https://example.com/example.zip",
    "downloadFolder": "C:\\Downloads",
    "bytesLoaded": 1024,
    "bytesTotal": 2048,
    "enabled": true,
    "running": false,
    "finished": false,
    "state": null
  }
]
```

`jobId` is `null` when a download was not associated with a submission job. Pagination is a live snapshot, so concurrent changes can shift later pages.

### PowerShell example

```powershell
Invoke-RestMethod `
  -Method GET `
  -Uri "http://127.0.0.1:9667/downloads?search=example&offset=0&limit=100" `
  -Headers @{ "X-AppWork" = "1" }
```

## Download actions

Every action path uses `POST`, the JSON content type, and a JSON object body. An empty object is sufficient:

```http
POST /downloads/{id}/retry
Content-Type: application/json
X-AppWork: 1

{}
```

The `{id}` is the string `id` from `GET /downloads` and must fit in a signed 64-bit integer.

| Endpoint | Behavior |
|---|---|
| `/downloads/{id}/retry` | Resume or retry the entry without resetting files, and start the normal scheduler. It may also start other eligible downloads. |
| `/downloads/{id}/remove` | Queue removal from the download list. Downloaded files are kept on disk. |
| `/downloads/{id}/verify` | Read a finished file and compare it with an available checksum. This is synchronous and may take a long time. |

Retry and remove responses report that the action was queued or accepted, not that it has already completed.

### PowerShell examples

```powershell
$headers = @{ "X-AppWork" = "1" }

Invoke-RestMethod -Method POST `
  -Uri "http://127.0.0.1:9667/downloads/42/retry" `
  -Headers $headers -ContentType "application/json" -Body "{}"

Invoke-RestMethod -Method POST `
  -Uri "http://127.0.0.1:9667/downloads/42/remove" `
  -Headers $headers -ContentType "application/json" -Body "{}"

Invoke-RestMethod -Method POST `
  -Uri "http://127.0.0.1:9667/downloads/42/verify" `
  -Headers $headers -ContentType "application/json" -Body "{}"
```

### Action success response

```json
{
  "status": "accepted"
}
```

## Verify statuses

Successful HTTP responses from the verify endpoint contain one of these status values:

| Status | Meaning |
|---|---|
| `match` | The calculated checksum matches the available expected checksum. |
| `mismatch` | The calculated checksum differs from the available expected checksum. |
| `no_checksum` | JDownloader has no usable checksum for the entry. |
| `file_missing` | The finished entry has no file at the expected output path. |

For `match` or `mismatch`, the response also includes:

```json
{
  "status": "match",
  "algorithm": "SHA256",
  "expected": "...",
  "actual": "..."
}
```

`algorithm` and hash values are returned only for a successful comparison. Verification is a snapshot and does not prevent later file changes.

## HTTP status codes

| Code | Meaning |
|---:|---|
| `200` | Request accepted or completed successfully. |
| `400` | Malformed JSON, invalid JSON object, incomplete body, invalid ID, invalid pagination, or invalid field value. |
| `403` | Browser-origin request or invalid Host in localhost-only mode. |
| `404` | Download ID not found. |
| `409` | Retry conflicts with the entry state, or verify is not valid for a running/unfinished entry or because the file changed during checking. |
| `413` | Request body exceeds 1 MiB. |
| `415` | Incorrect or unsupported content type/encoding. |
| `500` | Unable to queue an action or checksum calculation error. |

Errors use a JSON response such as:

```json
{
  "error": "links must be a non-empty string"
}
```

Verify-specific conflict/error statuses may be returned with HTTP `409` or `500`, for example:

```json
{
  "status": "changed"
}
```

## Submission behavior

- A submitted crawl can use JDownloader's normal LinkGrabber processing rules.
- Existing filters, duplicate handling, CAPTCHA prompts, offline links, and user settings still apply.
- The submission does not explicitly force downloads to start.
- Existing automatic-start or force-download settings may start them.
- Offline links can remain in LinkGrabber.
- If normal analysis finds no supported links, API submissions accept JDownloader's deep-analysis fallback; deep analysis does not guarantee a downloadable result.
- Other LinkGrabber jobs retain their normal confirmation behavior.

## Unsupported operations

Relocation of existing download entries and their files is not implemented by this API.

## Python examples

The repository includes Python 3 command-line examples using only the standard library:

```powershell
python examples/local_api/add_downloads.py "https://example.com/file" --folder "C:\Downloads"
python examples/local_api/list_downloads.py
python examples/local_api/list_downloads.py --host 192.168.1.10
python examples/local_api/retry_download.py 42
python examples/local_api/remove_download.py 42 --yes
python examples/local_api/verify_download.py 42 --timeout 1800
```

See `examples/local_api/README.md` for options and shell examples.
