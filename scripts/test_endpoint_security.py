#!/usr/bin/env python3
"""Probe local MCP endpoint browser-origin and CORS hardening."""

import argparse
import json
import sys
import urllib.error
import urllib.request


def request(url, method="GET", origin=None, payload=None):
    data = None
    headers = {}
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
        headers["Content-Type"] = "application/json"
    if origin is not None:
        headers["Origin"] = origin
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=5) as response:
            return response.status, {k.lower(): v for k, v in response.headers.items()}, response.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, {k.lower(): v for k, v in e.headers.items()}, e.read().decode("utf-8", "replace")


def check_endpoint(name, base):
    failures = []
    rpc = {"jsonrpc": "2.0", "id": 1, "method": "tools/list", "params": {}}
    checks = [
        ("health no-origin", f"{base}/health", "GET", None, None, 200, None),
        ("health localhost-origin", f"{base}/health", "GET", "http://localhost:5175", None, 200, "http://localhost:5175"),
        ("health evil-origin", f"{base}/health", "GET", "http://evil.example", None, 403, None),
        ("mcp no-origin", f"{base}/mcp", "POST", None, rpc, 200, None),
        ("mcp localhost-origin", f"{base}/mcp", "POST", "http://localhost:5175", rpc, 200, "http://localhost:5175"),
        ("mcp evil-origin", f"{base}/mcp", "POST", "http://evil.example", rpc, 403, None),
        ("mcp localhost-preflight", f"{base}/mcp", "OPTIONS", "http://localhost:5175", None, None, "http://localhost:5175"),
        ("mcp evil-preflight", f"{base}/mcp", "OPTIONS", "http://evil.example", None, 403, None),
    ]
    for label, url, method, origin, payload, expected, expected_cors in checks:
        status, headers, _body = request(url, method, origin, payload)
        cors = headers.get("access-control-allow-origin")
        status_ok = status == expected if expected is not None else status in {200, 204}
        cors_ok = cors == expected_cors
        ok = status_ok and cors_ok and cors != "*"
        print(f"{'PASS' if ok else 'FAIL'} {name} {label}: status={status} expected={expected or '200/204'} cors={cors!r}")
        if not ok:
            failures.append((name, label, status, expected, cors))
    return failures


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--plugin", default="http://127.0.0.1:5175")
    parser.add_argument("--launcher", default="http://127.0.0.1:5176")
    args = parser.parse_args()

    failures = []
    for name, base in (("plugin", args.plugin), ("launcher", args.launcher)):
        try:
            failures.extend(check_endpoint(name, base.rstrip("/")))
        except Exception as e:
            print(f"FAIL {name}: probe error: {e}")
            failures.append((name, "probe", "error", "reachable", None))

    if failures:
        print(f"endpoint security probes failed: {len(failures)}")
        return 1
    print("endpoint security probes passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
