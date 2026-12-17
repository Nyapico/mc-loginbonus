package net.domcraft.loginbonus.reward;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * config の rewards 節を読む。
 *
 * <p>いまは daily（毎日同じ）だけを使う。連続日数で変えたくなったら by-streak を
 * enabled: true にするだけで、数え続けていた streak がそのまま効く。
 *
 * <p>Bukkit に触らないので、サーバー無しで検証できる（{@code SelfTest}）。
 */
public final class RewardTable {

    private final List<Reward> daily;
    private final boolean byStreakEnabled;
    private final int cycle;
    private final NavigableMap<Integer, List<Reward>> days;

    private RewardTable(List<Reward> daily, boolean byStreakEnabled, int cycle,
                        NavigableMap<Integer, List<Reward>> days) {
        this.daily = daily;
        this.byStreakEnabled = byStreakEnabled;
        this.cycle = cycle;
        this.days = days;
    }

    /**
     * @param rewards config の rewards 節（そのまま Map で渡す）
     * @param warn    設定の書き間違いの報告先
     */
    public static RewardTable parse(Map<?, ?> rewards, Consumer<String> warn) {
        List<Reward> daily = parseList(rewards == null ? null : rewards.get("daily"), "daily", warn);

        boolean enabled = false;
        int cycle = 0;
        NavigableMap<Integer, List<Reward>> days = new TreeMap<>();
        if (rewards != null && rewards.get("by-streak") instanceof Map<?, ?> byStreak) {
            enabled = asBoolean(byStreak.get("enabled"), false);
            cycle = asInt(byStreak.get("cycle"), 0);
            if (byStreak.get("days") instanceof Map<?, ?> dayMap) {
                for (Map.Entry<?, ?> entry : dayMap.entrySet()) {
                    int day = asInt(entry.getKey(), -1);
                    if (day < 1) {
                        warn.accept("by-streak.days のキー '" + entry.getKey() + "' は 1 以上の数字ではないので飛ばします");
                        continue;
                    }
                    days.put(day, parseList(entry.getValue(), "by-streak.days." + day, warn));
                }
            }
        }
        if (enabled && days.isEmpty()) {
            warn.accept("by-streak を有効にしていますが days が空です。daily を配ります");
        }
        return new RewardTable(daily, enabled, Math.max(0, cycle), days);
    }

    /** その日に配るもの。連続日数を使わない設定なら daily をそのまま返す。 */
    public List<Reward> forStreak(int streak) {
        if (!byStreakEnabled || days.isEmpty()) {
            return daily;
        }
        int day = streak < 1 ? 1 : streak;
        if (cycle > 0) {
            day = ((day - 1) % cycle) + 1;
        }
        // ちょうどの日が無ければ、それ以下で一番近い日のものを配る
        Map.Entry<Integer, List<Reward>> entry = days.floorEntry(day);
        if (entry == null) {
            return daily;
        }
        return entry.getValue();
    }

    public boolean isEmpty() {
        if (!byStreakEnabled || days.isEmpty()) {
            return daily.isEmpty();
        }
        return false;
    }

    public boolean byStreakEnabled() {
        return byStreakEnabled;
    }

    private static List<Reward> parseList(Object value, String where, Consumer<String> warn) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        List<Reward> rewards = new ArrayList<>();
        for (Object element : list) {
            if (!(element instanceof Map<?, ?> map)) {
                warn.accept(where + " に読めない項目があります: " + element);
                continue;
            }
            Reward reward = parseOne(map, where, warn);
            if (reward != null) {
                rewards.add(reward);
            }
        }
        return Collections.unmodifiableList(rewards);
    }

    private static Reward parseOne(Map<?, ?> map, String where, Consumer<String> warn) {
        String type = asString(map.get("type"), "").toLowerCase(Locale.ROOT);
        switch (type) {
            case "item" -> {
                String material = asString(map.get("material"), "");
                if (material.isBlank()) {
                    warn.accept(where + ": item に material がありません");
                    return null;
                }
                return new ItemReward(material.toUpperCase(Locale.ROOT), positive(map.get("amount")),
                        asString(map.get("name"), null), asStringList(map.get("lore")));
            }
            case "crate-key", "key" -> {
                String keyId = asString(map.get("key"), "");
                if (keyId.isBlank()) {
                    warn.accept(where + ": crate-key に key がありません");
                    return null;
                }
                return new CrateKeyReward(keyId, positive(map.get("amount")));
            }
            case "money" -> {
                double amount = asDouble(map.get("amount"), 0);
                if (amount <= 0) {
                    warn.accept(where + ": money の amount が 0 以下です");
                    return null;
                }
                return new MoneyReward(amount);
            }
            case "command" -> {
                String command = asString(map.get("command"), "");
                if (command.isBlank()) {
                    warn.accept(where + ": command が空です");
                    return null;
                }
                return new CommandReward(command);
            }
            default -> {
                warn.accept(where + ": 知らない type '" + map.get("type") + "' なので飛ばします");
                return null;
            }
        }
    }

    private static int positive(Object value) {
        return Math.max(1, asInt(value, 1));
    }

    private static String asString(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static List<String> asStringList(Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (Object element : list) {
            result.add(String.valueOf(element));
        }
        return result;
    }

    private static int asInt(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double asDouble(Object value, double fallback) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean asBoolean(Object value, boolean fallback) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value == null) {
            return fallback;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }
}
