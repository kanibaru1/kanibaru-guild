# かにばる ギルド管理サイト

Supabaseを使った、ギルドメンバー共有型の管理サイトです。

## 公開方法
このリポジトリは GitHub Pages で公開できます。
GitHub の **Settings → Pages → Build and deployment → Source** を **GitHub Actions** に設定してください。
設定後、Actions タブで Pages のデプロイが完了すると、公開URLが表示されます。

## 主な機能
- メールアドレス・パスワードによる新規登録／ログイン
- メンバー一覧、プロフィール、戦力ランキング
- 活動予定の登録（管理者）
- 出欠の登録・変更と全員への共有
- お知らせ投稿（管理者）
- 共有パーティ編成

## Supabase
接続先はブラウザ公開用の Project URL と Publishable Key のみです。
service_role / secret key は含めていません。
DB側ではRLSでアクセスを制限しています。

公開URLを発行した後、Supabase Dashboard の Authentication → URL Configuration で Site URL と Redirect URLs に公開URLを追加してください。


公開設定後のデプロイ確認用更新です。
