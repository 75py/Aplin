# F-Droid版のリリース手順

F-Droid版(`foss`)は、開発者自身の鍵で署名したAPKをGitHub Releasesに置き、F-Droidが同じソースからビルドしたものと中身が一致することを確認したうえで配布します。ビルド、署名、タグ付け、APKの添付は、非公開のリリース用リポジトリで自動化しています。

## 毎回の手順

1. `app/build.gradle.kts`の`versionCode`と`versionName`、`scripts/verify-foss-apk.sh`の期待値をそろえて上げます。
2. `metadata/en-US/changelogs/<versionCode>.txt`と`metadata/ja-JP/changelogs/<versionCode>.txt`を書きます(500文字まで)。同じ文をGoogle Playのリリースノートにも使うため、どちらの版の利用者が読んでも正しい内容にします。
3. mainにマージした後、Google Playの内部テストに公開します。成功すると、公開したコミットに`5.6.1`の形のタグが付きます。
4. 内部テストで問題がなければ、同じコミットからF-Droid版を公開します。`foss-5.6.1`の形のタグとリリースができ、`aplin-foss-5.6.1.apk`が添付されます。

タグは手で打ちません。F-Droidは`foss-`で始まるタグだけを見て、新しい版を見つけます。Google Playの内部テスト中の版がF-Droidで先に公開されないように、タグを分けています。APKにはコミットのハッシュが入るため、公開したタグは付け替えないでください。

## F-Droidへの申請(最初の1回だけ)

最初の`foss-`タグを公開した後に、[fdroiddata](https://gitlab.com/fdroid/fdroiddata)をフォークし、次の内容を`metadata/com.nagopy.android.aplin.foss.yml`として追加して、マージリクエストを出します。`<...>`の2か所を置き換えます。

```yaml
Categories:
  - App Manager
License: Apache-2.0
AuthorName: 75py
SourceCode: https://github.com/75py/Aplin
IssueTracker: https://github.com/75py/Aplin/issues

AutoName: Aplin

RepoType: git
Repo: https://github.com/75py/Aplin.git
Binaries: https://github.com/75py/Aplin/releases/download/foss-%v/aplin-foss-%v.apk

Builds:
  - versionName: 5.6.1
    versionCode: 48
    commit: <タグfoss-5.6.1のコミットの完全なハッシュ>
    subdir: app
    gradle:
      - foss

AllowedAPKSigningKeys: <証明書のSHA-256。小文字、コロンなし>

AutoUpdateMode: Version
UpdateCheckMode: Tags ^foss-
CurrentVersion: 5.6.1
CurrentVersionCode: 48
```

証明書のSHA-256は、公開したAPKから`apksigner verify --print-certs aplin-foss-5.6.1.apk`で読めます。

## Googleへのパッケージ名の登録(任意)

`com.nagopy.android.aplin.foss`はGoogle Play版とは別のパッケージ名です。[Googleの手順](https://developer.android.com/developer-verification/guides/open-source-app-registration)に沿って、パッケージ名と証明書のSHA-256を登録しておくと、開発者の本人確認の制度が広がった後も、利用者は今までどおりインストールできます。
