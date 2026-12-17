# loginbonus

毎日のログインボーナス。受け取りは `/login`。

- **日付が変わるのは日本時間の 0 時。** 本番サーバーの OS は UTC なので、
  `BonusClock` で `Asia/Tokyo` を明示している。**日付を作るコードはここだけに置く**
- **hub / main / sigen のどこで受け取っても、その日はおしまい。**
  MySQL を全鯖で共有し、「その日まだ受け取っていない行だけを更新する」1回の UPDATE で判定する
- **持ち物が満杯なら何も渡さず、受け取り済みにもしない**
- 連続日数は**今から数えている**。配るものを日数で変えるのは、config の `by-streak` を
  `enabled: true` にするだけでよい

## 二重取りをどう防いでいるか

読んでから書くのではなく、条件つきの UPDATE 1 発にしている。

```sql
UPDATE loginbonus_players
   SET last_claimed = ?, streak = ?, total_days = total_days + 1
 WHERE uuid = ? AND (last_claimed IS NULL OR last_claimed < ?)
```

更新行数が 0 なら「他の鯖で先に受け取られた」。hub と main に同時に入っていても取れない。

## 渡す順番

**確定させてから渡す、ではなく、渡せると確かめてから確定させる。**

```
peek（非同期）→ 配るものを決める → 持ち物に入るか試す（同期）
  → 入るなら claimToday で確定（非同期）→ 渡す（同期）
```

確定後に渡せなかったとき（渡す直前のログアウトなど）は `restore` で記録を巻き戻すので、
受け取れていないのに消費される、ということが起きない。

## 報酬の書き方

`type` は4種類。**満杯かどうかを事前に判定できるのは `item` と `crate-key` だけ。**

| type | 何を配るか |
|---|---|
| `item` | 素のアイテム（`material` は Bukkit の名前） |
| `crate-key` | ExcellentCrates のキー（現物）。`key` はキーの ID |
| `money` | Vault のお金 |
| `command` | コンソールから実行。`%player%` が MCID に変わる |

キーをコマンド（`crate key give`）ではなく API から現物で取っているのは、
**渡す前に持ち物へ入るかどうかを確かめるため**。仮想キーは持ち物に入らないので弾く。

## ビルドと検証

```bash
bash build.sh
java -cp dist/loginbonus-1.0.0.jar net.domcraft.loginbonus.SelfTest
```

SelfTest は Bukkit に触らない部分（**日付の境目**・連続日数・報酬設定の読み取り）を見る。
依存 jar は `../NationSystem/libs`（paper-api / Vault / adventure）と

## 置くときの注意

- **`database.type: mysql` を全鯖で同じ DB に向けること。** yaml のままだと鯖ごとに別の記録が育つ
- `database.strict: true` は、MySQL に繋げなかったときに黙って yaml へ落ちないための歯止め
- `characterEncoding` は **UTF-8**。`utf8mb4` と書くと接続できない
- キーを配るなら ExcellentCrates が同じ鯖に要る（無い場合は起動時にログへ出て、キー以外は配れる）
