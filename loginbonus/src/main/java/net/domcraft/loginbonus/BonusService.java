package net.domcraft.loginbonus;

import net.domcraft.loginbonus.model.ClaimResult;
import net.domcraft.loginbonus.model.PlayerBonus;
import net.domcraft.loginbonus.model.StreakRule;
import net.domcraft.loginbonus.reward.InventoryFit;
import net.domcraft.loginbonus.reward.Reward;
import net.domcraft.loginbonus.reward.RewardGiver;
import net.domcraft.loginbonus.reward.RewardTable;
import net.domcraft.loginbonus.storage.BonusStorage;
import net.domcraft.loginbonus.storage.StorageException;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * /login の本体。
 *
 * <p>DB に触るのは非同期、持ち物に触るのは同期（メインスレッド）。行ったり来たりするのは
 * そのため。**「先に確定させてから渡す」ではなく「渡せると確かめてから確定させる」**順にしてある。
 * 確定後に渡せなかったときは記録を巻き戻すので、受け取れていないのに消費されることはない。
 */
public final class BonusService {

    private final JavaPlugin plugin;
    private final BonusStorage storage;
    private final BonusClock clock;
    private final RewardGiver giver;
    private volatile RewardTable rewards;
    private volatile StreakRule rule;
    /** 表示用の控えを持っている人（PlaceholderAPI）へ知らせる。 */
    private volatile Consumer<PlayerBonus> observer = bonus -> { };

    public BonusService(JavaPlugin plugin, BonusStorage storage, BonusClock clock,
                        RewardGiver giver, RewardTable rewards, StreakRule rule) {
        this.plugin = plugin;
        this.storage = storage;
        this.clock = clock;
        this.giver = giver;
        this.rewards = rewards;
        this.rule = rule;
    }

    public void observe(Consumer<PlayerBonus> observer) {
        this.observer = observer;
    }

    public void updateConfig(RewardTable rewards, StreakRule rule) {
        this.rewards = rewards;
        this.rule = rule;
    }

    public BonusClock clock() {
        return clock;
    }

    public BonusStorage storage() {
        return storage;
    }

    public RewardTable rewards() {
        return rewards;
    }

    public StreakRule rule() {
        return rule;
    }

    /** 今日ぶんを受け取れるか調べる（読むだけ）。結果はメインスレッドで返す。 */
    public void peek(Player player, Consumer<PlayerBonus> callback) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            PlayerBonus bonus;
            try {
                bonus = storage.peek(player.getUniqueId(), player.getName());
            } catch (StorageException e) {
                plugin.getLogger().warning("記録を読めませんでした: " + e.getMessage());
                bonus = null;
            }
            PlayerBonus result = bonus;
            Bukkit.getScheduler().runTask(plugin, () -> {
                observer.accept(result);
                callback.accept(result);
            });
        });
    }

    /** 受け取る。結果はメインスレッドで返す。 */
    public void claim(Player player, Consumer<ClaimResult> callback) {
        LocalDate today = clock.today();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            PlayerBonus current;
            try {
                current = storage.peek(player.getUniqueId(), player.getName());
            } catch (StorageException e) {
                plugin.getLogger().warning("記録を読めませんでした: " + e.getMessage());
                finish(callback, ClaimResult.ERROR);
                return;
            }
            if (current.claimedOn(today)) {
                finish(callback, ClaimResult.ALREADY_TODAY);
                return;
            }

            int expectedStreak = rule.nextStreak(current.lastClaimed(), current.streak(), today);
            List<Reward> list = rewards.forStreak(expectedStreak);
            if (list.isEmpty()) {
                finish(callback, ClaimResult.NO_REWARD);
                return;
            }

            // 持ち物に触るのでメインスレッドへ戻る
            PlayerBonus snapshot = current;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                List<ItemStack> items = giver.buildItems(list);
                if (items == null) {
                    callback.accept(ClaimResult.ERROR);
                    return;
                }
                if (!InventoryFit.fits(player, items)) {
                    callback.accept(ClaimResult.INVENTORY_FULL);
                    return;
                }
                // 渡せることが分かったので、ここで初めて確定させる
                Bukkit.getScheduler().runTaskAsynchronously(plugin,
                        () -> confirm(player, today, snapshot, expectedStreak, list, items, callback));
            });
        });
    }

    private void confirm(Player player, LocalDate today, PlayerBonus snapshot, int expectedStreak,
                         List<Reward> expectedRewards, List<ItemStack> expectedItems,
                         Consumer<ClaimResult> callback) {
        Optional<PlayerBonus> claimed;
        try {
            claimed = storage.claimToday(player.getUniqueId(), player.getName(), today, rule);
        } catch (StorageException e) {
            plugin.getLogger().warning("受け取りを記録できませんでした: " + e.getMessage());
            finish(callback, ClaimResult.ERROR);
            return;
        }
        if (claimed.isEmpty()) {
            // 別の鯖で先に受け取られた
            finish(callback, ClaimResult.ALREADY_TODAY);
            return;
        }

        PlayerBonus after = claimed.get();
        List<Reward> finalRewards = expectedRewards;
        List<ItemStack> finalItems = expectedItems;
        if (after.streak() != expectedStreak) {
            // 下見と食い違った（同じ人が別の鯖から同時に打った等）。確定した日数のほうで配り直す
            plugin.getLogger().info("連続日数が下見と違いました（" + expectedStreak + " → " + after.streak()
                    + "）。確定した日数で配ります");
            finalRewards = rewards.forStreak(after.streak());
            finalItems = null;
        }

        List<Reward> rewardList = finalRewards;
        List<ItemStack> itemList = finalItems;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                rollback(snapshot, "渡す前にログアウトしました");
                return;
            }
            List<ItemStack> items = itemList != null ? itemList : giver.buildItems(rewardList);
            if (items == null || !InventoryFit.fits(player, items)) {
                rollback(snapshot, "持ち物に入りませんでした");
                callback.accept(items == null ? ClaimResult.ERROR : ClaimResult.INVENTORY_FULL);
                return;
            }
            giver.give(player, rewardList, items);
            observer.accept(after);
            callback.accept(ClaimResult.CLAIMED);
        });
    }

    /** 確定させたのに渡せなかったとき、記録を元へ戻す。 */
    private void rollback(PlayerBonus snapshot, String why) {
        plugin.getLogger().warning(snapshot.name() + " の受け取りを巻き戻します: " + why);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                storage.restore(snapshot);
            } catch (StorageException e) {
                plugin.getLogger().severe("巻き戻せませんでした（" + snapshot.name()
                        + " は今日ぶんを受け取れません）: " + e.getMessage());
            }
        });
    }

    private void finish(Consumer<ClaimResult> callback, ClaimResult result) {
        Bukkit.getScheduler().runTask(plugin, () -> callback.accept(result));
    }
}
