package id.lapindo.market;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class AhCommand implements TabExecutor {
    private final LapindoMarket plugin;

    AhCommand(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Command ini hanya untuk pemain.");
            return true;
        }
        if (plugin.economy() == null) {
            plugin.msg(p, "<red>Plugin ekonomi belum aktif.");
            return true;
        }

        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "" -> plugin.menus().openAuction(p, 0);
            case "mine" -> plugin.menus().openMine(p);
            case "claim" -> {
                if (plugin.auction().claimCount(p.getUniqueId()) == 0) {
                    plugin.msg(p, "<gray>Tidak ada item untuk diambil.");
                    break;
                }
                int got = plugin.auction().claimAll(p);
                int left = plugin.auction().claimCount(p.getUniqueId());
                plugin.msg(p, "<green>Mengambil <white>" + got + "<green> item."
                        + (left > 0 ? " <yellow>" + left + " item masih tersisa (inventory penuh)." : ""));
            }
            case "sell" -> {
                if (args.length < 2) {
                    plugin.msg(p, "<gray>Pakai: <white>/ah sell <harga>");
                    break;
                }
                double price;
                try {
                    price = Double.parseDouble(args[1]);
                } catch (NumberFormatException ex) {
                    plugin.msg(p, "<red>Harga harus angka.");
                    break;
                }
                price = Util.round2(price);
                ItemStack hand = p.getInventory().getItemInMainHand().clone();
                String err = plugin.auction().create(p, hand, price);
                if (err != null) {
                    plugin.msg(p, "<red>" + err);
                } else {
                    plugin.msg(p, "<green>Listing dibuat: <white>" + hand.getAmount() + "x "
                            + Util.pretty(hand.getType()) + "<green> seharga <white>" + plugin.money(price) + "<green>.");
                }
            }
            default -> plugin.msg(p, "<gray>Pakai: <white>/ah<gray>, <white>/ah sell <harga><gray>, <white>/ah mine<gray>, <white>/ah claim");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("sell", "mine", "claim").stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        return List.of();
    }
}
