#!/bin/sh

API_PORT=${JD_API_PORT:-9667}
API_TIMEOUT=${JD_API_TIMEOUT:-300}
API_HOST=${JD_API_HOST:-127.0.0.1}
case "$API_HOST" in
    *[!A-Za-z0-9.:-]*|'') echo "JD_API_HOST must be a hostname or IP address" >&2; exit 2 ;;
esac
case "$API_HOST" in
    *:*) API_HOST="[$API_HOST]" ;;
esac
case "$API_PORT" in
    ''|*[!0-9]*) echo "JD_API_PORT must be an integer between 1 and 65535" >&2; exit 2 ;;
esac
if [ "${#API_PORT}" -gt 5 ] || [ "$API_PORT" -lt 1 ] || [ "$API_PORT" -gt 65535 ]; then
    echo "JD_API_PORT must be an integer between 1 and 65535" >&2
    exit 2
fi
API_URL="http://$API_HOST:$API_PORT"

api_get() {
    curl --silent --show-error --fail-with-body --noproxy '*' --max-time "$API_TIMEOUT" \
        --header 'X-AppWork: 1' "$@"
}

api_post() {
    curl --silent --show-error --fail-with-body --noproxy '*' --max-time "$API_TIMEOUT" \
        --header 'X-AppWork: 1' --header 'Content-Type: application/json' \
        --data-binary "$2" "$API_URL$1"
}

validate_id() {
    case "$1" in
        ''|*[!0-9]*) echo "Download ID must contain only digits" >&2; exit 2 ;;
    esac
}

submit_links() {
    folder=$1
    shift
    body=$(python3 -c '
import json, sys
body = {"links": "\n".join(sys.argv[2:])}
if sys.argv[1]:
    body["downloadFolder"] = sys.argv[1]
print(json.dumps(body, ensure_ascii=True))
' "$folder" "$@") || exit 1
    api_post /downloads "$body"
}
