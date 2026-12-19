"""Verify a completed download against its available checksum."""

import sys

from api_client import download_id, parser, request


def main():
    cli = parser("Verify a completed download against its available checksum.")
    cli.add_argument("id", type=download_id, help="download ID from list_downloads.py")
    args = cli.parse_args()
    return request(args, "/downloads/{}/verify".format(args.id), {})


if __name__ == "__main__":
    sys.exit(main())
