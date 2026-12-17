package net.domcraft.loginbonus.reward;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 渡す前に「入るかどうか」を確かめる。 */
public final class InventoryFit {

    /** プレイヤーの持ち物と同じ中身の写しを作り、そこへ入れてみる。 */
    public static boolean fits(Player player, List<ItemStack> items) {
        if (items.isEmpty()) {
            return true;
        }
        ItemStack[] storage = player.getInventory().getStorageContents();
        // createInventory のサイズは 9 の倍数・54 まで。持ち物は 36 だが、念のため丸める
        int size = Math.min(54, Math.max(9, ((storage.length + 8) / 9) * 9));
        // 写しを作る。ここで addItem しても本人の持ち物は動かない
        Inventory copy = Bukkit.createInventory(null, size);
        ItemStack[] cloned = new ItemStack[size];
        for (int i = 0; i < Math.min(size, storage.length); i++) {
            cloned[i] = storage[i] == null ? null : storage[i].clone();
        }
        copy.setContents(cloned);

        for (ItemStack item : items) {
            if (!copy.addItem(item.clone()).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private InventoryFit() {
    }
}
