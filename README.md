# Aplin

## Introduction

Aplin is an Android application manager that provides a comprehensive list of installed applications on your device. With Aplin, you can easily view:

- Apps that can be uninstalled
- Apps that can be disabled
- Already disabled apps

Simplify your device management with Aplin!

## Download

Aplin has two distribution variants:

| Variant | Application ID | Intended channel | Ads and privacy messaging |
| --- | --- | --- | --- |
| `play` | `com.nagopy.android.aplin` | Google Play, Japan | AdMob and Google's UMP |
| `foss` | `com.nagopy.android.aplin.foss` | F-Droid, worldwide | No ads, UMP, Google Play Services runtime, or network permissions |

The Play release is available [on Google Play](https://play.google.com/store/apps/details?id=com.nagopy.android.aplin). F-Droid metadata is maintained in the supported root layout under `metadata/<locale>`. F-Droid releases are signed with the developer's own key and verified by F-Droid as reproducible builds; see the [release procedure (Japanese)](docs/fdroid-release.md).

## Build

```sh
./gradlew testPlayDebugUnitTest testFossDebugUnitTest
./gradlew lintPlayRelease lintFossRelease
./gradlew bundlePlayRelease
./gradlew assembleFossRelease
sh scripts/verify-foss-apk.sh
```

Play release requires a local, untracked `ads.properties` containing correctly formatted real `appId` and `unitId` values. For non-publishable local or CI checks only, pass `-PallowTestAds=true`; Play debug uses Google's official test IDs. FOSS artifacts do not use or package values from this file. `bundlePlayRelease` is unsigned unless a signing configuration is supplied separately.

The open source license screen reads Cash App Licensee's bundled dependency catalog offline and provides a separate view of complete bundled third-party license and notice texts. The texts include upstream archive notices, reviewed supplemental copyright/NOTICE files, Google SDK third-party notices in Play, and Android robot artwork attribution. Licensee itself is not an application runtime dependency. See [license provenance and update instructions](licenses/README.md).

## Privacy and variants

Both variants use `QUERY_ALL_PACKAGES` only to enumerate and classify packages already installed on the device. Neither variant automatically collects the installed-app list or uploads it in the background. If you explicitly choose Share, package names in the shared list are sent to the external share target you select. A user-initiated web search sends one app label and package name in an `ACTION_WEB_SEARCH` intent to another installed handler; Aplin does not perform the web request itself.

The Play build adds AdMob and Google's UMP consent flow, plus its Play-only network permissions and advertising runtime. The FOSS build has none of those dependencies or advertising metadata. Its dependency license catalog is generated at build time and displayed offline from `assets/app/cash/licensee/artifacts.json`; Licensee is not an application runtime dependency.

The common launcher artwork and F-Droid metadata icon are documented in [ASSET-LICENSES.md](ASSET-LICENSES.md). The F-Droid listing metadata is kept under `metadata/<locale>`, separate from the texts and images of the Google Play page under `metadata-play/<locale>`. The release notes in `metadata/<locale>/changelogs` are used for both.

## FOSS APK verification

CI builds `assembleFossRelease` and then runs `scripts/verify-foss-apk.sh`. The small static smoke check uses a validated `aapt2`, checks the FOSS package, version, target SDK, exact two-permission allowlist, ZIP integrity and member names, a non-empty Licensee catalog with no forbidden exact dependency group IDs, DEX strings, and `aapt2` manifest/resource dumps for known Play advertising, UMP, and Google OSS license runtime identifiers. It does not prove signatures, unknown obfuscated code, reproducible builds, device behavior, or F-Droid acceptance.

Signing and publishing the FOSS APK are automated outside this repository; see the [release procedure (Japanese)](docs/fdroid-release.md). The external `fdroiddata` submission/review and F-Droid's own reproducible-build verification remain separate release work.

## Acceptance tests

`acceptance/` drives the release builds of both variants on an emulator of a foldable phone with Google Play, the way a person does: the lists and what they contain, disabling an app, search, sharing, web search, preferences, licenses, Japanese, the dark theme, and rotating, folding and unfolding the device. The Play variant also has to show a test ad, and the FOSS variant must have no ad and no network permission. [GitHub Actions](.github/workflows/acceptance.yml) runs all of them for every pull request and for `main`. The latest results, with a screenshot of each step, are in the [acceptance-results](https://github.com/75py/Aplin/tree/acceptance-results) branch.

The main tests, marked with `@OldestAndroid`, also run on Android 8.0, for `main` and when the tests change ([workflow](.github/workflows/acceptance-oldest.yml), [results](https://github.com/75py/Aplin/tree/acceptance-results-oldest)).

[CHECKLIST.md](acceptance/CHECKLIST.md) (in Japanese) lists what the app should do and which test checks it. The results page shows it with the results, and which screens changed since the last passing run on `main`. A change on a screen does not fail the run. If you change a screen or a feature, change its test and CHECKLIST.md in the same pull request.

Pull requests that change the rules for "Maybe Disableable Apps" also run [a comparison](.github/workflows/disable-button.yml) of the list with the button in Android's own settings, for every system app of several Android versions. Where the rules come from, and what Aplin cannot know, is in [docs/disable-button](docs/disable-button/README.md) (in Japanese).

Not covered: a real device, real ads, and Google's consent form.

## Guardrails

[Guardrails](.github/workflows/guardrails.yml) checks every pull request for things that a review can miss.
It runs once a week as well, because vulnerabilities are also found in libraries that did not change.

| It fails when | What to do |
| --- | --- |
| The permissions, or the screens and services of a release build, differ from [play-release-manifest.xml](app/play-release-manifest.xml) or [foss-release-manifest.xml](app/foss-release-manifest.xml) | If that is intended, put the test ad IDs from [the workflow](.github/workflows/guardrails.yml) in `ads.properties`, build with `./gradlew -PallowTestAds=true :app:assemblePlayRelease :app:assembleFossRelease`, then run `scripts/check-release-manifest.sh --update` |
| The app contains a library or a version that is not in [gradle.lockfile](app/gradle.lockfile) | If that is intended, run `./gradlew :app:dependencies --configuration playReleaseRuntimeClasspath --write-locks`, and the same with `fossReleaseRuntimeClasspath` |
| A library of the app has a [known vulnerability](https://osv.dev) | Update the library. If another library brings it, set a newer version under `constraints` in [build.gradle.kts](app/build.gradle.kts) |
| Android lint finds a security problem in the code | Fix the code |
| Gradle itself, or the file that starts it, is not the one that Gradle published | Update Gradle with `./gradlew wrapper --gradle-version <version> --gradle-distribution-sha256-sum <checksum>`, and take the checksum from [the list by Gradle](https://gradle.org/release-checksums/) |
| [zizmor](https://docs.zizmor.sh/audits/) finds a risky setting in GitHub Actions or Dependabot | Fix the setting |
| The name of the branch starts with `claude/break-check-` | Do not merge it. The app is broken on purpose there, to see whether the tests notice |

Commit the updated file with the change that needs it, and say in the pull request why it changed.
The checks do not look at the tools that build the app, such as Gradle plugins.

## Tests of an update

`update/` checks what a fresh install cannot show: that nothing is lost when someone who uses the published version updates the app. It installs the published version, sets it up the way a person does, installs the new version over it, and looks at the information shown for each app and the sort order. Only the Play variant is tested. [GitHub Actions](.github/workflows/update.yml) runs it for every pull request and for `main`. The results are in the [acceptance-results-update](https://github.com/75py/Aplin/tree/acceptance-results-update) branch, and [CHECKLIST.md](update/CHECKLIST.md) (in Japanese) lists what should stay.

Both versions are built from source and signed with **the same test key**. The files that Google Play delivers, and an update with the real key, are not tested here.

After a new version is published, raise `update-from` in the workflow to its tag. If you save something new, add it to these tests and to CHECKLIST.md in the same pull request.

## License

Aplin's source code is licensed under the [Apache 2.0 License](https://www.apache.org/licenses/LICENSE-2.0).

## Contribute

Contributions to Aplin are always welcome! Whether it's feature enhancements, bug fixes, or documentation improvements, we'd love to have you onboard.

## Note

I'm not fluent in English, so please be kind in your interactions and communication regarding Aplin.

Thank you for your understanding and support!
