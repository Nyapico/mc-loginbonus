package net.domcraft.loginbonus.reward;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/** 報酬の設定を実物に変えて渡す。Bukkit に触るのはこの層だけ。 */
public final class RewardGiver {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final JavaPlugin plugin;
    private final CrateKeyBridge crateKeys;

    public RewardGiver(JavaPlugin plugin, CrateKeyBridge crateKeys) {
        this.plugin = plugin;
        this.crateKeys = crateKeys;
    }

    /**
     * 持ち物へ入れるものを組み立てる。
     *
     * @return 組み立てられなければ null（設定の書き間違い。何も渡さない）
     */
    public List<ItemStack> buildItems(List<Reward> rewards) {
        List<ItemStack> items = new ArrayList<>();
        for (Reward reward : rewards) {
            if (reward instanceof ItemReward item) {
                ItemStack stack = buildItem(item);
                if (stack == null) {
                    return null;
                }
                items.add(stack);
            } else if (reward instanceof CrateKeyReward key) {
                if (crateKeys == null) {
                    plugin.getLogger().warning("ExcellentCrates が居ないので キー " + key.keyId() + " を配れません");
                    return null;
                }
                List<ItemStack> stacks = crateKeys.stacks(key.keyId(), key.amount());
                if (stacks == null) {
                    plugin.getLogger().warning("キー '" + key.keyId()
                            + "' が見つからないか、仮想キーです（現物のキーを指定してください）");
                    return null;
                }
                items.addAll(stacks);
            }
        }
        return items;
    }

    /**
     * 渡す。**持ち物に入るかどうかは呼ぶ前に {@link InventoryFit} で確かめておくこと。**
     * ここでは余りが出ない前提で入れる。
     */
    public void give(Player player, List<Reward> rewards, List<ItemStack> items) {
        for (ItemStack item : items) {
            player.getInventory().addItem(item);
        }
        for (Reward reward : rewards) {
            if (reward instanceof MoneyReward money) {
                giveMoney(player, money.amount());
            } else if (reward instanceof CommandReward command) {
                String line = command.command()
                        .replace("%player%", player.getName())
                        .replace("%uuid%", player.getUniqueId().toString());
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
            }
        }
    }

    private ItemStack buildItem(ItemReward reward) {
        Material material = Material.matchMaterial(reward.material());
        if (material == null || material.isAir()) {
            plugin.getLogger().warning("material '" + reward.material() + "' が見つかりません");
            return null;
        }
        ItemStack stack = new ItemStack(material, Math.max(1, reward.amount()));
        if ((reward.displayName() != null && !reward.displayName().isBlank()) || !reward.lore().isEmpty()) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                if (reward.displayName() != null && !reward.displayName().isBlank()) {
                    meta.displayName(LEGACY.deserialize(reward.displayName()));
                }
                if (!reward.lore().isEmpty()) {
                    List<Component> lore = new ArrayList<>();
                    for (String line : reward.lore()) {
                        lore.add(LEGACY.deserialize(line));
                    }
                    meta.lore(lore);
                }
                stack.setItemMeta(meta);
            }
        }
        return stack;
    }

    private void giveMoney(Player player, double amount) {
        RegisteredServiceProvider<Economy> provider =
                Bukkit.getServicesManager().getRegistration(Economy.class);
        if (provider == null) {
            plugin.getLogger().warning("Vault の経済が見つからないので " + amount + " 円を配れませんでした");
            return;
        }
        provider.getProvider().depositPlayer(player, amount);
    }
}
