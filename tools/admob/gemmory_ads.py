#!/usr/bin/env python3
"""gemmory_ads: Gemmory's ad impressions and estimated earnings for today, this week, this month and all time.

Reads the AdMob API's mediation report (AdMob Network plus Unity bidding, as AdMob's home page totals them), read-only
scope, in the account's currency and time zone. Standard library only.

Setup, once:
  1. A Google Cloud OAuth client of type "Desktop app" in a project with the AdMob API enabled; download its JSON to
     ~/.config/gemmory_ads/client_secret.json.
  2. `gemmory_ads --login` opens the browser for Google's consent (scope admob.readonly) and keeps the refresh token in
     ~/.config/gemmory_ads/token.json (mode 600).

Usage:
  gemmory_ads            the four periods
  gemmory_ads --days 14  plus a day-by-day table of the last 14 days
"""

from __future__ import annotations

import argparse
import base64
import datetime as dt
import hashlib
import http.server
import json
import os
import secrets
import socket
import sys
import threading
import urllib.error
import urllib.parse
import urllib.request
import webbrowser
from pathlib import Path

PUBLISHER = "pub-5739296020070844"
APP_ID = "ca-app-pub-5739296020070844~9297489171"
SCOPE = "https://www.googleapis.com/auth/admob.readonly"
CONFIG = Path(os.environ.get("GEMMORY_ADS_HOME", Path.home() / ".config" / "gemmory_ads"))
CLIENT_FILE = CONFIG / "client_secret.json"
TOKEN_FILE = CONFIG / "token.json"
AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
TOKEN_URL = "https://oauth2.googleapis.com/token"
REPORT_URL = f"https://admob.googleapis.com/v1/accounts/{PUBLISHER}/mediationReport:generate"
# Ads went live with 1.0.5 on 2026-11-25; earlier days only add zero rows.
ALL_TIME_START = dt.date(2026, 11, 1)


def fail(message: str) -> "None":
    print(f"gemmory_ads: {message}", file=sys.stderr)
    sys.exit(1)


def client() -> dict:
    if not CLIENT_FILE.exists():
        fail(f"no OAuth client at {CLIENT_FILE} (see --help for setup)")
    data = json.loads(CLIENT_FILE.read_text())
    return data.get("installed") or data.get("web") or data


def post_form(url: str, fields: dict) -> dict:
    body = urllib.parse.urlencode(fields).encode()
    try:
        with urllib.request.urlopen(urllib.request.Request(url, data=body), timeout=30) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        fail(f"token request failed: {e.code} {e.read().decode(errors='replace')[:300]}")


def save_token(token: dict) -> None:
    CONFIG.mkdir(parents=True, exist_ok=True)
    TOKEN_FILE.write_text(json.dumps(token))
    TOKEN_FILE.chmod(0o600)


def login() -> None:
    """Loopback OAuth with PKCE: Google redirects to a local port with the code."""
    c = client()
    verifier = secrets.token_urlsafe(64)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    state = secrets.token_urlsafe(16)
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    redirect = f"http://127.0.0.1:{port}"
    got: dict = {}

    class Handler(http.server.BaseHTTPRequestHandler):
        def do_GET(self):  # noqa: N802
            q = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            if q.get("state", [""])[0] == state:
                got.update({k: v[0] for k, v in q.items()})
            self.send_response(200)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.end_headers()
            self.wfile.write("gemmory_ads: signed in, you can close this tab.".encode())

        def log_message(self, *args):
            pass

    server = http.server.HTTPServer(("127.0.0.1", port), Handler)
    thread = threading.Thread(target=server.handle_request, daemon=True)
    thread.start()
    url = AUTH_URL + "?" + urllib.parse.urlencode({
        "client_id": c["client_id"], "redirect_uri": redirect, "response_type": "code", "scope": SCOPE,
        "access_type": "offline", "prompt": "consent", "state": state,
        "code_challenge": challenge, "code_challenge_method": "S256",
    })
    print("Opening the browser for Google sign-in (AdMob, read-only)...")
    webbrowser.open(url)
    thread.join(timeout=300)
    server.server_close()
    if "code" not in got:
        fail(f"no sign-in received{': ' + got['error'] if 'error' in got else ''}")
    token = post_form(TOKEN_URL, {
        "client_id": c["client_id"], "client_secret": c.get("client_secret", ""), "code": got["code"],
        "code_verifier": verifier, "grant_type": "authorization_code", "redirect_uri": redirect,
    })
    if "refresh_token" not in token:
        fail("Google returned no refresh token; run --login again")
    save_token({"refresh_token": token["refresh_token"]})
    print(f"Signed in. Token kept in {TOKEN_FILE}.")


def access_token() -> str:
    if not TOKEN_FILE.exists():
        fail("not signed in: run `gemmory_ads --login` first")
    c = client()
    refresh = json.loads(TOKEN_FILE.read_text())["refresh_token"]
    token = post_form(TOKEN_URL, {
        "client_id": c["client_id"], "client_secret": c.get("client_secret", ""),
        "refresh_token": refresh, "grant_type": "refresh_token",
    })
    return token["access_token"]


def ymd(d: dt.date) -> dict:
    return {"year": d.year, "month": d.month, "day": d.day}


def daily_rows(token: str, start: dt.date, end: dt.date) -> tuple[dict, str]:
    """{date: (impressions, earnings in account currency)} for Gemmory, and the currency code."""
    spec = {"reportSpec": {
        "dateRange": {"startDate": ymd(start), "endDate": ymd(end)},
        "dimensions": ["DATE"],
        "metrics": ["IMPRESSIONS", "ESTIMATED_EARNINGS"],
        "dimensionFilters": [{"dimension": "APP", "matchesAny": {"values": [APP_ID]}}],
    }}
    req = urllib.request.Request(REPORT_URL, data=json.dumps(spec).encode(), method="POST", headers={
        "Authorization": f"Bearer {token}", "Content-Type": "application/json",
    })
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            parts = json.load(r)
    except urllib.error.HTTPError as e:
        fail(f"AdMob API: {e.code} {e.read().decode(errors='replace')[:400]}")
    days: dict = {}
    currency = "EUR"
    for part in parts:
        if "header" in part:
            currency = part["header"].get("localizationSettings", {}).get("currencyCode", currency)
        row = part.get("row")
        if not row:
            continue
        day = dt.datetime.strptime(row["dimensionValues"]["DATE"]["value"], "%Y%m%d").date()
        m = row.get("metricValues", {})
        impressions = int(m.get("IMPRESSIONS", {}).get("integerValue", 0))
        earnings = int(m.get("ESTIMATED_EARNINGS", {}).get("microsValue", 0)) / 1_000_000
        days[day] = (impressions, earnings)
    return days, currency


def total(days: dict, start: dt.date, end: dt.date) -> tuple[int, float]:
    picked = [v for d, v in days.items() if start <= d <= end]
    return sum(v[0] for v in picked), sum(v[1] for v in picked)


def main() -> None:
    parser = argparse.ArgumentParser(prog="gemmory_ads", description="Gemmory ad impressions and estimated earnings.")
    parser.add_argument("--login", action="store_true", help="sign in to AdMob (read-only) and keep the token")
    parser.add_argument("--days", type=int, default=0, help="also list the last N days one by one")
    args = parser.parse_args()
    if args.login:
        login()
        return
    today = dt.date.today()
    days, currency = daily_rows(access_token(), ALL_TIME_START, today)
    periods = [
        ("Today", today, today),
        ("This week", today - dt.timedelta(days=today.weekday()), today),
        ("This month", today.replace(day=1), today),
        ("All time", ALL_TIME_START, today),
    ]
    print(f"Gemmory ads ({currency}, estimated; AdMob + Unity bidding)\n")
    print(f"{'':<12}{'Ads seen':>10}{'Earned':>12}")
    for name, start, end in periods:
        impressions, earnings = total(days, start, end)
        print(f"{name:<12}{impressions:>10}{earnings:>12.2f}")
    if args.days > 0:
        print(f"\n{'Day':<12}{'Ads seen':>10}{'Earned':>12}")
        for i in range(args.days - 1, -1, -1):
            d = today - dt.timedelta(days=i)
            impressions, earnings = days.get(d, (0, 0.0))
            print(f"{d.isoformat():<12}{impressions:>10}{earnings:>12.2f}")
    print("\nToday's numbers lag by a few hours; AdMob finalizes earnings at the month's end.")


if __name__ == "__main__":
    main()
