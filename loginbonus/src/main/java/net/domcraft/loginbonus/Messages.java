package net.domcraft.loginbonus;

import net.domcraft.loginbonus.model.ClaimResult;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/** プレイヤーへ出す文言。config で差し替えられる。 */
public final class Messages {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final String claimed;
    private final String alreadyToday;
    private final String inventoryFull;
    private final String noReward;
    private final String error;
    private final String available;

    public Messages(FileConfiguration config) {
        this.claimed = config.getString("messages.claimed",
                "&a[ログインボーナス] &f今日のぶんを受け取りました");
        this.alreadyToday = config.getString("messages.already-today",
                "&e[ログインボーナス] &f今日のぶんは受け取り済みです（他のサーバーで受け取った場合も含みます）");
        this.inventoryFull = config.getString("messages.inventory-full",
                "&c[ログインボーナス] &f持ち物がいっぱいです。空けてからもう一度 &f/login");
        this.noReward = config.getString("messages.no-reward",
                "&7[ログインボーナス] &f今日の配布はありません");
        this.error = config.getString("messages.error",
                "&c[ログインボーナス] &f受け取れませんでした。少しあとでもう一度どうぞ");
        this.available = config.getString("messages.available",
                "&a[ログインボーナス] &f今日のぶんが受け取れます: &e/login");
    }

    public void send(Player player, ClaimResult result) {
        player.sendMessage(line(switch (result) {
            case CLAIMED -> claimed;
            case ALREADY_TODAY -> alreadyToday;
            case INVENTORY_FULL -> inventoryFull;
            case NO_REWARD -> noReward;
            case ERROR -> error;
        }));
    }

    public void sendAvailable(Player player) {
        player.sendMessage(line(available));
    }

    private static Component line(String text) {
        return LEGACY.deserialize(text);
    }
}
