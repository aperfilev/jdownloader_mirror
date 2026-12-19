"""List or search download entries."""

import sys
from urllib.parse import urlencode

from api_client import parser, request


def main():
    cli = parser("List or search JDownloader's download list.")
    cli.add_argument("--search", help="case-insensitive substring to search for")
    cli.add_argument("--offset", type=int, default=0, help="number of matches to skip")
    cli.add_argument("--limit", type=int, default=100, help="maximum results (1-500)")
    args = cli.parse_args()
    if not 0 <= args.offset <= 999999999:
        cli.error("--offset must be between 0 and 999999999")
    if not 1 <= args.limit <= 500:
        cli.error("--limit must be between 1 and 500")
    query = {"offset": args.offset, "limit": args.limit}
    if args.search is not None:
        query["search"] = args.search
    return request(args, "/downloads?" + urlencode(query))


if __name__ == "__main__":
    sys.exit(main())
