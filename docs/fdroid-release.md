# F-Droid版のリリース手順

F-Droid版(`foss`)は、開発者自身の鍵で署名したAPKをGitHub Releasesに置き、F-Droidが同じソースからビルドしたものと中身が一致することを確認したうえで配布します。

## 1. 鍵を作る(最初の1回だけ)

Google Play用とは別に、F-Droid版専用の鍵を作ります。リポジトリの外で実行してください。

```sh
keytool -genkeypair -v -keystore aplin-foss.jks -alias aplin-foss \
  -keyalg RSA -keysize 4096 -validity 10000
```

`aplin-foss.jks`とパスワードは、必ず別の場所にもバックアップしてください。なくすと、同じアプリとして更新を出せなくなります。どちらもリポジトリに入れたり、他人やAIに渡したりしないでください。

## 2. バージョンとタグ

1. `app/build.gradle.kts`の`versionCode`と`versionName`、`scripts/verify-foss-apk.sh`の期待値をそろえます。
2. `metadata/en-US/changelogs/<versionCode>.txt`と`metadata/ja-JP/changelogs/<versionCode>.txt`を書きます(500文字まで)。同じ文をGoogle Playのリリースノートにも使うため、どちらの版の利用者が読んでも正しい内容にします。
3. mainにマージした後、そのコミットに`versionName`と同じ名前のタグを打ちます。これまでと同じく、先頭に`v`は付けません。

```sh
git switch main && git pull
git tag 5.6.0
git push origin 5.6.0
```

APKにはコミットのハッシュが入るため、公開後にタグを付け替えないでください。

## 3. ビルドと署名

`ANDROID_HOME`を設定し、Android SDK Build-Tools 36.0.0を入れた状態で実行します。Android Studioの署名機能は使わないでください。

```sh
scripts/build-foss-release.sh /path/to/aplin-foss.jks aplin-foss
```

途中で鍵のパスワードを聞かれます。終わると、APKの場所と証明書のSHA-256(指紋)が表示されます。

## 4. GitHub Releasesに置く

タグ`5.6.0`のリリースを作り、`aplin-foss-5.6.0.apk`を**ファイル名を変えずに**添付します。F-Droidはこの名前で取りに来ます。

## 5. F-Droidへの申請(最初の1回だけ)

[fdroiddata](https://gitlab.com/fdroid/fdroiddata)をフォークし、次の内容を`metadata/com.nagopy.android.aplin.foss.yml`として追加して、マージリクエストを出します。`<...>`の2か所を置き換えます。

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
Binaries: https://github.com/75py/Aplin/releases/download/%v/aplin-foss-%v.apk

Builds:
  - versionName: 5.6.0
    versionCode: 47
    commit: <タグ5.6.0のコミットの完全なハッシュ>
    subdir: app
    gradle:
      - foss

AllowedAPKSigningKeys: <手順3で表示された証明書のSHA-256>

AutoUpdateMode: Version
UpdateCheckMode: Tags
CurrentVersion: 5.6.0
CurrentVersionCode: 47
```

2回目以降は、手順2から4だけで、F-Droidが新しいタグを見つけて更新します。

## 6. Googleへのパッケージ名の登録(任意)

`com.nagopy.android.aplin.foss`はGoogle Play版とは別のパッケージ名です。[Googleの手順](https://developer.android.com/developer-verification/guides/open-source-app-registration)に沿って、パッケージ名と手順3のSHA-256を登録しておくと、開発者の本人確認の制度が広がった後も、利用者は今までどおりインストールできます。
