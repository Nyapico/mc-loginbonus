package net.domcraft.loginbonus.model;

/** /login の結果。 */
public enum ClaimResult {
    /** 渡した。 */
    CLAIMED,
    /** 今日はもう受け取っている（別のサーバーで受け取った場合も含む）。 */
    ALREADY_TODAY,
    /** 持ち物に入りきらない。受け取り済みにはしていない。 */
    INVENTORY_FULL,
    /** 今日の配布物が設定されていない。 */
    NO_REWARD,
    /** 保存先に触れないなどの失敗。受け取り済みにはしていない。 */
    ERROR
}
