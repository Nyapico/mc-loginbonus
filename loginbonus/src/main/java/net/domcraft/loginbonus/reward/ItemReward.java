package net.domcraft.loginbonus.reward;

import java.util.List;

/**
 * 素のアイテム。material は Bukkit の Material 名（例: DIAMOND）。
 * 実在するかは配るときに確かめる（設定を読む時点では Bukkit に触らない）。
 */
public record ItemReward(String material, int amount, String displayName, List<String> lore) implements Reward {

    @Override
    public String describe() {
        return (displayName == null || displayName.isBlank() ? material : displayName) + " x" + amount;
    }

    @Override
    public boolean needsInventorySpace() {
        return true;
    }
}
