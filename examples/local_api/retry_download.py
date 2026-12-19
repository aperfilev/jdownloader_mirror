"""Queue a non-destructive retry for a download entry."""

import sys

from api_client import download_id, parser, request


def main():
    cli = parser("Retry an enabled, unfinished download without resetting its files.")
    cli.add_argument("id", type=download_id, help="download ID from list_downloads.py")
    args = cli.parse_args()
    return request(args, "/downloads/{}/retry".format(args.id), {})


if __name__ == "__main__":
    sys.exit(main())
