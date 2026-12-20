package id.lapindo.market;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ShopManager {
    public record Entry(Material material, double price) {}

    private final LapindoMarket plugin;
    private final List<Entry> entries = new ArrayList<>();

    ShopManager(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    public List<Entry> entries() {
        return entries;
    }

    public void load() {
        entries.clear();
        File f = new File(plugin.getDataFolder(), "shop.yml");
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection items = cfg.getConfigurationSection("items");
        if (items == null) return;

        for (String key : items.getKeys(false)) {
            Material m = Material.matchMaterial(key);
            if (m == null || m.isAir() || !m.isItem()) {
                plugin.getLogger().warning("shop.yml: item tidak dikenal '" + key + "', dilewati.");
                continue;
            }
            double price = items.getDouble(key + ".price", -1);
            if (price <= 0) {
                plugin.getLogger().warning("shop.yml: harga " + key + " tidak valid, dilewati.");
                continue;
            }
            double sellPrice = plugin.sell().unitPrice(new ItemStack(m));
            if (sellPrice >= price) {
                plugin.getLogger().warning("shop.yml: " + key + " harga beli (" + price
                        + ") <= harga jual (" + sellPrice + "). Pemain bisa nyetak duit! Naikkan harga beli.");
            }
            entries.add(new Entry(m, price));
        }
        plugin.getLogger().info("Shop: " + entries.size() + " item dimuat.");
    }

    public void buy(Player p, Entry e, int qty) {
        Economy eco = plugin.economy();
        if (eco == null) {
            plugin.msg(p, "<red>Plugin ekonomi belum aktif.");
            return;
        }
        qty = Math.max(1, Math.min(qty, e.material().getMaxStackSize()));
        double cost = Util.round2(e.price() * qty);

        if (!eco.has(p, cost)) {
            plugin.msg(p, "<red>Duit lo kurang. Butuh <white>" + plugin.money(cost) + "<red>.");
            return;
        }
        EconomyResponse r = eco.withdrawPlayer(p, cost);
        if (!r.transactionSuccess()) {
            plugin.msg(p, "<red>Pembayaran gagal.");
            return;
        }

        Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(e.material(), qty));
        int leftover = left.values().stream().mapToInt(ItemStack::getAmount).sum();
        int given = qty - leftover;
        if (leftover > 0) {
            double refund = Util.round2(e.price() * leftover);
            eco.depositPlayer(p, refund);
            cost = Util.round2(cost - refund);
            plugin.msg(p, "<yellow>Inventory penuh, " + leftover + " item tidak jadi dibeli (duit dikembalikan).");
        }
        if (given > 0) {
            plugin.msg(p, "<green>Beli <white>" + given + "x " + Util.pretty(e.material())
                    + "<green> seharga <white>" + plugin.money(cost) + "<green>.");
        }
    }
}
