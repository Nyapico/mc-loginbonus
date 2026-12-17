package net.domcraft.loginbonus;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 「今日」を決める唯一の場所。
 *
 * <p>本番サーバーの OS は UTC なので、{@code LocalDate.now()} をそのまま使うと
 * 日本時間の 9:00 に日付が変わってしまう。**日付を作るコードはここだけに置く。**
 */
public final class BonusClock {

    public static final String DEFAULT_ZONE = "Asia/Tokyo";

    private final ZoneId zone;
    private final Clock clock;

    public BonusClock(String zoneId) {
        this(zoneId, Clock.systemUTC());
    }

    /** 検証用。clock を差し替えて日付の境目を確かめる。 */
    public BonusClock(String zoneId, Clock clock) {
        ZoneId parsed;
        try {
            parsed = ZoneId.of(zoneId == null || zoneId.isBlank() ? DEFAULT_ZONE : zoneId);
        } catch (Exception e) {
            parsed = ZoneId.of(DEFAULT_ZONE);
        }
        this.zone = parsed;
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), zone);
    }

    public ZoneId zone() {
        return zone;
    }
}
