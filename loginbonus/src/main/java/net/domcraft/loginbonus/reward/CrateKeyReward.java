package net.domcraft.loginbonus.reward;

/**
 * ExcellentCrates のキー（現物）。
 *
 * <p>キーのアイテムは ExcellentCrates が持っているので、{@code CratesAPI} から取って渡す。
 * コマンド（{@code crate key give ...}）でも配れるが、そちらだと**持ち物が満杯のときに
 * 入るかどうかを事前に確かめられない**ため、現物を扱うこちらを既定にしている。
 */
public record CrateKeyReward(String keyId, int amount) implements Reward {

    @Override
    public String describe() {
        return "キー " + keyId + " x" + amount;
    }

    @Override
    public boolean needsInventorySpace() {
        return true;
    }
}
