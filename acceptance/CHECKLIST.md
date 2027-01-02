# Aplinの動作一覧

このアプリがどう動くべきかをまとめた表です。画面や機能を変えるときは、この表と試験も同じPRで直します。

- **自動**: GitHub Actionsの受け入れ試験で毎回確かめます。結果と画面は[最新の結果](https://github.com/75py/Aplin/tree/acceptance-results)で見られます。
- **実機**: エミュレーターでは確かめられないため、人が実機で確かめます。

Google Playで配る「Play版」と、F-Droidで配る「F-Droid版」があります。どちらか一方だけの動きには、そう書いてあります。書いていない行は、両方の版で確かめます。

「試験と画面」の数字は、その試験で撮った画面の番号です。

## アプリの一覧

| 番号 | 操作 | こうなるべき | 確認 | 試験と画面 |
| --- | --- | --- | --- | --- |
| 1 | アプリを開く | 「Non-system Apps」「Maybe Disableable Apps」「Disabled Apps」「All Apps」に分かれて表示され、アプリの数が端末の実際の数と合う | 自動 | `homeCountsTheAppsOfEachKind` 01 02 |
| 2 | 「Non-system Apps」「Disabled Apps」「All Apps」の見出しをそれぞれタップする | 当てはまるアプリが、過不足なく並ぶ | 自動 | `eachListHoldsItsAppsAndCanBeShared` 01 03 04 |
| 3 | 「Maybe Disableable Apps」を開く | 端末の設定で無効にできるアプリが並び、無効にできないアプリは並ばない(代表的な8つのアプリと、システムモジュールの中のアプリで確かめる。モジュールの中のアプリは、Androidがボタンを出すものだけが並ぶ) | 自動 | `disableableAppsAreThoseThatAndroidLetsDisable` 01 |
| 4 | アプリの並びを初めて見る | アプリ名の順に並んでいる | 自動 | `listsAreSortedAsChosen`, `eachListHoldsItsAppsAndCanBeShared` 04 |

## アプリを選んでできること

| 番号 | 操作 | こうなるべき | 確認 | 試験と画面 |
| --- | --- | --- | --- | --- |
| 5 | アプリをタップする | そのアプリの設定画面が開く | 自動 | `appCanBeDisabledFromTheList` 01 02 |
| 6 | 開いた設定画面でアプリを無効にして、Aplinに戻る | 「Disabled Apps」にそのアプリが加わり、数も増える | 自動 | `appCanBeDisabledFromTheList` 03 |
| 7 | 設定画面を開いている間に端末の向きを変え、アプリを無効にして、Aplinに戻る | 「Disabled Apps」の数が増える | 自動 | `listIsUpToDateWhenTheDeviceWasTurnedInTheSettings` 01 |
| 8 | アプリを長押しする | そのアプリの名前とパッケージ名が、ウェブ検索のアプリに渡る | 自動 | `appCanBeLookedUpOnTheWeb` 01 02 |
| 9 | ウェブ検索のアプリがない端末で、アプリを長押しする | ウェブ検索のアプリがないと表示される | 自動 | `missingWebSearchAppIsExplained` 01 |
| 10 | 一覧を開き、メニューの「Share」をタップする | 一覧にあるアプリのパッケージ名を、1行に1つずつ共有できる | 自動 | `eachListHoldsItsAppsAndCanBeShared` 02 |
| 11 | 画面を2つに分けて使い、アプリを続けて2つタップする | もう一方の画面に、タップしたアプリの設定画面が開き、Aplinの一覧は開いたまま残る | 自動 | `appInfoOpensInTheOtherHalfOfASplitScreen` 01 02 03 |
| 12 | 画面を2つに分けたまま、もう一方の画面でアプリを無効にする | 何もしなくても「Disabled Apps」にそのアプリが加わり、数も増える | 自動 | `listIsUpToDateBesideTheSettingsInASplitScreen` 01 02 03 |

## 検索

| 番号 | 操作 | こうなるべき | 確認 | 試験と画面 |
| --- | --- | --- | --- | --- |
| 13 | 検索の欄にアプリ名を入れる | どの一覧も、名前に合うアプリだけになる(大文字と小文字は区別しない) | 自動 | `searchNarrowsEveryList` 01 02 |
| 14 | 検索の欄にパッケージ名を入れる | パッケージ名に合うアプリだけになる(大文字と小文字は区別しない) | 自動 | `searchNarrowsEveryList` 03 |
| 15 | どのアプリにも合わない言葉を入れる | 一覧が空になる | 自動 | `searchNarrowsEveryList` 04 |
| 16 | 検索の欄の×を2回タップする | 1回目で文字が消え、2回目で検索の欄が閉じて、すべてのアプリの表示に戻る | 自動 | `searchNarrowsEveryList` 05 |

## 設定

| 番号 | 操作 | こうなるべき | 確認 | 試験と画面 |
| --- | --- | --- | --- | --- |
| 17 | 「Display items」で3つの項目を選び、「OK」をタップする | 一覧に、初回インストール日時、最終更新日時、バージョン名が正しい値で表示される | 自動 | `displayItemsAreShownInTheLists` 02 03 |
| 18 | 「Display items」で項目を選び、「Cancel」をタップする | 設定は変わらない | 自動 | `displayItemsAreShownInTheLists` 01 |
| 19 | 「Sort order」を変える | 選んだ順(パッケージ名、初回インストール日時の新しい順、最終更新日時の新しい順、アプリ名)に並び変わる | 自動 | `listsAreSortedAsChosen` 01 02 03 04 05 |
| 20 | 設定を変えたあと、アプリを終了して開き直す | 選んだ表示項目と並び順が残っている | 自動 | `displayItemsAreShownInTheLists` 04, `listsAreSortedAsChosen` |

## ライセンス

| 番号 | 操作 | こうなるべき | 確認 | 試験と画面 |
| --- | --- | --- | --- | --- |
| 21 | ホーム画面の「Open source licenses」をタップする | 使っている部品とライセンスの一覧が表示される | 自動 | `licensesAreShown` 01 |
| 22 | 「View full license notices」をタップする | その版のライセンスの全文が表示され、戻ると一覧に戻る | 自動 | `licensesAreShown` 02 |

## 広告

| 番号 | 操作 | こうなるべき | 確認 | 試験と画面 |
| --- | --- | --- | --- | --- |
| 23 | Play版を開く | 画面の一番下に広告が表示され、一覧を開いても、端末を横にしても、アプリを開き直しても表示される(試験ではGoogleのテスト用の広告を使う) | 自動 | `adIsShownBelowTheLists` 01 02 03 04 |
| 24 | 公開したPlay版を開く | テスト用ではない本物の広告が表示される | 実機 | なし |
| 25 | F-Droid版を開く | 広告は表示されず、ネットワークに接続する権限も持っていない | 自動 | `hasNoAdAndNoNetworkAccess` 01 |

## 端末の状態が変わったとき

| 番号 | 操作 | こうなるべき | 確認 | 試験と画面 |
| --- | --- | --- | --- | --- |
| 26 | 日本語の設定でアプリを開く | 日本語で表示される | 自動 | `japaneseIsShown` 01 02 03 04 |
| 27 | 検索の途中で、端末を開閉したり、画面の向きを変えたりする | 見ていた一覧と検索の言葉は変わらず、広い画面では2列に並ぶ(閉じた端末を横向きにしたときも) | 自動 | `screenStaysWhenTheDeviceChanges` 01 02 03 04 |
| 28 | 検索の途中で、端末の言語を日本語に変える | 見ていた一覧と検索の言葉は変わらない | 自動 | `screenStaysWhenTheDeviceChanges` 05 |
| 29 | 端末をダークテーマに変える | 暗い背景に変わる | 自動 | `appFollowsTheDarkTheme` 01 02 03 |
| 30 | 一覧を開いたままほかのアプリを使い、裏でAndroidに終了されたあとに戻る | 見ていた一覧に戻る | 自動 | `screenComesBackAfterAndroidClosedTheApp` 01 02 |
