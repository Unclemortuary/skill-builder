#!/bin/bash
# Prints a login link for an email address. No email is sent: the app, started with
# the "local" profile, writes each link to a file and this script reads it from there.
#
# Usage: scripts/login-link.sh <email>

app_url=${APP_URL:-http://localhost:8080}
link_file=${LOGIN_LINK_FILE:-$(dirname "$0")/../target/login-links.log}

fail() {
  echo "$1" >&2
  exit 1
}

[[ $# -eq 1 ]] || fail "Usage: $0 <email>"

work=$(mktemp -d) || exit 1
trap 'rm -rf "$work"' EXIT

# Any response sets the CSRF cookie, which the request below has to send back.
curl -s -o /dev/null -c "$work/cookies" "$app_url/api/account" ||
  fail "Cannot reach the app at $app_url. Is it running?"
csrf_token=$(awk '$6 == "XSRF-TOKEN" { print $7 }' "$work/cookies")

# Only lines added after this point count, so that an old link is never printed.
lines_before=0
[[ -f $link_file ]] && lines_before=$(wc -l <"$link_file")

status=$(curl -s -o "$work/response" -w '%{http_code}' -b "$work/cookies" \
  -H "X-XSRF-TOKEN: $csrf_token" --data-urlencode "username=$1" "$app_url/api/login-links")

[[ $status != 400 ]] || fail "$(sed -E 's/.*"detail":"([^"]*)".*/\1/' "$work/response")"
[[ $status == 202 ]] || fail "The app at $app_url answered with status $status."

# The email goes to the app as typed, and the app alone trims and lowercases it. So the
# link is not looked up by email: it is the one this request just added.
link=$(tail -n "+$((lines_before + 1))" "$link_file" 2>/dev/null | tail -n 1 | cut -f 2)

[[ -n $link ]] || fail "No link appeared in $link_file. Was the app started with the local profile?"
echo "$link"
