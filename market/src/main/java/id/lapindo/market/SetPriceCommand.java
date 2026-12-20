package id.lapindo.market;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SetPriceCommand implements TabExecutor {
    private final LapindoMarket plugin;

    SetPriceCommand(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        Material m;
        String priceArg;
        if (args.length == 1 && sender instanceof Player p) {
            m = p.getInventory().getItemInMainHand().getType();
            priceArg = args[0];
        } else if (args.length == 2) {
            m = Material.matchMaterial(args[0]);
            priceArg = args[1];
        } else {
            plugin.msg(sender, "<gray>Pakai: <white>/setprice <harga><gray> (item di tangan) atau <white>/setprice <ITEM> <harga>");
            return true;
        }
        if (m == null || m.isAir() || !m.isItem()) {
            plugin.msg(sender, "<red>Item tidak valid.");
            return true;
        }
        double price;
        try {
            price = Double.parseDouble(priceArg);
        } catch (NumberFormatException e) {
            plugin.msg(sender, "<red>Harga harus angka.");
            return true;
        }
        if (!Double.isFinite(price) || price < 0) {
            plugin.msg(sender, "<red>Harga harus 0 atau lebih (0 = tidak bisa dijual).");
            return true;
        }
        price = Util.round2(price);
        if (plugin.sell().setPrice(m, price)) {
            plugin.msg(sender, "<green>Harga jual <white>" + Util.pretty(m) + "<green> sekarang <white>"
                    + plugin.money(price) + "<green>.");
        } else {
            plugin.msg(sender, "<red>Gagal menyimpan prices.yml.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String pre = args[0].toUpperCase(Locale.ROOT);
            for (Material m : Material.values()) {
                if (m.name().startsWith("LEGACY_") || m.isAir() || !m.isItem()) continue;
                if (m.name().startsWith(pre)) out.add(m.name());
                if (out.size() >= 30) break;
            }
        }
        return out;
    }
}
