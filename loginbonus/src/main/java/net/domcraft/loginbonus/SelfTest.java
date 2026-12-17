package net.domcraft.loginbonus;

import net.domcraft.loginbonus.model.StreakRule;
import net.domcraft.loginbonus.reward.CommandReward;
import net.domcraft.loginbonus.reward.CrateKeyReward;
import net.domcraft.loginbonus.reward.ItemReward;
import net.domcraft.loginbonus.reward.MoneyReward;
import net.domcraft.loginbonus.reward.Reward;
import net.domcraft.loginbonus.reward.RewardTable;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * サーバーを立てずに走らせる検証。
 *
 * <pre>
 *   java -cp dist/loginbonus-&lt;version&gt;.jar net.domcraft.loginbonus.SelfTest
 * </pre>
 *
 * <p>見るのは3つ。日付の境目（本番が UTC なので一番危ない）、連続日数の数え方、報酬設定の読み取り。
 * Bukkit には触らないので、この3つはサーバー無しで確かめられる。
 */
public final class SelfTest {

    private static int ok;
    private static int ng;

    public static void main(String[] args) {
        dates();
        streaks();
        rewards();

        System.out.printf("%n== selftest: OK %d / NG %d%n", ok, ng);
        if (ng > 0) {
            System.exit(1);
        }
    }

    // --- 日付の境目 ---------------------------------------------------------

    private static void dates() {
        section("日付の境目（本番の OS は UTC）");

        check("JST 0:00 ちょうどは、その日になる",
                todayAtUtc("2026-09-21T15:00:00Z").equals(LocalDate.of(2026, 9, 22)));
        check("JST 23:59 はまだ同じ日",
                todayAtUtc("2026-09-22T14:59:00Z").equals(LocalDate.of(2026, 9, 22)));
        check("JST 0:00 の 1 分前は前日",
                todayAtUtc("2026-09-21T14:59:00Z").equals(LocalDate.of(2026, 9, 21)));
        check("UTC ではまだ前日でも、JST では翌日になっている",
                todayAtUtc("2026-09-21T16:30:00Z").equals(LocalDate.of(2026, 9, 22)));

        // タイムゾーンを指定し忘れた場合との差。ここがズレると 9 時間早く配ってしまう
        LocalDate utcDate = LocalDate.ofInstant(Instant.parse("2026-09-21T16:30:00Z"), ZoneOffset.UTC);
        check("UTC のまま数えると 1 日ずれる（この差を潰すのが BonusClock）: utc=" + utcDate,
                !utcDate.equals(todayAtUtc("2026-09-21T16:30:00Z")));

        check("知らないタイムゾーン名は Asia/Tokyo に落ちる",
                new BonusClock("Mars/Olympus").zone().getId().equals("Asia/Tokyo"));
    }

    private static LocalDate todayAtUtc(String instant) {
        return new BonusClock("Asia/Tokyo", Clock.fixed(Instant.parse(instant), ZoneOffset.UTC)).today();
    }

    // --- 連続日数 -----------------------------------------------------------

    private static void streaks() {
        section("連続日数");

        LocalDate today = LocalDate.of(2026, 9, 22);
        StreakRule reset = new StreakRule(true);
        StreakRule keep = new StreakRule(false);

        check("初めての人は 1", reset.nextStreak(null, 0, today) == 1);
        check("昨日の続きは +1", reset.nextStreak(today.minusDays(1), 4, today) == 5);
        check("途切れたら 1 に戻す", reset.nextStreak(today.minusDays(3), 9, today) == 1);
        check("reset-streak-on-miss: false なら途切れても足す",
                keep.nextStreak(today.minusDays(3), 9, today) == 10);
        check("今日ぶんは増やさない", reset.nextStreak(today, 4, today) == 4);
        check("月をまたいでも続く", reset.nextStreak(LocalDate.of(2026, 8, 31), 2, LocalDate.of(2026, 9, 1)) == 3);
        check("年をまたいでも続く", reset.nextStreak(LocalDate.of(2026, 12, 31), 7, LocalDate.of(2027, 1, 1)) == 8);
    }

    // --- 報酬の設定 ---------------------------------------------------------

    private static void rewards() {
        section("報酬の設定");

        List<String> warnings = new ArrayList<>();
        Map<String, Object> config = Map.of(
                "daily", List.of(
                        Map.of("type", "crate-key", "key", "daily_key", "amount", 1),
                        Map.of("type", "money", "amount", 500),
                        Map.of("type", "command", "command", "say %player% がログインしました"),
                        Map.of("type", "item", "material", "diamond", "amount", 2),
                        Map.of("type", "unknown-type")),
                "by-streak", Map.of("enabled", false, "cycle", 7,
                        "days", Map.of(1, List.of(Map.of("type", "item", "material", "BREAD", "amount", 3)),
                                7, List.of(Map.of("type", "item", "material", "DIAMOND_BLOCK")))));

        RewardTable table = RewardTable.parse(config, warnings::add);
        List<Reward> daily = table.forStreak(1);

        check("4 件読めて、知らない type は落とす（警告 " + warnings.size() + " 件）",
                daily.size() == 4 && warnings.size() == 1);
        check("crate-key を読める", daily.get(0) instanceof CrateKeyReward key
                && key.keyId().equals("daily_key") && key.amount() == 1);
        check("money を読める", daily.get(1) instanceof MoneyReward money && money.amount() == 500);
        check("command を読める", daily.get(2) instanceof CommandReward);
        check("item は material を大文字にする", daily.get(3) instanceof ItemReward item
                && item.material().equals("DIAMOND") && item.amount() == 2);
        check("キーとアイテムは持ち物の空きが要る",
                daily.get(0).needsInventorySpace() && daily.get(3).needsInventorySpace());
        check("お金とコマンドは空きが要らない",
                !daily.get(1).needsInventorySpace() && !daily.get(2).needsInventorySpace());

        check("by-streak が false の間は、何日目でも daily を配る",
                table.forStreak(1) == daily && table.forStreak(7) == daily && table.forStreak(99) == daily);

        // ★ ここを true にするだけで日別に切り替わる、という確かめ
        Map<String, Object> enabled = Map.of(
                "daily", List.of(Map.of("type", "item", "material", "STONE")),
                "by-streak", Map.of("enabled", true, "cycle", 7,
                        "days", Map.of(1, List.of(Map.of("type", "item", "material", "BREAD")),
                                7, List.of(Map.of("type", "item", "material", "DIAMOND_BLOCK")))));
        RewardTable byDay = RewardTable.parse(enabled, warnings::add);
        check("1 日目は 1 のもの", material(byDay.forStreak(1)).equals("BREAD"));
        check("2〜6 日目は、それ以下で一番近い日のもの", material(byDay.forStreak(3)).equals("BREAD"));
        check("7 日目は 7 のもの", material(byDay.forStreak(7)).equals("DIAMOND_BLOCK"));
        check("8 日目は 1 日目へ戻る（cycle 7）", material(byDay.forStreak(8)).equals("BREAD"));
        check("15 日目も 1 日目（cycle 7）", material(byDay.forStreak(15)).equals("BREAD"));

        Map<String, Object> noCycle = Map.of(
                "by-streak", Map.of("enabled", true, "cycle", 0,
                        "days", Map.of(1, List.of(Map.of("type", "item", "material", "BREAD")),
                                7, List.of(Map.of("type", "item", "material", "DIAMOND_BLOCK")))));
        RewardTable endless = RewardTable.parse(noCycle, warnings::add);
        check("cycle: 0 なら 8 日目以降は最後のものが続く",
                material(endless.forStreak(8)).equals("DIAMOND_BLOCK")
                        && material(endless.forStreak(100)).equals("DIAMOND_BLOCK"));

        RewardTable empty = RewardTable.parse(Map.of(), warnings::add);
        check("何も書いていなければ空（/login は「配布なし」と答える）", empty.isEmpty());
    }

    private static String material(List<Reward> rewards) {
        return rewards.isEmpty() || !(rewards.get(0) instanceof ItemReward item) ? "" : item.material();
    }

    // --- 道具 ---------------------------------------------------------------

    private static void section(String name) {
        System.out.println();
        System.out.println("== " + name);
    }

    private static void check(String label, boolean passed) {
        if (passed) {
            ok++;
            System.out.println("  OK   " + label);
        } else {
            ng++;
            System.out.println("  NG   " + label);
        }
    }

    private SelfTest() {
    }
}
