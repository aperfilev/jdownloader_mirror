#!/bin/sh
set -eu
. "$(dirname "$0")/common.sh"

if [ "$#" -ne 1 ]; then
    echo "Usage: sh retry_download.sh DOWNLOAD_ID" >&2
    exit 2
fi
validate_id "$1"
api_post "/downloads/$1/retry" '{}'
