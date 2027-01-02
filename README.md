# 更新の試験の結果(5.6.3から)

✅ 合格: 2件の試験のうち2件が成功しました。👤の2項目は自動では試せません。

公開中の5.6.3を入れて設定し、そこへ新しい版を上書きで入れて、残るべきものが残るかを試しました。どちらもソースからビルドし、**試験用の鍵で署名したもの**です。Google Playが配るファイルそのものではありません。

`main`, [run](https://github.com/75py/Aplin/actions/runs/53307208770)

## 「こう動くべき」の一覧
| 番号 | 操作 | こうなるべき | 結果 | 画面 |
| --- | --- | --- | --- | --- |
| 1 | 「Display items」で2つの項目を選んでから更新する | 選んだ2つだけが、一覧に表示されたまま | ✅ | <a href="displayItemsAndSortOrderStay-01-before.png"><img src="displayItemsAndSortOrderStay-01-before.png" width="130"></a> <a href="displayItemsAndSortOrderStay-02-list-after.png"><img src="displayItemsAndSortOrderStay-02-list-after.png" width="130"></a> <a href="displayItemsAndSortOrderStay-03-after.png"><img src="displayItemsAndSortOrderStay-03-after.png" width="130"></a> |
| 2 | 「Sort order」を変えてから更新する | 選んだ順のまま | ✅ | <a href="displayItemsAndSortOrderStay-01-before.png"><img src="displayItemsAndSortOrderStay-01-before.png" width="130"></a> <a href="displayItemsAndSortOrderStay-03-after.png"><img src="displayItemsAndSortOrderStay-03-after.png" width="130"></a> |
| 3 | 更新したあとで「Display items」を変える | 変えたとおりになる | ✅ |  |
| 4 | F-Droid版を更新する | 1から3と同じ(設定を保存するコードはPlay版と同じ) | 👤 人が確認 |  |
| 5 | 製品版を、Google Playから更新する | 1から3と同じ | 👤 人が確認 |  |
| 6 | 広告が表示されるPlay版を更新する | 更新したあとも広告が表示され、アプリに必要な権限がそろっている(試験ではGoogleのテスト用の広告を使う) | ✅ | <a href="adIsShownAfterTheUpdate-01-before.png"><img src="adIsShownAfterTheUpdate-01-before.png" width="130"></a> <a href="adIsShownAfterTheUpdate-02-after.png"><img src="adIsShownAfterTheUpdate-02-after.png" width="130"></a> |

## 試験ごとの画面

### ✅ adIsShownAfterTheUpdate

<img src="adIsShownAfterTheUpdate-01-before.png" width="260" title="adIsShownAfterTheUpdate-01-before">
<img src="adIsShownAfterTheUpdate-02-after.png" width="260" title="adIsShownAfterTheUpdate-02-after">

### ✅ displayItemsAndSortOrderStay

<img src="displayItemsAndSortOrderStay-01-before.png" width="260" title="displayItemsAndSortOrderStay-01-before">
<img src="displayItemsAndSortOrderStay-02-list-after.png" width="260" title="displayItemsAndSortOrderStay-02-list-after">
<img src="displayItemsAndSortOrderStay-03-after.png" width="260" title="displayItemsAndSortOrderStay-03-after">
