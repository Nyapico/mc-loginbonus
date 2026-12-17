package net.domcraft.loginbonus;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.domcraft.loginbonus.model.PlayerBonus;
import net.domcraft.loginbonus.storage.StorageException;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * %loginbonus_streak% / %loginbonus_total% / %loginbonus_claimed%
 *
 * <p>プレースホルダーはメインスレッドから何度も呼ばれるので、**ここでは DB を読まない**。
 * /login や join のときに書き込まれた手元の控えを返す。
 */
public final class LoginBonusPlaceholders extends PlaceholderExpansion {

    private final LoginBonusPlugin plugin;
    private final Map<UUID, PlayerBonus> cache = new ConcurrentHashMap<>();

    public LoginBonusPlaceholders(LoginBonusPlugin plugin) {
        this.plugin = plugin;
    }

    public void remember(PlayerBonus bonus) {
        if (bonus != null) {
            cache.put(bonus.uuid(), bonus);
        }
    }

    public void forget(UUID uuid) {
        cache.remove(uuid);
    }

    @Override
    public @NotNull String getIdentifier() {
        return "loginbonus";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Nyapico_";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) {
            return "";
        }
        PlayerBonus bonus = cache.get(player.getUniqueId());
        if (bonus == null) {
            return switch (params.toLowerCase()) {
                case "streak", "total" -> "0";
                case "claimed" -> "?";
                default -> null;
            };
        }
        return switch (params.toLowerCase()) {
            case "streak" -> String.valueOf(bonus.streak());
            case "total" -> String.valueOf(bonus.totalDays());
            case "claimed" -> bonus.claimedOn(plugin.service().clock().today()) ? "yes" : "no";
            default -> null;
        };
    }

    /** 起動時などに使う。読めなければ何もしない。 */
    void warmUp(UUID uuid, String name) {
        try {
            remember(plugin.service().storage().peek(uuid, name));
        } catch (StorageException ignored) {
            // 表示用なので失敗しても黙って諦める
        }
    }
}
