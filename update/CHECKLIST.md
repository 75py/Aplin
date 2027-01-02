# 更新しても残るべきもの

公開中の版を使っている人が、新しい版に更新したときに、どうなるべきかをまとめた表です。新規インストールからの動きは、[acceptance/CHECKLIST.md](../acceptance/CHECKLIST.md)にあります。保存する設定や権限を増やすときは、この表と試験も同じPRで直します。

- **自動**: GitHub Actionsの「Update tests」で毎回確かめます。結果と画面は[最新の結果](https://github.com/75py/Aplin/tree/acceptance-results-update)で見られます。
- 公開中の版も新しい版も、ソースからビルドして**試験用の鍵で署名したもの**です。Google Playが配るファイルと、本物の鍵での更新は、ここでは確かめていません。

| 番号 | 操作 | こうなるべき | 確認 | 試験と画面 |
| --- | --- | --- | --- | --- |
| 1 | 「Display items」で2つの項目を選んでから更新する | 選んだ2つだけが、一覧に表示されたまま | 自動 | `displayItemsAndSortOrderStay` 01 02 03 |
| 2 | 「Sort order」を変えてから更新する | 選んだ順のまま | 自動 | `displayItemsAndSortOrderStay` 01 03 |
| 3 | 更新したあとで「Display items」を変える | 変えたとおりになる | 自動 | `displayItemsAndSortOrderStay` |
| 4 | F-Droid版を更新する | 1から3と同じ(設定を保存するコードはPlay版と同じ) | 実機 | なし |
| 5 | 製品版を、Google Playから更新する | 1から3と同じ | 実機 | なし |
| 6 | 広告が表示されるPlay版を更新する | 更新したあとも広告が表示され、アプリに必要な権限がそろっている(試験ではGoogleのテスト用の広告を使う) | 自動 | `adIsShownAfterTheUpdate` 01 02 |
