#!/bin/sh
set -eu
. "$(dirname "$0")/common.sh"

if [ "$#" -ne 2 ] || [ "$2" != "--yes" ]; then
    echo "Usage: sh remove_download.sh DOWNLOAD_ID --yes" >&2
    exit 2
fi
validate_id "$1"
api_post "/downloads/$1/remove" '{}'
