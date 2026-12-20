package id.lapindo.market;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class Menus {
    static final int PAGE_SIZE = 45;
    static final int SLOT_PREV = 45;
    static final int SLOT_MINE = 47;
    static final int SLOT_INFO = 49;
    static final int SLOT_CLAIM = 51;
    static final int SLOT_NEXT = 53;

    private final LapindoMarket plugin;

    Menus(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    private void bottomRow(Inventory inv, int page, int pages) {
        ItemStack pane = Util.icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = PAGE_SIZE; i < 54; i++) inv.setItem(i, pane);
        if (page > 0) inv.setItem(SLOT_PREV, Util.icon(Material.ARROW, "<yellow>« Sebelumnya"));
        if (page < pages - 1) inv.setItem(SLOT_NEXT, Util.icon(Material.ARROW, "<yellow>Berikutnya »"));
        inv.setItem(SLOT_INFO, Util.icon(Material.PAPER, "<white>Halaman " + (page + 1) + "/" + pages));
    }

    // ---------- SHOP ----------

    public void openShop(Player p, int page) {
        List<ShopManager.Entry> all = plugin.shop().entries();
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));

        MenuHolder h = new MenuHolder(MenuHolder.Type.SHOP, page);
        Inventory inv = Bukkit.createInventory(h, 54, Util.mm("<dark_green>Shop <gray>(" + (page + 1) + "/" + pages + ")"));
        h.setInventory(inv);

        for (int i = 0; i < PAGE_SIZE; i++) {
            int idx = page * PAGE_SIZE + i;
            if (idx >= all.size()) break;
            ShopManager.Entry e = all.get(idx);
            ItemStack it = new ItemStack(e.material());
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = new ArrayList<>();
            lore.add(Util.mm("<!italic><gray>Harga: <green>" + plugin.money(e.price()) + " <gray>/ item"));
            lore.add(Util.mm(""));
            lore.add(Util.mm("<!italic><yellow>Klik kiri: beli 1"));
            lore.add(Util.mm("<!italic><yellow>Klik kanan: beli 16"));
            lore.add(Util.mm("<!italic><yellow>Shift + klik kiri: beli 64"));
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
            h.refs[i] = e;
        }
        bottomRow(inv, page, pages);
        p.openInventory(inv);
    }

    // ---------- AUCTION HOUSE ----------

    public void openAuction(Player p, int page) {
        List<AuctionManager.Listing> all = plugin.auction().active();
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));

        MenuHolder h = new MenuHolder(MenuHolder.Type.AH, page);
        Inventory inv = Bukkit.createInventory(h, 54, Util.mm("<dark_purple>Auction House <gray>(" + (page + 1) + "/" + pages + ")"));
        h.setInventory(inv);

        for (int i = 0; i < PAGE_SIZE; i++) {
            int idx = page * PAGE_SIZE + i;
            if (idx >= all.size()) break;
            AuctionManager.Listing l = all.get(idx);
            inv.setItem(i, listingIcon(l, l.seller().equals(p.getUniqueId())));
            h.refs[i] = l.id();
        }
        bottomRow(inv, page, pages);
        inv.setItem(SLOT_MINE, Util.icon(Material.CHEST, "<aqua>Listing gue", "<gray>Lihat & batalin barang jualan lo"));
        inv.setItem(SLOT_CLAIM, claimIcon(p));
        p.openInventory(inv);
    }

    public void openMine(Player p) {
        List<AuctionManager.Listing> mine = plugin.auction().of(p.getUniqueId());

        MenuHolder h = new MenuHolder(MenuHolder.Type.MINE, 0);
        Inventory inv = Bukkit.createInventory(h, 54, Util.mm("<dark_aqua>Listing Gue"));
        h.setInventory(inv);

        for (int i = 0; i < PAGE_SIZE && i < mine.size(); i++) {
            AuctionManager.Listing l = mine.get(i);
            inv.setItem(i, listingIcon(l, true));
            h.refs[i] = l.id();
        }
        bottomRow(inv, 0, 1);
        inv.setItem(SLOT_MINE, Util.icon(Material.ARROW, "<yellow>Kembali ke Auction House"));
        inv.setItem(SLOT_CLAIM, claimIcon(p));
        p.openInventory(inv);
    }

    private ItemStack claimIcon(Player p) {
        int c = plugin.auction().claimCount(p.getUniqueId());
        return Util.icon(Material.ENDER_CHEST, "<green>Ambil item (" + c + ")",
                "<gray>Item kadaluarsa, dibatalkan,", "<gray>atau yang tidak muat di inventory.");
    }

    private ItemStack listingIcon(AuctionManager.Listing l, boolean mine) {
        ItemStack it = l.item().clone();
        ItemMeta meta = it.getItemMeta();
        List<Component> lore = new ArrayList<>();
        List<Component> existing = meta.lore();
        if (existing != null) lore.addAll(existing);

        lore.add(Util.mm(""));
        lore.add(Util.mm("<!italic><gray>Harga: <green>" + plugin.money(l.price())));
        lore.add(Util.mm("<!italic><gray>Penjual: <white>" + l.sellerName()));
        lore.add(Util.mm("<!italic><gray>Sisa waktu: <white>"
                + Util.duration(l.expiresAt() - System.currentTimeMillis())));
        lore.add(Util.mm(mine
                ? "<!italic><red>Klik untuk membatalkan"
                : "<!italic><yellow>Klik untuk membeli"));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }
}
