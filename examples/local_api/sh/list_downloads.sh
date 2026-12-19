#!/bin/sh
set -eu
. "$(dirname "$0")/common.sh"

if [ "$#" -gt 3 ]; then
    echo "Usage: sh list_downloads.sh [SEARCH [OFFSET [LIMIT]]]" >&2
    exit 2
fi
api_get --get --data-urlencode "search=${1:-}" --data-urlencode "offset=${2:-0}" \
    --data-urlencode "limit=${3:-100}" "$API_URL/downloads"
