# 調査メモ(Android 11〜17)

2026-12-31(17は2027-01-01)に、AOSPの設定アプリのコードを読んだときのメモです。形式は[7.0〜10.0のメモ](notes-7.0-to-10.0.md)にそろえました。今の結論とAplinでの対応は[README.md](README.md)にあります。

16を先に読み、17は16との差分、15より前は一つ上の版との差分だけを書いています。

読んだタグは、各版の最初の公開タグ(`android-<版>.0.0_r1`)です。16は`r3`、17は`r2`と`android17-qpr2-release`ブランチも見ました。GitHubのミラー(aosp-mirror)は16で止まっているため、17は公式の android.googlesource.com で読みました。

## Android 17

### 結論

違いは、APEXが、中のアプリのボタンを出すように指定できるようになったこと。Google Play開発者サービスのAPEXがこれを使っていて、無効化のボタンを押せる。

電話アプリの新しい条件もコードに入っているが、フラグがオフなので、まだ動いていない。

### 16との差分

* getKeepEnabledPackages() に、最初から入っている電話アプリ(TelecomManager.getSystemDialerPackage())が加わった。`keepSystemDialerEnabled()`のフラグがオンのときだけで、公開されている設定ではオンになっていない
https://android.googlesource.com/platform/packages/apps/Settings/+/refs/tags/android-17.0.0_r2/src/com/android/settings/applications/ApplicationFeatureProviderImpl.java
* ボタンを出すかの判定が、isSystemModule() から hasLimitedAppInfo() に変わった
https://android.googlesource.com/platform/packages/apps/Settings/+/refs/tags/android-17.0.0_r2/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java
    + 中で呼ぶ AppUtils.isMainlineModule() は、isLimitedAppInfoPackage() になった
https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r2/packages/SettingsLib/src/com/android/settingslib/applications/AppUtils.java
    + `enableLimitedAppInfoMetadataForApex()`のフラグがオフなら、16までと同じ。17の設定(`cp2a`)ではオン
    + オンなら、APEXのマニフェストに次の記述があるとき、その中のアプリでもボタンが出る。コメントによると、メーカーなどのAPEXのためのもの

```xml
<meta-data
    android:name="com.android.settings.limited_app_info"
    android:value="false" />
```

* フラグの値は、platform/build/release の`aconfig`で見た。`keep_system_dialer_enabled`は`android-17.0.0_r2`にも`android17-qpr2-release`にも値がなく、既定のオフになる。読んでいるのはAOSPの値なので、Googleやメーカーが別の値にしている可能性はある
https://android.googlesource.com/platform/build/release/+/refs/tags/android-17.0.0_r2/aconfig/
* 管理者によるアプリ操作の禁止(`DISALLOW_APPS_CONTROL`)の調べ方が変わった。条件は同じ
* `r1`と`r2`の差は、`r2`で「システムモジュールの一覧にあるものは、上の記述があってもボタンを出さない」となったこと。`r2`と`android17-qpr2-release`では、読んだファイルに差がない

### Aplinでの対応

APEXの記述を読み、`false`と書かれていれば、中のアプリもほかのアプリと同じように判定する(`PackageRepositoryImpl.isInModuleWithFullAppInfo()`)。使うのは公開APIだけで、17以降でだけ動く。電話アプリの条件は、フラグがオンになったら再現する。

最初は「メーカーなどのAPEXだけの話」と考えて対応を見送ったが、全件の突き合わせで、次のアプリが漏れていた。

* `com.google.android.gms`(Google Play開発者サービス。37.0と37.2)。Play ストアから更新されて`/data/app/`に移っても、`getApexPackageName()`は元のAPEXの名前を返す
* `com.android.virtualization.terminal`、`com.android.virtualmachine.res`、`com.android.microdroid.empty_payload`(仮想マシンのAPEX`com.android.virt`の中のアプリ。37.2だけ。37.0ではボタンが出ない)

### エミュレーターを動かすには

GitHub Actionsのマシンに入っているavdmanagerは古く、`37.0`のような小数点付きの版を読めない。設定ファイル(`<AVDの名前>.ini`)に`target=android-0`と書いてしまい、エミュレーターが必要な描画の機能を使わない。その結果、画面の表示を担当するsurfaceflingerが、次のエラーで落ち続ける。

```
Assertion failed: !rcEnc->featureInfo()->hasReadColorBufferDma
```

`run-on-emulator.sh`で`target`を正しい版に直すと、落ちなくなる。`-feature GLDirectMem`を付けるだけでは直らなかった。avdmanagerの問題は https://github.com/actions/runner-images/issues/14484 にある。

## Android 16

### 共通

* 設定画面のコードは AppButtonsPreferenceController.java
https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-16.0.0_r3/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java
* 見るべき関数は、ボタンを出すかを決める getAvailabilityStatus() と、押せるかを決める updateUninstallButton()

### 結論

大枠は8.1から変わっていない。違いは、システムモジュールではボタン自体が出ないことと、有効なままにするアプリが増えたこと。

15との差は、パッケージインストーラーが、Android本体のアプリと同じ扱いになったこと。

### コードを読んだ時のメモ

* getAvailabilityStatus() で、isInstantApp() か isSystemModule() がtrueなら、ボタンを出さない
    + isSystemModule() は、次のどちらかに当てはまればtrue
        * AppUtils.isSystemModule(): PackageManager.getInstalledModules() の一覧に名前がある。`provideInfoOfApkInApex`のフラグがオンなら、モジュールに入っているアプリ(getApkInApexPackageNames())も一覧に入る
        * AppUtils.isMainlineModule(): getModuleInfo() で見つかる、またはシステムモジュール(APEX)の中に入っている
    + APEXの中かどうかは、フラグがオンなら PackageInfo.getApexPackageName()、オフならパスが /apex で始まるかで決める

```java
            if (Flags.provideInfoOfApkInApex()) {
                return pkg.getApexPackageName() != null;
            } else {
                return pkg.applicationInfo.sourceDir.startsWith(
                        Environment.getApexDirectory().getAbsolutePath());
            }
```

* updateUninstallButton() は、FLAG_SYSTEMが立っていれば(isBundled) handleDisableable() でenabledの初期値を決める
    + if 「mHomePackagesにパッケージ名が含まれる」または「Utils.isSystemPackage(〜)がtrue」なら、押せない(文言は「無効にする」)
    + else if 「有効」かつ「isDisabledUntilUsed()がfalse」なら、getKeepEnabledPackages() に含まれないときだけ押せる
    + else 押せる(文言は「有効にする」)
* そのあと、次のどれかに当てはまればenabledをfalseに上書きする
    + mDpm.packageHasActiveAdmins(〜)がtrue
    + Utils.isProfileOrDeviceOwner(〜)がtrue。Android本体のアプリなら全ユーザー、それ以外ならいまのユーザーだけを見る
    + Utils.isDeviceProvisioningPackage(〜)がtrue
    + mDpm.isUninstallInQueue(〜)がtrue
    + mHomePackagesに含まれる(isBundledの場合)
    + mAppsControlDisallowedBySystem がtrue
    + isResourceOverlay() がtrue(isBundledの場合)

* Utils.isSystemPackage()
https://github.com/aosp-mirror/platform_frameworks_base/blob/android-16.0.0_r3/packages/SettingsLib/src/com/android/settingslib/Utils.java
    + Android本体と同じ署名、または isEssentialPackage() がtrue

```java
        return packageName.equals(sPermissionControllerPackageName)
                || packageName.equals(sServicesSystemSharedLibPackageName)
                || packageName.equals(sSharedSystemSharedLibPackageName)
                || packageName.equals(PrintManager.PRINT_SPOOLER_PACKAGE_NAME)
                || packageName.equals(getDefaultWebViewPackageName(pm))
                || packageName.equals(getPackageInstallerPackageName(pm))
                || isDeviceProvisioningPackage(resources, packageName);
```

* getKeepEnabledPackages()
https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-16.0.0_r3/src/com/android/settings/applications/ApplicationFeatureProviderImpl.java
    + 既定の電話アプリ
    + 既定のSMSアプリ
    + eSIMの管理アプリ(findEuiccService())
    + 既定のWebView
    + 設定の検索(`config_settingsintelligence_package_name`)
    + パッケージインストーラー(`config_package_installer_package_name`)
    + 利用時間のアプリ(getWellbeingPackageName())
    + 位置情報の追加アプリ(getExtraLocationControllerPackage())
    + 端末メーカーが無効化を禁止したアプリ(getPreventUserDisablePackages())

* 保護されたアプリ(Utils.isProtectedPackage())を無効化する前に、画面ロックの解除を求めるようになった。ボタンを押せるかどうかには影響しない
* `r1`と`r3`の差は、ユーザーが入れたホームアプリの判定のフラグがなくなったことだけ。無効化の判定には影響しない

### Aplinでの対応

既定のWebViewとパッケージインストーラーは、isSystemPackage() にも入っているので、すでに無効になっていても押せない。Aplinは「有効な間だけ押せない」として扱うため、adbなどで無効にした場合だけ、一覧に残る。

## Android 15

### 結論

有効なままにするアプリに、既定のWebViewと`prevent-disable`が加わった。14までと違い、APEXの判定にAPIも使える。

### 16との差分

* isEssentialPackage() にパッケージインストーラーの判定がない
* 既定のWebViewの判定(isEssentialPackage() と getKeepEnabledPackages() の両方)が、`updateServiceV2()`のフラグで囲まれている。オフなら判定しない
* 保護されたアプリの画面ロックの解除がない

https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-15.0.0_r1/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java

## Android 14

### 結論

APEXの中かどうかを、パスだけで判定する。

### 15との差分

* isMainlineModule() に getApexPackageName() の分岐がなく、いつもパスを見る
* 既定のWebViewの判定がない
* getPreventUserDisablePackages() がない
* ホームアプリの判定に`improveHomeAppBehavior()`のフラグがない(ユーザーが入れたホームアプリだけの話なので、無効化の判定には影響しない)

https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-14.0.0_r1/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java

## Android 13

### 結論

14と同じ。

### 14との差分

* isEssentialPackage() がなく、同じ条件が isSystemPackage() に直に書かれている
* アップデートされたシステムアプリを無効化するとき、先にアップデートを消す選択肢がある。ボタンを押せるかどうかには影響しない

https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-13.0.0_r1/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java

## Android 12

### 結論

13と同じ。無効化の判定に関わる差分はない(操作の記録にパッケージ名が付いていないだけ)。

https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-12.0.0_r1/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java

## Android 11

### 結論

システムモジュールの中のアプリでボタンが出なくなったのは、この版から。

### 12との差分

* getKeepEnabledPackages() に利用時間のアプリ(getWellbeingPackageName())がない

https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-11.0.0_r1/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java

### 10との差分

11から見て、[10](notes-7.0-to-10.0.md#android-100)には次のものがない。

* AppUtils.isMainlineModule() の判定。10で見るのは getInstalledModules() の一覧だけで、`/apex/`のパスは見ない
* getKeepEnabledPackages() のeSIMの管理アプリ
* 端末や仕事用プロファイルの所有者の判定で、Android本体のアプリかどうかを分ける処理。10は、いつも全ユーザーを見る
