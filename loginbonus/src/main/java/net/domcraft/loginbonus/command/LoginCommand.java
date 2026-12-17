package net.domcraft.loginbonus.command;

import net.domcraft.loginbonus.BonusService;
import net.domcraft.loginbonus.LoginBonusPlugin;
import net.domcraft.loginbonus.model.PlayerBonus;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /login とその小コマンド。 */
public final class LoginCommand implements CommandExecutor, TabCompleter {

    private final LoginBonusPlugin plugin;
    private final BonusService service;

    public LoginCommand(LoginBonusPlugin plugin, BonusService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                if (!sender.hasPermission("loginbonus.admin")) {
                    sender.sendMessage(Component.text("権限がありません", NamedTextColor.RED));
                    return true;
                }
                plugin.reloadSettings();
                sender.sendMessage(Component.text("loginbonus の設定を読み直しました", NamedTextColor.GREEN));
                return true;
            }
            case "reset" -> {
                if (!sender.hasPermission("loginbonus.admin")) {
                    sender.sendMessage(Component.text("権限がありません", NamedTextColor.RED));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(Component.text("使い方: /" + label + " reset <MCID>", NamedTextColor.RED));
                    return true;
                }
                reset(sender, args[1]);
                return true;
            }
            case "status" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("プレイヤーだけが使えます", NamedTextColor.RED));
                    return true;
                }
                service.peek(player, bonus -> sendStatus(player, bonus));
                return true;
            }
            case "" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("プレイヤーだけが使えます", NamedTextColor.RED));
                    return true;
                }
                if (!player.hasPermission("loginbonus.use")) {
                    sender.sendMessage(Component.text("権限がありません", NamedTextColor.RED));
                    return true;
                }
                service.claim(player, result -> plugin.messages().send(player, result));
                return true;
            }
            default -> {
                sender.sendMessage(Component.text("使い方: /" + label + " [status]", NamedTextColor.RED));
                return true;
            }
        }
    }

    private void sendStatus(Player player, PlayerBonus bonus) {
        if (bonus == null) {
            player.sendMessage(Component.text("いま記録を読めません。少しあとでもう一度どうぞ", NamedTextColor.RED));
            return;
        }
        boolean claimed = bonus.claimedOn(service.clock().today());
        player.sendMessage(Component.text("連続 " + bonus.streak() + " 日 / 累計 " + bonus.totalDays() + " 日",
                NamedTextColor.AQUA));
        player.sendMessage(claimed
                ? Component.text("今日のぶんは受け取り済みです", NamedTextColor.GRAY)
                : Component.text("今日のぶんはまだです（/login で受け取れます）", NamedTextColor.GREEN));
    }

    private void reset(CommandSender sender, String name) {
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(name);
        if (target == null) {
            sender.sendMessage(Component.text(name + " が見つかりません（一度もこの鯖に入っていない可能性があります）",
                    NamedTextColor.RED));
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                service.storage().reset(target.getUniqueId());
                sender.sendMessage(Component.text(name + " の記録を消しました", NamedTextColor.GREEN));
            } catch (Exception e) {
                sender.sendMessage(Component.text("消せませんでした: " + e.getMessage(), NamedTextColor.RED));
            }
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.add("status");
            if (sender.hasPermission("loginbonus.admin")) {
                options.add("reload");
                options.add("reset");
            }
            options.removeIf(option -> !option.startsWith(args[0].toLowerCase(Locale.ROOT)));
        }
        return options;
    }
}
