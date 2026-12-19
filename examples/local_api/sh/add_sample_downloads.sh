#!/bin/sh
set -eu
. "$(dirname "$0")/common.sh"

folder=
if [ "$#" -gt 0 ]; then
    if [ "$#" -ne 2 ] || [ "$1" != "--folder" ] || [ -z "$2" ]; then
        echo "Usage: sh add_sample_downloads.sh [--folder ABSOLUTE_FOLDER]" >&2
        exit 2
    fi
    folder=$2
fi
submit_links "$folder" \
    'https://www.w3.org/robots.txt' \
    'https://www.rfc-editor.org/rfc/rfc1149.txt' \
    'https://www.rfc-editor.org/rfc/rfc2324.txt' \
    'https://www.rfc-editor.org/rfc/rfc3514.txt'
