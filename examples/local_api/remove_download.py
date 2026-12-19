"""Remove a download entry while retaining its files."""

import sys

from api_client import download_id, parser, request


def main():
    cli = parser("Remove a download entry from the list; its files are kept.")
    cli.add_argument("id", type=download_id, help="download ID from list_downloads.py")
    cli.add_argument("--yes", action="store_true", help="confirm removal of the list entry")
    args = cli.parse_args()
    if not args.yes:
        cli.error("pass --yes to confirm removal of the list entry")
    return request(args, "/downloads/{}/remove".format(args.id), {})


if __name__ == "__main__":
    sys.exit(main())
