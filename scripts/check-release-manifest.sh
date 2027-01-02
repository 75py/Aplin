#!/usr/bin/env bash
# Compares the manifest inside the built release APKs with app/play-release-manifest.xml and
# app/foss-release-manifest.xml. Permissions, and the
# screens and services that other apps can open, cannot change without a change of these files.
#
#   scripts/check-release-manifest.sh           fails if they differ
#   scripts/check-release-manifest.sh --update  writes the files
set -euo pipefail
cd "$(dirname "$0")/.."

failed=0
for flavor in play foss; do
    apk=app/build/outputs/apk/$flavor/release/app-$flavor-release-unsigned.apk
    recorded=app/$flavor-release-manifest.xml
    current=app/build/$flavor-release-manifest.xml

    # Leaves out the version numbers of the app and the SDK it was built with, and the numbers of
    # resources, which change with every new text or icon.
    # Some versions of apkanalyzer print an empty text as its position, such as @string/0x21.
    "$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer" manifest print "$apk" |
        sed -E -e '/android:version(Code|Name)=|android:compileSdkVersion(Codename)?=/d' \
            -e 's/ ?platformBuildVersion(Code|Name)="[^"]*"//' -e 's/@ref\/0x[0-9a-f]+/@ref/' \
            -e 's/="@string\/0x[0-9a-f]+"/=""/' \
            -e '/^[[:space:]]*$/d' > "$current"

    # An empty or broken answer must not pass, nor become the record.
    grep -q '<application' "$current"

    if [[ "${1:-}" == --update ]]; then
        cp "$current" "$recorded"
    elif ! diff -u "$recorded" "$current"; then
        echo "::error::The manifest of the $flavor release build is not the recorded one. If the change is intended, run scripts/check-release-manifest.sh --update"
        failed=1
    fi
done
exit $failed
