"""Shared HTTP and command-line helpers for the local API examples."""

import argparse
import ipaddress
import json
import re
import sys
from urllib.error import HTTPError, URLError
from urllib.request import ProxyHandler, Request, build_opener


def positive_timeout(value):
    try:
        timeout = float(value)
    except ValueError as exc:
        raise argparse.ArgumentTypeError("timeout must be a positive number") from exc
    if not 0 < timeout < float("inf"):
        raise argparse.ArgumentTypeError("timeout must be a positive finite number")
    return timeout


def port_number(value):
    try:
        port = int(value)
    except ValueError as exc:
        raise argparse.ArgumentTypeError("port must be an integer") from exc
    if not 1 <= port <= 65535:
        raise argparse.ArgumentTypeError("port must be between 1 and 65535")
    return port


def download_id(value):
    if not value.isascii() or not value.isdecimal() or len(value) > 19 or int(value) > 9223372036854775807:
        raise argparse.ArgumentTypeError("download ID must be a non-negative 64-bit integer")
    return value


def host_name(value):
    try:
        address = ipaddress.ip_address(value)
        return "[{}]".format(value) if address.version == 6 else value
    except ValueError:
        if not re.fullmatch(r"[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?", value):
            raise argparse.ArgumentTypeError("host must be a hostname or IP address")
        return value


def parser(description):
    result = argparse.ArgumentParser(description=description)
    result.add_argument("--host", type=host_name, default="127.0.0.1", help="JDownloader hostname or IP address (default: 127.0.0.1)")
    result.add_argument("--port", type=port_number, default=9667, help="local API port (default: 9667)")
    result.add_argument("--timeout", type=positive_timeout, default=300, help="request timeout in seconds (default: 300)")
    return result


def request(args, path, body=None):
    data = None if body is None else json.dumps(body, ensure_ascii=False).encode("utf-8")
    headers = {"X-AppWork": "1"}
    if body is not None:
        headers["Content-Type"] = "application/json"
    req = Request(
        "http://{}:{}{}".format(args.host, args.port, path),
        data=data,
        headers=headers,
        method="GET" if body is None else "POST",
    )
    try:
        with build_opener(ProxyHandler({})).open(req, timeout=args.timeout) as response:
            result = json.load(response)
    except HTTPError as exc:
        detail = exc.read().decode("utf-8", errors="replace")
        print("HTTP {}: {}".format(exc.code, detail), file=sys.stderr)
        return 1
    except (URLError, OSError, ValueError) as exc:
        print("API request failed: {}".format(exc), file=sys.stderr)
        return 1
    print(json.dumps(result, indent=2))
    return 0
