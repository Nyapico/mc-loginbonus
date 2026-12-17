package net.domcraft.loginbonus.listener;

import net.domcraft.loginbonus.BonusService;
import net.domcraft.loginbonus.Messages;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** まだ受け取っていない人に知らせる。 */
public final class JoinListener implements Listener {

    private final JavaPlugin plugin;
    private final BonusService service;
    private final Messages messages;
    private final long delayTicks;

    public JoinListener(JavaPlugin plugin, BonusService service, Messages messages, long delayTicks) {
        this.plugin = plugin;
        this.service = service;
        this.messages = messages;
        this.delayTicks = delayTicks;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!event.getPlayer().isOnline()) {
                return;
            }
            service.peek(event.getPlayer(), bonus -> {
                if (bonus == null || bonus.claimedOn(service.clock().today())) {
                    return;
                }
                messages.sendAvailable(event.getPlayer());
            });
        }, delayTicks);
    }
}
