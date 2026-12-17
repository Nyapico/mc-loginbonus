package net.domcraft.loginbonus.model;

import java.time.LocalDate;

/**
 * 連続ログインの数え方。
 *
 * <p>いまは連続日数で配るものを変えていないが、**数えるのは最初からやっておく**。
 * あとで config の by-streak を有効にした時点の日数から、そのまま繋がる。
 *
 * @param resetOnMiss 途切れたら 1 に戻すか。false なら途切れても足し続ける（累計ログイン日数扱い）
 */
public record StreakRule(boolean resetOnMiss) {

    /** 今日ぶんを受け取るときの、新しい連続日数。 */
    public int nextStreak(LocalDate lastClaimed, int currentStreak, LocalDate today) {
        if (lastClaimed == null) {
            return 1;
        }
        if (lastClaimed.equals(today)) {
            // 受け取り済み。呼ばれない想定だが、増やさないでおく
            return Math.max(currentStreak, 1);
        }
        if (lastClaimed.plusDays(1).equals(today)) {
            return currentStreak + 1;
        }
        return resetOnMiss ? 1 : currentStreak + 1;
    }
}
