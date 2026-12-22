"""按时间记录 MelonHub 入口、业务库和缓存状态，不使用登录凭据。"""
import argparse
import datetime
import json
import time
from urllib.error import HTTPError
from urllib.parse import urlsplit
from urllib.request import urlopen


def check(base, path, timeout):
    start = time.monotonic()
    try:
        with urlopen(base + path, timeout=timeout) as response:
            raw = response.read(4096)
            if path == "/healthz":
                state = "UP" if raw.strip() == b"ok" else "UNEXPECTED_RESPONSE"
            else:
                body = json.loads(raw)
                if not isinstance(body, dict) or body.get("model") != "RBAC2":
                    state = "UNEXPECTED_RESPONSE"
                elif body.get("database") != "UP" or body.get("status") != "UP":
                    state = "NOT_READY"
                elif body.get("cache") != "UP":
                    state = "CACHE_DISABLED" if body.get("cache") == "DISABLED" else "CACHE_DEGRADED"
                else:
                    state = "UP"
    except HTTPError as error:
        state = f"HTTP_{error.code}"
    except (ValueError, OSError) as error:
        state = type(error).__name__
    return state, round((time.monotonic() - start) * 1000)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base", help="入口 URL，例如 http://127.0.0.1:5174")
    parser.add_argument("--count", type=int, default=1)
    parser.add_argument("--interval", type=int, default=3)
    parser.add_argument("--timeout", type=int, default=5)
    args = parser.parse_args()
    url = urlsplit(args.base)
    if (url.scheme not in ("http", "https") or not url.hostname or url.username is not None
            or url.query or url.fragment or url.path not in ("", "/")):
        parser.error("请提供无凭据、无路径的 MelonHub HTTP(S) 入口")
    if min(args.count, args.interval, args.timeout) < 1:
        parser.error("count、interval 和 timeout 必须为正整数")
    result = 0
    for i in range(args.count):
        timestamp = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
        for path in ("/healthz", "/api/health"):
            state, ms = check(args.base.rstrip("/"), path, args.timeout)
            print(timestamp, path, state, f"{ms}ms", flush=True)
            if state != "UP":
                result = max(result, 1 if state.startswith("CACHE_") else 2)
        if i + 1 < args.count:
            time.sleep(args.interval)
    return result


if __name__ == "__main__":
    raise SystemExit(main())
