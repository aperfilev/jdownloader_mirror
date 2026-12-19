#!/bin/sh
set -eu
. "$(dirname "$0")/common.sh"

folder=
if [ "${1:-}" = "--folder" ]; then
    if [ "$#" -lt 3 ] || [ -z "$2" ]; then
        echo "Usage: sh add_downloads.sh [--folder ABSOLUTE_FOLDER] URL [URL ...]" >&2
        exit 2
    fi
    folder=$2
    shift 2
fi
if [ "$#" -eq 0 ]; then
    echo "Usage: sh add_downloads.sh [--folder ABSOLUTE_FOLDER] URL [URL ...]" >&2
    exit 2
fi
submit_links "$folder" "$@"
