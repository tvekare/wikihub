#!/usr/bin/env bash
#
# Fails if an APK is not an APK.
#
# A build can report success and still write one without AndroidManifest.xml or
# resources.arsc: the linked resources exist, but packaging drops them. Android then
# refuses to install it. Cheap to check, expensive to publish.
set -euo pipefail

apk=${1:?usage: check-apk.sh path/to/app.apk}
[ -f "$apk" ] || { echo "no such APK: $apk" >&2; exit 1; }

# WIKIHUB_AAPT2 exists for hosts that cannot run Google's binary (NixOS without nix-ld).
aapt2=${WIKIHUB_AAPT2:-$(find "${ANDROID_HOME:-/nonexistent}/build-tools" -name aapt2 -type f 2>/dev/null | sort -r | head -1)}
[ -n "$aapt2" ] || { echo "no aapt2 under ${ANDROID_HOME:-unset}/build-tools" >&2; exit 1; }

# aapt2 reads the manifest and the resource table; it fails on an APK missing either.
if ! badging=$("$aapt2" dump badging "$apk" 2>&1); then
  echo "$apk is not a readable APK:" >&2
  echo "$badging" >&2
  exit 1
fi
grep -q "^package: name='dev.wikihub'" <<<"$badging" || { echo "$apk has the wrong package:" >&2; echo "$badging" >&2; exit 1; }
grep -q "^launchable-activity: name='dev.wikihub.MainActivity'" <<<"$badging" || { echo "$apk has no launchable MainActivity:" >&2; echo "$badging" >&2; exit 1; }

size=$(wc -c < "$apk")
# A legitimate build is several MB of Compose runtime; a tiny APK is a packaging bug.
[ "$size" -gt 5000000 ] || { echo "$apk is only $size bytes; resources are missing" >&2; exit 1; }

echo "$apk ok: $size bytes, $(grep -oE "versionName='[^']*'" <<<"$badging")"
