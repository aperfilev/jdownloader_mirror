"""Submit a few small public files to a running JDownloader."""

import sys

from api_client import parser, request


SAMPLE_LINKS = (
    "https://www.w3.org/robots.txt",
    "https://www.rfc-editor.org/rfc/rfc1149.txt",
    "https://www.rfc-editor.org/rfc/rfc2324.txt",
    "https://www.rfc-editor.org/rfc/rfc3514.txt",
)


def main():
    cli = parser("Submit sample downloads to JDownloader's local download API.")
    cli.add_argument("--folder", help="absolute download directory on the JDownloader machine")
    args = cli.parse_args()
    body = {"links": "\n".join(SAMPLE_LINKS)}
    if args.folder is not None:
        body["downloadFolder"] = args.folder
    return request(args, "/downloads", body)


if __name__ == "__main__":
    sys.exit(main())
