package id.lapindo.market;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

public final class MenuHolder implements InventoryHolder {
    public enum Type { SHOP, AH, MINE }

    public final Type type;
    public final int page;
    /** Isi per slot 0..44: ShopManager.Entry (SHOP) atau UUID listing (AH/MINE). */
    public final Object[] refs = new Object[45];
    private Inventory inventory;

    MenuHolder(Type type, int page) {
        this.type = type;
        this.page = page;
    }

    void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
