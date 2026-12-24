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

    public record Category(String id, String name, Material icon, List<Entry> entries) {}

    private final LapindoMarket plugin;
    private final List<Category> categories = new ArrayList<>();

    ShopManager(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    public List<Category> categories() {
        return categories;
    }

    public void load() {
        categories.clear();
        File f = new File(plugin.getDataFolder(), "shop.yml");
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection cats = cfg.getConfigurationSection("categories");
        if (cats == null) return;

        double markup = plugin.getConfig().getDouble("shop.min-markup", 2.0);
        double mult = plugin.getConfig().getDouble("shop.price-multiplier", 1.0);
        int total = 0;
        List<String> raised = new ArrayList<>();

        for (String id : cats.getKeys(false)) {
            ConfigurationSection c = cats.getConfigurationSection(id);
            if (c == null) continue;
            Material icon = Material.matchMaterial(c.getString("icon", "CHEST"));
            if (icon == null || icon.isAir() || !icon.isItem()) icon = Material.CHEST;
            ConfigurationSection items = c.getConfigurationSection("items");
            if (items == null) continue;

            List<Entry> list = new ArrayList<>();
            for (String key : items.getKeys(false)) {
                Material m = Material.matchMaterial(key);
                if (m == null || m.isAir() || !m.isItem()) {
                    plugin.getLogger().warning("shop.yml: unknown item '" + key + "' in category " + id + ", skipped.");
                    continue;
                }
                double price = items.getDouble(key, -1);
                if (price <= 0) {
                    plugin.getLogger().warning("shop.yml: invalid price for " + key + ", skipped.");
                    continue;
                }
                price = Util.round2(price * mult);
                // Harga beli harus lebih mahal dari harga jual, kalau tidak pemain bisa nyetak duit.
                double min = Util.round2(plugin.sell().unitPrice(new ItemStack(m)) * markup);
                if (price < min) {
                    raised.add(key);
                    price = min;
                }
                list.add(new Entry(m, price));
            }
            if (!list.isEmpty()) {
                categories.add(new Category(id, c.getString("name", id), icon, list));
                total += list.size();
            }
        }
        plugin.getLogger().info("Shop: " + total + " items in " + categories.size() + " categories loaded.");
        if (!raised.isEmpty()) {
            plugin.getLogger().warning("Shop: prices of " + raised.size() + " items were raised automatically because they were below "
                    + markup + "x the sell price: " + String.join(", ", raised.subList(0, Math.min(raised.size(), 15)))
                    + (raised.size() > 15 ? ", ..." : ""));
        }
    }

    public void buy(Player p, Entry e, int qty) {
        Economy eco = plugin.economy();
        if (eco == null) {
            plugin.msg(p, "<red>Economy plugin is not enabled yet.");
            return;
        }
        qty = Math.max(1, Math.min(qty, e.material().getMaxStackSize()));
        double cost = Util.round2(e.price() * qty);

        if (!eco.has(p, cost)) {
            plugin.msg(p, "<red>You do not have enough money. You need <white>" + plugin.money(cost) + "<red>.");
            return;
        }
        EconomyResponse r = eco.withdrawPlayer(p, cost);
        if (!r.transactionSuccess()) {
            plugin.msg(p, "<red>Payment failed.");
            return;
        }

        Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(e.material(), qty));
        int leftover = left.values().stream().mapToInt(ItemStack::getAmount).sum();
        int given = qty - leftover;
        if (leftover > 0) {
            double refund = Util.round2(e.price() * leftover);
            eco.depositPlayer(p, refund);
            cost = Util.round2(cost - refund);
            plugin.msg(p, "<yellow>Inventory full, " + leftover + " item(s) were not bought (money refunded).");
        }
        if (given > 0) {
            plugin.msg(p, "<green>Bought <white>" + given + "x " + Util.pretty(e.material())
                    + "<green> for <white>" + plugin.money(cost) + "<green>.");
        }
    }
}
