package id.lapindo.market;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

public final class ShopCommand implements TabExecutor {
    private final LapindoMarket plugin;

    ShopCommand(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("lapindomarket.admin")) {
                plugin.msg(sender, "<red>You do not have permission.");
                return true;
            }
            plugin.reloadAll();
            plugin.msg(sender, "<green>Config and shop.yml reloaded.");
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("This command is for players only.");
            return true;
        }
        if (plugin.economy() == null) {
            plugin.msg(p, "<red>Economy plugin is not enabled yet.");
            return true;
        }
        if (plugin.shop().categories().isEmpty()) {
            plugin.msg(p, "<red>The shop is empty.");
            return true;
        }
        plugin.menus().openShopMenu(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1 && sender.hasPermission("lapindomarket.admin")) {
            return List.of("reload").stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        return List.of();
    }
}
