package id.lapindo.market;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.block.Container;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.util.EnumMap;
import java.util.Map;

public final class SellManager {
    private final LapindoMarket plugin;
    private final Map<Material, Double> prices = new EnumMap<>(Material.class);

    SellManager(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    /** Muat harga tiap item dari prices.yml. */
    public void load() {
        prices.clear();
        File f = new File(plugin.getDataFolder(), "prices.yml");
        ConfigurationSection s = YamlConfiguration.loadConfiguration(f).getConfigurationSection("prices");
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            Material m = Material.matchMaterial(key);
            if (m != null) prices.put(m, s.getDouble(key));
        }
        plugin.getLogger().info("Sell: " + prices.size() + " item prices loaded from prices.yml.");
    }

    /** Ubah harga satu item dan simpan ke prices.yml. */
    public boolean setPrice(Material m, double price) {
        File f = new File(plugin.getDataFolder(), "prices.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        y.set("prices." + m.name(), price);
        try {
            y.save(f);
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Failed to save prices.yml: " + e.getMessage());
            return false;
        }
        prices.put(m, price);
        return true;
    }

    /** Harga jual 1 item (0 = tidak bisa dijual). Semua item punya harga default. */
    public double unitPrice(ItemStack item) {
        if (item == null) return 0;
        Material m = item.getType();
        if (m.isAir() || !m.isItem()) return 0;
        if (isKitItem(item)) return 0;

        FileConfiguration c = plugin.getConfig();
        if (c.getStringList("sell.blacklist").contains(m.name())) return 0;

        double price = prices.getOrDefault(m, c.getDouble("sell.default-price", 2.0));
        if (price <= 0) return 0;

        if (c.getBoolean("sell.scale-by-durability", true)) {
            ItemMeta meta = item.getItemMeta();
            int max = m.getMaxDurability();
            if (meta instanceof Damageable d && max > 0) {
                price *= Math.max(0.05, 1.0 - (double) d.getDamage() / max);
            }
        }
        return price;
    }

    /** True if the item came from a KitPindo kit (kit items cannot be sold). */
    public boolean isKitItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer()
                .has(new NamespacedKey("kitpindo", "kit_item"), PersistentDataType.BYTE);
    }

    /** True kalau item berisi barang lain (shulker/chest isi, bundle isi) - jangan dihapus lewat /sell. */
    public boolean holdsContents(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof BlockStateMeta b && b.hasBlockState()
                && b.getBlockState() instanceof Container c && !c.getInventory().isEmpty()) {
            return true;
        }
        return meta instanceof BundleMeta bm && bm.hasItems();
    }

    /** Nilai total satu stack. 0 kalau tidak bisa dijual. */
    public double stackValue(ItemStack item) {
        if (item == null || item.getType().isAir()) return 0;
        if (holdsContents(item)) return 0;
        return Util.round2(unitPrice(item) * item.getAmount());
    }
}
