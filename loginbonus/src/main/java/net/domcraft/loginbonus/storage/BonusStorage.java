package net.domcraft.loginbonus.storage;

import net.domcraft.loginbonus.model.PlayerBonus;
import net.domcraft.loginbonus.model.StreakRule;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** 受け取り記録の保存先。 */
public interface BonusStorage {

    /** 読むだけ。/login status と、配るものを決める前の下見に使う。 */
    PlayerBonus peek(UUID uuid, String name) throws StorageException;

    /**
     * 今日ぶんを確定させる。
     *
     * <p><b>全鯖共通・1日1回はここで守る。</b> 「読んでから書く」ではなく
     * 「その日まだ受け取っていない行だけを更新する」1回の UPDATE にしてあるので、
     * hub と main に同時に入っていても二重に取れない。
     *
     * @return 確定した記録。すでに今日ぶんを受け取っていれば empty
     */
    Optional<PlayerBonus> claimToday(UUID uuid, String name, LocalDate today, StreakRule rule)
            throws StorageException;

    /**
     * 確定させたあとで渡せなかったときに、元の値へ戻す。
     * （持ち物が満杯だった／渡す直前に落ちた、など）
     */
    void restore(PlayerBonus previous) throws StorageException;

    /** 記録を消す（/login reset）。 */
    void reset(UUID uuid) throws StorageException;

    void close();
}
