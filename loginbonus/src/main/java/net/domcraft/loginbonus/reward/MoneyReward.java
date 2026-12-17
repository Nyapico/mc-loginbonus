package net.domcraft.loginbonus.reward;

/** Vault 経由のお金。Vault が居ないサーバーでは配れないので、その場合は警告を出して飛ばす。 */
public record MoneyReward(double amount) implements Reward {

    @Override
    public String describe() {
        return amount + " 円";
    }
}
