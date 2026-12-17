package net.domcraft.loginbonus.reward;

import org.bukkit.inventory.ItemStack;
import su.nightexpress.excellentcrates.CratesAPI;
import su.nightexpress.excellentcrates.key.CrateKey;

import java.util.ArrayList;
import java.util.List;

/**
 * ExcellentCrates のキーを現物で取り出す。
 *
 * <p>ExcellentCrates が入っていないサーバーでは**このクラスに触らない**
 * （触ると NoClassDefFoundError）。呼ぶ前に {@code CrateKeyBridge.isAvailable()} を確かめること。
 *
 * <p>コマンド（crate key give）ではなく API から現物を取るのは、
 * <b>渡す前に持ち物へ入るかどうかを確かめるため</b>。
 */
public final class CrateKeyBridge {

    /** ExcellentCrates が読み込まれているか。Bukkit の PluginManager で見てから呼ぶ。 */
    public static boolean isLoaded() {
        try {
            return CratesAPI.isLoaded();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * キー1件ぶんの現物。
     *
     * @return 見つからなければ null。まとめられないキーは 1 個ずつの束にして返す
     */
    public List<ItemStack> stacks(String keyId, int amount) {
        CrateKey key = CratesAPI.getKeyManager().getKeyById(keyId);
        if (key == null) {
            return null;
        }
        if (key.isVirtual()) {
            // 仮想キーは持ち物に入らない。設定の書き間違いとして扱う
            return null;
        }
        List<ItemStack> stacks = new ArrayList<>();
        ItemStack sample = key.getItemStack();
        if (sample == null) {
            return null;
        }
        if (key.isItemStackable()) {
            ItemStack stack = sample.clone();
            stack.setAmount(Math.max(1, amount));
            stacks.add(stack);
        } else {
            for (int i = 0; i < Math.max(1, amount); i++) {
                ItemStack stack = sample.clone();
                stack.setAmount(1);
                stacks.add(stack);
            }
        }
        return stacks;
    }

    /** そのキーが存在するか（設定の確かめ用）。 */
    public boolean hasKey(String keyId) {
        return CratesAPI.getKeyManager().getKeyById(keyId) != null;
    }
}
