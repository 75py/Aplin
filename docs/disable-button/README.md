# 「無効化できるか」の判定

「無効にできる可能性があるアプリ」(英語では「Maybe Disableable Apps」)は、Androidの設定アプリの「アプリ情報」画面で、無効化のボタンを押せるはずのアプリを並べる一覧です。Androidには「このアプリを無効化できるか」を答えるAPIがないため、設定アプリ(AOSP)のソースコードを読み、同じ判定をAplinの中で再現しています。

この文書は、AOSPのどの条件を再現していて、どれを再現していないかの記録です。最後に調べたのは2027-01-01で、対象はAndroid 8.0から17です。版ごとの調査メモは[Android 11〜17](notes-11-to-17.md)と[Android 7.0〜10.0](notes-7.0-to-10.0.md)にあります。

## 読む場所

| 何を見るか | AOSPのファイル |
| --- | --- |
| ボタンを出すか、押せるか | Settingsの[AppButtonsPreferenceController.java](https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-16.0.0_r3/src/com/android/settings/applications/appinfo/AppButtonsPreferenceController.java) の`getAvailabilityStatus()`、`updateUninstallButton()`、`handleDisableable()` |
| 有効なままにするアプリ | Settingsの[ApplicationFeatureProviderImpl.java](https://github.com/aosp-mirror/platform_packages_apps_settings/blob/android-16.0.0_r3/src/com/android/settings/applications/ApplicationFeatureProviderImpl.java) の`getKeepEnabledPackages()` |
| システムモジュールの判定 | SettingsLibの[AppUtils.java](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-16.0.0_r3/packages/SettingsLib/src/com/android/settingslib/applications/AppUtils.java) の`isMainlineModule()` |
| Android本体のアプリの判定 | SettingsLibの[Utils.java](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-16.0.0_r3/packages/SettingsLib/src/com/android/settingslib/Utils.java) の`isSystemPackage()`、`isEssentialPackage()` |

リンク先のミラーは16で止まっています。17からは、公式の[Settings](https://android.googlesource.com/platform/packages/apps/Settings/)と[frameworks/base](https://android.googlesource.com/platform/frameworks/base/)を読んでください。新しい版が出ているかは、ミラーのタグでは判断できません。

Aplinの側は、`CategorizePackageUseCase`と`PackageRepositoryImpl`です。

古いAndroidでは場所が違います。8.0と8.1は`InstalledAppDetails.java`、9は`AppActionButtonPreferenceController.java`です。

## 条件の一覧

「版」は、その条件がAOSPに入っているAndroidの版です。各版の最初の公開タグ(`android-<版>.0.0_r1`)どうしを見比べました。16は`r3`、17は`r2`も見ています。

### ボタンが出ない

| 条件 | 版 | Aplin |
| --- | --- | --- |
| モジュールの一覧(`getInstalledModules()`)に名前がある | 10から | 再現(どの一覧にも出さない) |
| システムモジュール(APEX)の中に入っている。17からは、ボタンを出すように指定したモジュールを除く | 11から | 再現(5.6.2から) |

システムモジュールの中のアプリは、`/apex/`の下に置かれます。端末、メーカー、キャリアで変わる場所ではなく、Android自身が決めている場所です。Android 11から14の設定アプリは、このパスで判定しています。15からは、モジュールの名前を返す公開API(`PackageInfo.getApexPackageName()`)に切り替えられるようになりました。Aplinは、15以降ではAPIとパスの両方を見ます。17からは、モジュールが、中のアプリのボタンを出すように指定できます。Google Play開発者サービスのモジュールがこれを使っています。Aplinも17以降は同じ指定を読み、指定があればほかのアプリと同じように判定します。

### ボタンは出るが、押せない

| 条件 | 版 | Aplin |
| --- | --- | --- |
| Android本体と同じ署名 | 全部 | 再現 |
| 権限の管理、共有ライブラリ、印刷、初期設定のアプリ | 全部 | 再現 |
| ホームアプリ | 全部 | 再現。ホームが指定する代わりのアプリ(`META_HOME_ALTERNATE`)は未対応 |
| 端末管理アプリ | 全部 | 再現 |
| 端末や仕事用プロファイルの所有者 | 全部 | いま使っているユーザーの分だけ再現 |
| リソースオーバーレイ | 10から | 再現 |
| WebViewの控え(fallback) | 8.0から9 | 再現(5.6.2から) |
| アンインストール待ち、管理者によるアプリ操作の禁止 | 全部 | 未対応。一時的か、管理された端末だけのため |

### 有効な間だけ、押せない

すでに無効になっているアプリは「有効にする」を押せるため、一覧に残ります。

| 条件 | 版 | Aplin |
| --- | --- | --- |
| 既定の電話アプリ、既定のSMSアプリ | 9から | 再現(5.6.2から) |
| 最初から入っている電話アプリ(既定でなくても) | 17から | 未対応。コードにはあるが、フラグがオフで動いていないため |
| 設定の検索(settings intelligence)、パッケージインストーラー | 10から | 再現(5.6.2から、設定アプリのリソースを読む) |
| 位置情報の追加アプリ(`getExtraLocationControllerPackage()`) | 10から | 読めないため、わかっている名前だけ |
| eSIMの管理アプリ | 11から | 再現(5.6.2から) |
| Digital Wellbeingなどの利用時間のアプリ | 12から | 再現(5.6.2から) |
| 既定のWebView | 15から | 再現(5.6.2から) |
| 端末メーカーが無効化を禁止したアプリ(`prevent-disable`) | 15から | 読めないため未対応 |

既定のWebView(15から)とパッケージインストーラー(16から)は、AOSPでは、すでに無効になっていても押せません。Aplinはこの違いまでは再現していないので、adbなどで無効にした場合だけ、一覧に残ります。

## アプリ名の決め打ち

5.6.1までは、設定アプリで無効化できなかったアプリの名前を、見つけるたびに`CategorizePackageUseCase`の`keepEnabledPackages`へ足していました。調べ直すと、その多くはシステムモジュールの中のアプリでした。また、同じ名前でも、Androidの版によっては無効化できるものがありました(Android 8のメッセージアプリなど)。

5.6.2で、AOSPの条件で判定できるものは一覧から消しました。残したのは、AOSPの条件では説明できないものだけです。Google PlayのあるAndroidの設定アプリはGoogleが、メーカーの端末はメーカーが手を加えていて、そのソースコードは公開されていません。

名前を足す前に、上の条件で説明できないかを先に確かめてください。

## 全件の突き合わせ

`DisableButtonTest`は、エミュレーターの設定アプリですべてのシステムアプリの画面を開き、ボタンを押せるかどうかとAplinの一覧を見比べます。次のときに[GitHub Actions](../../.github/workflows/disable-button.yml)で動きます。

- 判定に関わるコードを変えたPR
- 手動(新しいAndroidが出たときなど)

一致しないアプリが1つでもあれば失敗します。Aplinからは知りようのない違いは、理由を付けて`KNOWN_DIFFERENCES`に書きます。書いた違いがなくなったときも失敗するので、古い例外は残りません。

合格したときも、アプリごとの結果と、使ったシステムイメージのリビジョンがログに残ります。イメージはAPIレベルで選んでいて、リビジョンまでは固定していません。Googleがイメージを更新すると、コードを変えなくても結果が変わることがあります。

### 5.6.2での結果

2026-12-31(17は翌日)に、Google Play入りのエミュレーターで比べた結果です。「一覧」は、一覧に出たアプリのうち、ボタンを押せたものの数です。「全体」は、すべてのシステムアプリのうち、一覧に出す、出さないの判断が合っていたものの数です。

| Android | 5.6.1の一覧 | 5.6.2の一覧 | 5.6.1の全体 | 5.6.2の全体 |
| --- | --- | --- | --- | --- |
| 8.0 | 53/54 | 58/58 | 91/97 | 97/97 |
| 9 | 53/54 | 57/57 | 103/108 | 108/108 |
| 10 | 59/59 | 64/64 | 165/170 | 170/170 |
| 11 | 55/55 | 59/59 | 175/179 | 179/179 |
| 12 | 55/55 | 55/55 | 170/170 | 170/170 |
| 14 | 54/62 | 54/54 | 204/213 | 212/213 |
| 15 | 57/71 | 57/57 | 219/233 | 233/233 |
| 16 | 58/74 | 58/58 | 225/241 | 241/241 |
| 17(37.0) | 未測定 | 58/58 | 未測定 | 256/256 |
| 17(37.2) | 未測定 | 59/59 | 未測定 | 259/259 |

残った1件は、Android 14の`com.android.nfc`(NFCのサービス)です。エミュレーターでは最初から無効になっていて、設定アプリでは「有効にする」を押せます。署名がAndroid本体と同じなので、公開されているソースのとおりなら押せないはずで、Googleの設定アプリだけの動きとみています。Aplinでは「無効にできる可能性があるアプリ」に出ません。`KNOWN_DIFFERENCES`に入れています。

Android 17は、2027-01-01に37.0と37.2(17の更新版)で比べました。最初の5.6.2(versionCode 49、内部テストだけ)では、Google Play開発者サービスなどが漏れていました(37.0で255/256、37.2で255/259)。表の数字は、直した後の5.6.2(versionCode 50)のものです([メモ](notes-11-to-17.md#android-17))。

エミュレーターだけの結果です。メーカーの端末では、設定アプリに手が加わっていたり、入っているアプリが違ったりするため、違いが残ることがあります。

判定をわざと1つずつ外したときに、この突き合わせが気づくかも確かめました。リソースオーバーレイの条件を外すと、Android 16で91個の違いが出ました。Android 16では、`/apex/`のパスとAPIのどちらか片方だけでも、全件が一致しました。
