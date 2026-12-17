package net.domcraft.loginbonus.storage;

import net.domcraft.loginbonus.model.PlayerBonus;
import net.domcraft.loginbonus.model.StreakRule;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.UUID;

/**
 * ファイル保存。**1台で動かすとき用**（開発機など）。
 *
 * <p>複数の鯖から同じファイルを触ることはできないので、本番では mysql を使う。
 */
public final class YamlBonusStorage implements BonusStorage {

    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    public YamlBonusStorage(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    @Override
    public synchronized PlayerBonus peek(UUID uuid, String name) {
        String path = uuid.toString();
        if (!data.contains(path)) {
            return PlayerBonus.empty(uuid, name);
        }
        LocalDate last = null;
        String raw = data.getString(path + ".last-claimed");
        if (raw != null && !raw.isBlank()) {
            try {
                last = LocalDate.parse(raw);
            } catch (DateTimeParseException e) {
                plugin.getLogger().warning(path + " の last-claimed が読めません: " + raw);
            }
        }
        return new PlayerBonus(uuid, name == null ? data.getString(path + ".name", "") : name,
                last, data.getInt(path + ".streak"), data.getInt(path + ".total-days"));
    }

    @Override
    public synchronized Optional<PlayerBonus> claimToday(UUID uuid, String name, LocalDate today, StreakRule rule)
            throws StorageException {
        PlayerBonus current = peek(uuid, name);
        if (current.claimedOn(today)) {
            return Optional.empty();
        }
        PlayerBonus next = new PlayerBonus(uuid, name, today,
                rule.nextStreak(current.lastClaimed(), current.streak(), today),
                current.totalDays() + 1);
        write(next);
        return Optional.of(next);
    }

    @Override
    public synchronized void restore(PlayerBonus previous) throws StorageException {
        write(previous);
    }

    @Override
    public synchronized void reset(UUID uuid) throws StorageException {
        data.set(uuid.toString(), null);
        save();
    }

    private void write(PlayerBonus bonus) throws StorageException {
        String path = bonus.uuid().toString();
        data.set(path + ".name", bonus.name());
        data.set(path + ".last-claimed", bonus.lastClaimed() == null ? null : bonus.lastClaimed().toString());
        data.set(path + ".streak", bonus.streak());
        data.set(path + ".total-days", bonus.totalDays());
        save();
    }

    private void save() throws StorageException {
        try {
            if (!file.getParentFile().exists() && !file.getParentFile().mkdirs()) {
                throw new IOException("フォルダを作れませんでした: " + file.getParent());
            }
            data.save(file);
        } catch (IOException e) {
            throw new StorageException("players.yml を保存できませんでした", e);
        }
    }

    @Override
    public void close() {
        // 何もしない（保存は都度）
    }
}
