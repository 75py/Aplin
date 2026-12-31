# 過去の調査メモ(Android 7.0〜10.0)

2018年から2021年に、このリポジトリのWikiに書いたメモを移したものです。今の結論は[README.md](README.md)にあります。

本文は当時のままで、Wiki内のリンクだけをこの文書の見出しへのリンクに変えました。あとから確かめてわかったことは「**追記**」と書いて足しています。

8.1を先に読み、それより前は一つ上の版との差分だけを書いています。

## Android 10.0

> **追記(2026-12-31)**: 後半に増えていたのは、リソースオーバーレイ(`isResourceOverlay`)の判定でした。ほかに、システムモジュール(`isSystemModule`)ではボタン自体を出さない判定、既定の電話アプリやSMSアプリなどを有効なままにする一覧も加わっています(後者は9から)。

### 結論
なんか後半増えてる（調査中）

### 調査メモ

* ソースコードの場所が移動している
https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-cts-10.0_r4/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java

## Android 9.0

> **追記(2026-12-31)**: 8.1と違い、9の`getKeepEnabledPackages()`は空ではなく、既定の電話アプリとSMSアプリを返します。

### 結論
大枠は同じなので、おそらく8.1と大差ないはず。
[8.1](#android-81)


#### initUninstallButtons

* 場所が大きく変わっている
https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-cts-9.0_r11/src/com/android/settings/applications/appinfo/AppActionButtonPreferenceController.java
* 関数の大枠は8.1と同じ。タイポが直っている initUnintsallButtonForUserApp

#### handleDisableable

以下の差分はあるものの、処理自体は同じ
* setButton1Positive()を呼ぶようになった
* isDisabledUntilUsed()の処理がベタ書きになった

#### Utils#isSystemPackage

https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-9.0.0_r11/packages/SettingsLib/src/com/android/settingslib/Utils.java#270

### その他
以下、飽きたので省略。だいたい同じだと思う

## Android 8.1

> **追記(2026-12-31)**: `initUnintsallButtonForUserApp()`の条件は、「FLAG_INSTALLEDが立っていて」ではなく「立っていなくて」が正しいです(`(flags & FLAG_INSTALLED) == 0`)。無効化の判定には影響しません。
>
> 8.0と8.1の`getKeepEnabledPackages()`は、空の一覧を返します。

無効化ボタンを押せる条件を、AOSPのコードを読んで整理したときのメモ。

### 共通

* 読んだコード
https://github.com/aosp-mirror/platform_packages_apps_settings/ 
* タグ
android-cts-8.1_r1
* 設定画面は InstalledAppDetails.java
* initUninstallButtons() が見るべきコード

https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-cts-8.1_r1/src/com/android/settings/applications/InstalledAppDetails.java

### 結論

メモを参考に、順番に再現すればほぼ実現できるはず。
再現率をあげるためにはリフレクションを多用する必要がある。

### コードを読んだ時のメモ

* isBandleを判定  
条件は、ApplicationInfo.flagsにFLAG_SYSTEMが立っていること。  
要するに、システムアプリかどうか、ってことのはず。
```java
        final boolean isBundled = (mAppEntry.info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
```
* isBandleがtrueならhandleDisableable(Button)、falseならinitUnintsallButtonForUserApp()で、enableの初期値を決定する  
※ enableは、この後も何度か更新される、最終的に押せる押せないを持つboolean。
    + handleDisableable(Button)
        * if 「mHomePackagesにパッケージ名が含まれる」または「Utils.isSystemPackage(〜)がtrueを返す」なら、ボタン文言をR.string.disable_textにする  
        関数の戻り値はfalse（＝無効化できない）。
        * else if「ApplicationInfo.enabledがtrue」かつ「isDisabledUntilUsed()の戻り値がfalse」なら、ボタン文言をR.string.disable_textにする  
        mApplicationFeatureProvider.getKeepEnabledPackages()にパッケージ名が含まれなければ、関数の戻り値はtrue（＝無効化できる）になる。　**再現が必要**
        * else  
        ボタン文言をR.string.enable_textにする。  
        関数の戻り値はtrue（＝無効化できる。ただしすでに無効化済み）。
    + initUnintsallButtonForUserApp()  
        Aplinでやるとしたら「アンインストールボタンが押せるか？」くらいだが、あまり必要性を感じないので再現は不要かな。
        + ボタン文言はどのif文でもR.string.uninstall_textになる。
        + if ApplicationInfo.flagsにFLAG_INSTALLEDが立っていて、ユーザー数が２以上なら、関数の戻り値をfalse（＝アンインストールできない）にする。
        + else if AppUtils.isInstant(ApplicationInfo)の戻り値がtrueなら、関数の戻り値をfalse（＝アンインストールできない）にして、アンインストールボタン自体を非表示にする。
        + else 関数の戻り値はtrue（＝アンインストールできる）

* isBundledがtrueで、 mDpm.packageHasActiveAdmins(String pkg)がtrueなら、enabledをfalseに上書きする

コメント曰く
> If this is a device admin, it can't be uninstalled or disabled.
> We do this here so the text of the button is still set correctly.

http://tools.oesf.biz/android-8.1.0_r1.0/xref/frameworks/base/core/java/android/app/admin/DevicePolicyManager.java#1626
この辺りを見る限り、DevicePolicyManager#packageHasActiveAdmins(String)をリフレクションで呼べば良いことがわかる。

* Utils.isProfileOrDeviceOwner(〜)がtrueなら、enabledをfalseに上書きする

コメント曰く、
> We don't allow uninstalling DO/PO on *any* users, because if it's a system app, "uninstall" is actually "downgrade to the system version + disable", and "downgrade" will clear data on all users.

https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-cts-8.1_r1/src/com/android/settings/Utils.java
isDeviceOwnerAppOnAnyUser() と getProfileOwnerAsUser() を使っている。
isDeviceOwnerAppOnAnyUser() は ```isDeviceOwnerAppOnAnyUserInner(packageName, /* callingUserOnly =*/ false);```となっていて、callingUserOnly=trueならisDeviceOwnerApp(String)が等価。
callingUserOnlyがfalseでも動くのであれば isDeviceOwnerAppOnAnyUser() をリフレクション、ダメならisDeviceOwnerApp(String)を使うことになる。
getProfileOwnerAsUser()のほうは、自分限定ならgetProfileOwner()で良いのでこれで代用かなぁ。

* Utils.isDeviceProvisioningPackage()がtrueなら、enabledをfalseに上書きする

コメント曰く
> Don't allow uninstalling the device provisioning package.

http://tools.oesf.biz/android-8.1.0_r1.0/xref/frameworks/base/packages/SettingsLib/src/com/android/settingslib/Utils.java#268
com.android.internal.R.string.config_deviceProvisioningPackage とパッケージ名が一致しているかを見れば良いらしい。


* mDpm.isUninstallInQueue(String pkg)がtrueなら、enabledをfalseに上書きする

コメント曰く、
> If the uninstall intent is already queued, disable the uninstall button

これは普通にリフレクションで呼べば良さそう。
だけど、アンインストール待ちのタイミングでAplinを読み込む可能性はそんなに高くないし、再現しなくて良いかな。


* enabledがtrueで、mHomePackagesにパッケージ名が含まれる場合
    * if isBandledがtrueなら、enabledをfalseに上書きする
    * else
        * if mPm.getHomeActivities()の戻り値がnullなら、enabledを「mHomePackagesが２つ以上ならtrue、１つならfalse」に上書きする
        * else  
        mPm.getHomeActivities()の戻り値（＝デフォルトのホームアプリ）とパッケージ名が一致していればenabledをfalseに上書きする。  
        （要するに、既定のホームアプリは無効化できない、ということ）


* mAppsControlDisallowedBySystem がtrueなら、enabledをfalseに上書きする。  

これも別にサポートしなくて良いかなぁ。


* IWebviewUpdateService.isFallbackPackage(String pkg)がtrueなら、enabledをfalseに上書きする。  




* ここまでで決まったenabledをボタンの押せる押せない状態として確定する


ということで、システムアプリのうち、数々の条件を判定した上でenabledがfalseにならなかったアプリだけが、無効化ボタンを押せる。
謎の変数・関数がいくつか出てきたので、順に追っていく。

* mHomePackages
    * 型はHashSet<String>
    * refreshUi()で更新される模様
        *  mPm.getHomeActivitiesの戻り値でホームアプリを取得している
        *  それだけではなく、ActivityManager.META_HOME_ALTERNATEもチェックしている。なんだこれ？ よくわからないけど真似すれば良いのでは感。

* packageHasActiveAdmins()
    * hideな関数なので、正確に再現するにはリフレクションを使うしかなさそう。

* Utils.isSystemPackage()

https://github.com/aosp-mirror/platform_frameworks_base/blob/android-cts-8.1_r1/packages/SettingsLib/src/com/android/settingslib/Utils.java#L226

```java
        return (sSystemSignature[0] != null
                        && sSystemSignature[0].equals(getFirstSignature(pkg)))
                || pkg.packageName.equals(sPermissionControllerPackageName)
                || pkg.packageName.equals(sServicesSystemSharedLibPackageName)
                || pkg.packageName.equals(sSharedSystemSharedLibPackageName)
                || pkg.packageName.equals(PrintManager.PRINT_SPOOLER_PACKAGE_NAME)
                || isDeviceProvisioningPackage(resources, pkg.packageName);
```
だいたい再現済み。

* isDisabledUntilUsed()
    * ApplicationInfo.enabledSettingがPackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USEDならtrue
    * enabledSettingはhideなので、リフレクションを使わないと取得できない。

* AppUtils.isInstant(ApplicationInfo)

調査省略（バンドルアプリではこの関数は呼ばれない＝無効化ボタンとは関係ないので）

## Android 8.0

isProfileOrDeviceOwner() が InstalledAppDetails.java にある。  
それ以外は全て [8.1](#android-81) と同じなので、調査は省略。

## Android 7.1

以下の２点以外は [8.0](#android-80) と同じ。

* 8.0だと initUnintsallButtonForUserApp() に切り出された処理が initUninstallButtons()に直に書かれている
* 8.0にはある ```AppUtils.isInstant(mPackageInfo.applicationInfo)```の判定がない

## Android 7.0

7.1との差分は以下の2点。

* Utils. isSystemPackage()にPrintManager.PRINT_SPOOLER_PACKAGE_NAMEの判定がない
* Utils.isDeviceProvisioningPackage()の判定がない

## Home(目次)にあったメモ

メンテナンスコストがバカにならないので、7.0より前はAplin4.0以降ではサポートしないことにする。
従って、7.0より前は調査しない。
