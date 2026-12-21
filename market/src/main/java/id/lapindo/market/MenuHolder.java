package id.lapindo.market;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public final class MenuHolder implements InventoryHolder {
    public enum Type { SHOP_MENU, SHOP, SELL, AH, MINE }

    public final Type type;
    public final int page;
    /** Data tambahan menu, mis. kategori shop yang sedang dibuka. */
    public final Object data;
    /** Isi per slot 0..44: Category / Entry (shop) atau UUID listing (AH/MINE). */
    public final Object[] refs = new Object[45];
    private Inventory inventory;

    MenuHolder(Type type, int page, Object data) {
        this.type = type;
        this.page = page;
        this.data = data;
    }

    void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
