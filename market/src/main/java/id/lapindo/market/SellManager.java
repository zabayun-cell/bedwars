package id.lapindo.market;

import org.bukkit.Material;
import org.bukkit.block.Container;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

public final class SellManager {
    private final LapindoMarket plugin;

    SellManager(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    /** Harga jual 1 item (0 = tidak bisa dijual). Semua item punya harga default. */
    public double unitPrice(ItemStack item) {
        if (item == null) return 0;
        Material m = item.getType();
        if (m.isAir() || !m.isItem()) return 0;

        FileConfiguration c = plugin.getConfig();
        if (c.getStringList("sell.blacklist").contains(m.name())) return 0;

        double price = c.getDouble("sell.prices." + m.name(), c.getDouble("sell.default-price", 0.5));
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
