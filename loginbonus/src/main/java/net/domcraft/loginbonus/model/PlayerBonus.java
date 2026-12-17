package net.domcraft.loginbonus.model;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 1人ぶんの記録。
 *
 * @param lastClaimed 最後に受け取った日（日本時間）。一度も受け取っていなければ null
 * @param streak      連続日数。今は報酬を変えていないが、数えるのは最初から続けている
 * @param totalDays   累計で受け取った日数
 */
public record PlayerBonus(UUID uuid, String name, LocalDate lastClaimed, int streak, int totalDays) {

    public static PlayerBonus empty(UUID uuid, String name) {
        return new PlayerBonus(uuid, name, null, 0, 0);
    }

    public boolean claimedOn(LocalDate date) {
        return lastClaimed != null && lastClaimed.equals(date);
    }
}
