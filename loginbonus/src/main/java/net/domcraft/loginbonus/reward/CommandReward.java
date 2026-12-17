package net.domcraft.loginbonus.reward;

/**
 * コンソールから実行するコマンド。{@code %player%} が MCID に置き換わる。
 *
 * <p>何が起きるか分からないので、**満杯チェックの対象にしない**。
 * 持ち物へ入れるものを配りたいときは item か crate-key を使う。
 */
public record CommandReward(String command) implements Reward {

    @Override
    public String describe() {
        return "/" + command;
    }
}
