#!/usr/bin/env bash
# Prints VERSION_NAME and VERSION_CODE for a release tag such as v1.2.3.
#   VERSION_NAME = the tag without the leading "v" (1.2.3)
#   VERSION_CODE = major * 1000000 + minor * 1000 + patch (1002003)
# Android only installs an update with a higher versionCode, so a later tag always gets a higher code.
set -euo pipefail

tag="${1:?usage: version-from-tag.sh vMAJOR.MINOR.PATCH}"
if [[ ! "$tag" =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]]; then
  echo "error: release tags must look like v1.2.3, got '$tag'" >&2
  exit 1
fi
major=$((10#${BASH_REMATCH[1]}))
minor=$((10#${BASH_REMATCH[2]}))
patch=$((10#${BASH_REMATCH[3]}))
if ((minor > 999 || patch > 999 || major > 2000)); then
  echo "error: '$tag' is out of range (minor and patch up to 999, major up to 2000)" >&2
  exit 1
fi
echo "VERSION_NAME=${major}.${minor}.${patch}"
echo "VERSION_CODE=$((major * 1000000 + minor * 1000 + patch))"
