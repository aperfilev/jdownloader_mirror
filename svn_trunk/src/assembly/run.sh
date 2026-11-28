#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
cd "$ROOT"
exec java "-DROOT=$ROOT" -jar "$ROOT/JDownloader-sources.jar" "$@"
