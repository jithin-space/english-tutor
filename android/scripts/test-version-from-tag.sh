#!/usr/bin/env bash
# Tests for version-from-tag.sh. Run from anywhere.
set -euo pipefail
script="$(dirname "$0")/version-from-tag.sh"
failures=0

expect() {
  local tag="$1" want="$2" got
  got="$("$script" "$tag" | tr '\n' ' ')"
  if [[ "$got" != "$want" ]]; then
    echo "FAIL $tag: got '$got', want '$want'"
    failures=$((failures + 1))
  fi
}

expect_error() {
  if "$script" "$1" >/dev/null 2>&1; then
    echo "FAIL $1: expected an error"
    failures=$((failures + 1))
  fi
}

expect v0.1.0 "VERSION_NAME=0.1.0 VERSION_CODE=1000 "
expect v0.1.1 "VERSION_NAME=0.1.1 VERSION_CODE=1001 "
expect v1.2.3 "VERSION_NAME=1.2.3 VERSION_CODE=1002003 "
expect v0.10.0 "VERSION_NAME=0.10.0 VERSION_CODE=10000 "
expect v0.08.0 "VERSION_NAME=0.8.0 VERSION_CODE=8000 "
expect_error 0.1.0
expect_error v0.1
expect_error v0.1.0-rc1
expect_error v0.1000.0
expect_error ""

# A later tag must always get a higher versionCode.
code() { "$script" "$1" | sed -n 's/^VERSION_CODE=//p'; }
previous=0
for tag in v0.1.0 v0.1.1 v0.2.0 v0.10.0 v1.0.0 v1.0.1 v2.0.0; do
  current="$(code "$tag")"
  if ((current <= previous)); then
    echo "FAIL $tag: versionCode $current is not above $previous"
    failures=$((failures + 1))
  fi
  previous="$current"
done

if ((failures > 0)); then
  echo "$failures failure(s)"
  exit 1
fi
echo "version-from-tag: all tests passed"
