#!/bin/sh
# Builds the FOSS APK from the tagged commit and signs it so that F-Droid can
# verify it against its own build. See docs/fdroid-release.md.

set -eu

fail() {
    echo "FOSS release build failed: $*" >&2
    exit 1
}

[ "$#" -eq 2 ] || fail "usage: $0 <keystore> <key alias>"
[ -f "$1" ] || fail "keystore not found: $1"
keystore=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
key_alias=$2

cd "$(dirname "$0")/.."

version=$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' app/build.gradle.kts)
[ -n "$version" ] || fail "versionName not found in app/build.gradle.kts"

# The APK embeds the commit hash, so F-Droid must build exactly this commit.
changes=$(git status --porcelain --untracked-files=normal) || fail "git status failed"
[ -z "$changes" ] || fail "the working tree has uncommitted or untracked files"
tag_commit=$(git rev-parse -q --verify "refs/tags/$version^{commit}") || fail "tag $version does not exist"
[ "$(git rev-parse HEAD)" = "$tag_commit" ] || fail "HEAD is not the commit tagged $version"

sdk_root=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[ -n "$sdk_root" ] || fail "set ANDROID_HOME to the Android SDK directory"
# --alignment-preserved needs build-tools 35 or later.
apksigner="$sdk_root/build-tools/36.0.0/apksigner"
[ -x "$apksigner" ] || fail "install build-tools 36.0.0: $apksigner not found"

./gradlew clean :app:clean
./gradlew --no-build-cache assembleFossRelease
unsigned=app/build/outputs/apk/foss/release/app-foss-release-unsigned.apk
sh scripts/verify-foss-apk.sh "$unsigned"

out_dir=app/build/outputs/fdroid
signed="$out_dir/aplin-foss-$version.apk"
mkdir -p "$out_dir"
# v1 signatures add files to the APK, and without --alignment-preserved apksigner
# realigns it. Either one makes F-Droid's signature-copy verification fail.
"$apksigner" sign \
    --ks "$keystore" --ks-key-alias "$key_alias" \
    --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true \
    --v4-signing-enabled false --alignment-preserved \
    --out "$signed" "$unsigned"
certificates=$("$apksigner" verify --print-certs "$signed") || fail "the signed APK does not verify"
fingerprint=$(printf '%s\n' "$certificates" | sed -n 's/^.*certificate SHA-256 digest: \([0-9a-f]*\)$/\1/p')
# Exactly one 64-digit value; more than one line or an empty result fails here.
[ "${#fingerprint}" -eq 64 ] || fail "could not read a single certificate SHA-256 from apksigner"

echo "Signed APK: $signed"
echo "Certificate SHA-256: $fingerprint"
