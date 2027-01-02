# Aplin

An Android app that lists the installed apps, for example those that can be disabled. It has two flavors: `play` for Google Play, with ads, and `foss` for F-Droid, without them. README.md describes both, the build and the tests. This file holds what is easy to get wrong.

## Rules

- **`foss` has no network permission, no ads and nothing proprietary.** F-Droid builds it from this source and compares the result with the released APK, so its build must also stay reproducible. Ads and their permissions belong in `app/src/play/` and `play` dependencies only.
- **A change to a screen or a feature includes its acceptance test and its row in `acceptance/CHECKLIST.md`** (in Japanese). CI checks that both name the same tests. Both flavors have to pass.
- **A change to the acceptance or update tests is tried on a broken app before the pull request.** Push the branch, start `break-check.yml` on it and read why each test failed. CI fails until then. A new test gets a break of its own in `breaks.json`.
- **A change to what the app keeps (settings, records, permissions, widgets, tiles) includes its test in `update/` and its row in `update/CHECKLIST.md`** (in Japanese).
- **A change to logic includes a unit test** that fails without the change. There is no coverage target, so do not add tests that only repeat the code.
- **The rules for "Maybe Disableable Apps" copy Android's own settings app.** Take a change from the source of Android, for each version, and record it in `docs/disable-button/`. Do not guess from one device. CI then compares every system app with the real button.
- **The records of the release builds change only on purpose.** `app/play-release-manifest.xml`, `app/foss-release-manifest.xml` and `app/gradle.lockfile` hold their permissions, components and libraries. When the Guardrails check fails, find the cause first. Update a record only if the change is intended, and name it in the pull request. Do not silence a finding to get green.
- **Raising `versionCode` includes release notes** in `metadata/ja-JP/changelogs/<versionCode>.txt` and `metadata/en-US/changelogs/<versionCode>.txt`, up to 500 characters each. List only what users notice, compared with the version now on Google Play, as plain `*` bullets. F-Droid shows the same text, so it has to be true for both flavors. In Japanese, call the list by its name in the app, 「無効にできる可能性があるアプリ」.
- **Screens follow Material Design** and stay simple.
- **Texts that users read are short and plain**, in Japanese and English: name the feature, then stop. No slogans, and no explanation of what the screen already shows.
- **Releases are made outside this repository.** Do not create tags or GitHub Releases, and do not add signing keys or publishing steps. [docs/fdroid-release.md](docs/fdroid-release.md) has the order.
- **GitHub Actions are pinned to a commit hash**, with the version in a comment. Keep that for new ones.

## Good to know

- A new version number goes in `app/build.gradle.kts` and in the expected values of `scripts/verify-foss-apk.sh`.
- A new or updated library also changes the license texts, which the build checks. Follow `licenses/README.md`, and update `DEPENDENCIES.md`.
- `metadata/` is the listing on F-Droid. Keep texts that are true only for Google Play out of it.
- A `play` release build needs real ad ids in `ads.properties`. Use `-PallowTestAds=true` instead, and never commit that file.
- The list has to be right when the user comes back from Android's settings, also after a rotation there or in split screen.

## Check your work

JDK 17 and Android SDK 37.

```sh
./gradlew ktlintCheck testPlayDebugUnitTest testFossDebugUnitTest
./gradlew -PallowTestAds=true lintPlayRelease lintFossRelease
./gradlew assembleFossRelease && sh scripts/verify-foss-apk.sh
```

Run what fits the change. A change to documents alone needs no Gradle run. The acceptance tests need an emulator and run in CI for every pull request, so let CI run them, then read its result. When a test fails, fix the cause. Do not skip, loosen or delete the test to get green.

## Commits and pull requests

- Commit subjects are short English imperatives. Titles and bodies of pull requests are in English.
- In the body, say what changes for users, what you checked and how, and what nobody has checked yet, such as a real device. For a changed screen, add pictures from before and after.

## Code Review Rules

- **`foss` stays free.** Flag a change that can bring a network permission, ads, Google Play services or another proprietary library into `foss`, or that makes its build depend on the time or the machine. The same things in `play` are fine.
- **Wrong "Maybe Disableable Apps".** Flag a change to these rules that does not name the Android source it follows, or that applies a rule to versions of Android that do not have it. The known differences in `DisableButtonTest` are accepted.
- **Tests that stop testing.** Flag a changed behavior without a change in `acceptance/` or `update/`, and an assertion or a wait that was loosened so that a broken app would pass. Changes that users cannot notice need no new acceptance test.
