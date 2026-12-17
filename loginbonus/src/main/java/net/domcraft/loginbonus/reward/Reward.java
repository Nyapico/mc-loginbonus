package net.domcraft.loginbonus.reward;

/**
 * 配るもの1つ。
 *
 * <p>Bukkit の型を持たせていないのは、設定の読み取りをサーバー無しで検証できるようにするため。
 * 実物（ItemStack）へ変える仕事は {@link RewardGiver} が持つ。
 */
public sealed interface Reward permits ItemReward, CrateKeyReward, MoneyReward, CommandReward {

    /** ログや /login status に出す説明。 */
    String describe();

    /** 持ち物の空きが要るか。要るものは満杯チェックの対象になる。 */
    default boolean needsInventorySpace() {
        return false;
    }
}
