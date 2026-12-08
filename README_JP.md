# Pixelin

<p align="left">
  <a href="README.md">English</a> ｜ 
  <a href="README_CN.md">简体中文</a> ｜ 
  <strong>日本語</strong>
</p>

---

## はじめに

Pixelin は、ドット絵の描画、レイヤー管理、コマ送りアニメーション、カラーパレット編集に対応した Android 向けピクセルアートエディターです。インターフェースは簡体字中国語、英語、日本語に対応しています。Kotlin で開発され、[Aseprite](https://github.com/aseprite/aseprite) に着想を得ながら、モバイル端末向けに操作方法を調整しています。

> Pixelin は現在開発中です。機能やインターフェースは変更される場合があります。

---

## 主な機能

- **描画**：ブラシ、消しゴム、塗りつぶし、スポイト、選択、移動に加え、直線、曲線、矩形、楕円、アイソメトリック描画ツールを利用できます。
- **編集**：元に戻す／やり直し、キャンバスの拡大・縮小と全体表示、ピクセルグリッド、複数の表示テーマに対応しています。
- **レイヤー**：レイヤーの作成、複製、名前変更、結合、表示状態と不透明度の調整、レイヤーグループに対応しています。
- **アニメーション**：フレームと表示時間の管理、アニメーションのプレビュー、オニオンスキン、フレームタグに対応しています。
- **パレット**：内蔵パレットの利用や色の編集、カスタムパレットの作成ができます。JASC-PAL、GIMP Palette、16 進カラーリスト、RGB テキストをインポートできます。
- **ファイル**：PNG、JPEG、WebP 画像を読み込めます。編集可能なプロジェクトは Pixelin 独自の `.pixelin` 形式で保存し、PNG 画像として書き出せます。

Aseprite ファイルの読み込み、GIF やスプライトシートの書き出しには現在対応していません。

---

## ビルドと実行

ビルド済みバージョンが公開されている場合は、このリポジトリの **[Releases](https://github.com/Abcd2024abc/Pixelin/releases)**。

動作要件：Android 7.0（API 24）以降。

### 必要な環境

- Android Studio、またはコマンドラインで Gradle を実行できる環境
- Android SDK：API 37
- JDK 25
- 初回ビルド時に Gradle、Android プラグイン、依存関係を取得するためのインターネット接続

Android Studio でリポジトリのルートフォルダーを開き、Gradle の同期が完了したら `app` 構成を実行してください。または、リポジトリのルートから次のコマンドを実行します。

```powershell
# Windows：Debug APK をビルド
.\gradlew.bat :app:assembleDebug

# ローカルの単体テストを実行
.\gradlew.bat :app:testDebugUnitTest
```

macOS / Linux では `.\gradlew.bat` の代わりに `./gradlew` を使用してください。

Debug APK の出力先：

```text
app/build/outputs/apk/debug/app-debug.apk
```

Gradle Wrapper 9.9.2 と Android Gradle Plugin 9.5.1 を使用しています。

---

## 不具合報告・機能の提案

不具合を見つけた場合や改善案がある場合は、このリポジトリに Issue を作成してください。

## 関連ドキュメント

- [ツールドキュメント](docs/TOOL_DOSC_JP.md)