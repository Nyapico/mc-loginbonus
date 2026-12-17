package net.domcraft.loginbonus;

import net.domcraft.loginbonus.command.LoginCommand;
import net.domcraft.loginbonus.listener.JoinListener;
import net.domcraft.loginbonus.model.StreakRule;
import net.domcraft.loginbonus.reward.CrateKeyBridge;
import net.domcraft.loginbonus.reward.RewardGiver;
import net.domcraft.loginbonus.reward.RewardTable;
import net.domcraft.loginbonus.storage.BonusStorage;
import net.domcraft.loginbonus.storage.MySqlBonusStorage;
import net.domcraft.loginbonus.storage.YamlBonusStorage;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Locale;
import java.util.Map;

/**
 * ログインボーナス。
 *
 * <p>受け取りは 1 日 1 回で、**hub / main / sigen のどこで受け取ってもその日は終わり**。
 * そのために記録は MySQL を全鯖で共有する（1台だけで動かすときは yaml）。
 *
 * <p>日付の境目は日本時間の 0 時。本番の OS は UTC なので {@link BonusClock} で明示している。
 */
public final class LoginBonusPlugin extends JavaPlugin {

    private BonusStorage storage;
    private BonusService service;
    private Messages messages;
    private LoginBonusPlaceholders placeholders;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        storage = openStorage();
        if (storage == null) {
            getLogger().severe("保存先を用意できませんでした。プラグインを止めます");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        BonusClock clock = new BonusClock(getConfig().getString("timezone", BonusClock.DEFAULT_ZONE));
        CrateKeyBridge crateKeys = hasPlugin("ExcellentCrates") && CrateKeyBridge.isLoaded()
                ? new CrateKeyBridge() : null;
        if (crateKeys == null) {
            getLogger().info("ExcellentCrates が居ないので、キーの配布は使えません（他の報酬は配れます）");
        }

        messages = new Messages(getConfig());
        service = new BonusService(this, storage, clock, new RewardGiver(this, crateKeys),
                readRewards(), readRule());

        PluginCommand command = getCommand("login");
        if (command == null) {
            getLogger().severe("plugin.yml に login コマンドがありません");
        } else {
            LoginCommand executor = new LoginCommand(this, service);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        if (getConfig().getBoolean("notify-on-join", true)) {
            getServer().getPluginManager().registerEvents(
                    new JoinListener(this, service, messages, getConfig().getLong("notify-delay-ticks", 40L)), this);
        }

        if (hasPlugin("PlaceholderAPI")) {
            placeholders = new LoginBonusPlaceholders(this);
            placeholders.register();
            service.observe(placeholders::remember);
            getLogger().info("PlaceholderAPI に %loginbonus_streak% などを登録しました");
        }

        getLogger().info("ログインボーナスを開始しました（日付の区切り: " + clock.zone()
                + " / 保存先: " + storage.getClass().getSimpleName() + "）");
    }

    private BonusStorage openStorage() {
        String type = getConfig().getString("database.type", "mysql").toLowerCase(Locale.ROOT);
        if (!type.equals("mysql")) {
            return new YamlBonusStorage(this);
        }
        MySqlBonusStorage mysql = new MySqlBonusStorage(this);
        if (mysql.init()) {
            return mysql;
        }
        if (getConfig().getBoolean("database.strict", true)) {
            // 黙って yaml へ落ちると、鯖ごとに別の記録が育ってしまう
            getLogger().severe("MySQL に繋げませんでした。strict: true なので yaml へは切り替えません");
            return null;
        }
        getLogger().severe("MySQL に繋げないので yaml で動かします（この鯖だけの記録になります）");
        return new YamlBonusStorage(this);
    }

    private RewardTable readRewards() {
        ConfigurationSection section = getConfig().getConfigurationSection("rewards");
        Map<String, Object> rewards = section == null ? Map.of() : section.getValues(false);
        RewardTable table = RewardTable.parse(rewards, warning -> getLogger().warning(warning));
        if (table.isEmpty()) {
            getLogger().info("配るものが設定されていません（/login は「今日の配布はありません」と答えます）");
        }
        return table;
    }

    private StreakRule readRule() {
        return new StreakRule(getConfig().getBoolean("reset-streak-on-miss", true));
    }

    /** /login reload から呼ぶ。保存先の設定は読み直さない（切り替えるなら再起動）。 */
    public void reloadSettings() {
        reloadConfig();
        messages = new Messages(getConfig());
        service.updateConfig(readRewards(), readRule());
    }

    public BonusService service() {
        return service;
    }

    public Messages messages() {
        return messages;
    }

    private boolean hasPlugin(String name) {
        var plugin = getServer().getPluginManager().getPlugin(name);
        return plugin != null && plugin.isEnabled();
    }

    @Override
    public void onDisable() {
        if (placeholders != null) {
            placeholders.unregister();
        }
        if (storage != null) {
            storage.close();
        }
    }
}
