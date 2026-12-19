"""Submit links for asynchronous crawling and confirmation."""

import sys

from api_client import parser, request


def main():
    cli = parser("Submit links to JDownloader's local download API.")
    cli.add_argument("links", nargs="+", help="one or more links to crawl")
    cli.add_argument("--folder", help="absolute download directory on the JDownloader machine")
    args = cli.parse_args()
    body = {"links": "\n".join(args.links)}
    if args.folder is not None:
        body["downloadFolder"] = args.folder
    return request(args, "/downloads", body)


if __name__ == "__main__":
    sys.exit(main())
