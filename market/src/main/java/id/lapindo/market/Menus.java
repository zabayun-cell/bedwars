package id.lapindo.market;

import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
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
    static final int SLOT_SELL = 53;

    private static final int[] CATEGORY_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};

    private final LapindoMarket plugin;

    Menus(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    private void bottomRow(Inventory inv, int page, int pages) {
        ItemStack pane = Util.icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = PAGE_SIZE; i < 54; i++) inv.setItem(i, pane);
        if (page > 0) inv.setItem(SLOT_PREV, Util.icon(Material.ARROW, "<yellow>« Previous"));
        if (page < pages - 1) inv.setItem(SLOT_NEXT, Util.icon(Material.ARROW, "<yellow>Next »"));
        inv.setItem(SLOT_INFO, Util.icon(Material.PAPER, "<white>Page " + (page + 1) + "/" + pages));
    }

    // ---------- SELL (taruh item, lalu jual) ----------

    public void openSell(Player p) {
        MenuHolder h = new MenuHolder(MenuHolder.Type.SELL, 0, null);
        Inventory inv = Bukkit.createInventory(h, 54, Util.mm("<dark_red>Sell Items"));
        h.setInventory(inv);

        ItemStack pane = Util.icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = PAGE_SIZE; i < 54; i++) inv.setItem(i, pane);
        inv.setItem(SLOT_PREV, Util.icon(Material.BARRIER, "<red>Close", "<gray>Unsold items are returned to you."));
        refreshSell(inv);
        p.openInventory(inv);
    }

    /** Hitung ulang total di menu jual. */
    public void refreshSell(Inventory inv) {
        double total = 0;
        int items = 0;
        int bad = 0;
        for (int i = 0; i < PAGE_SIZE; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir()) continue;
            double v = plugin.sell().stackValue(it);
            if (v > 0) {
                total += v;
                items += it.getAmount();
            } else {
                bad++;
            }
        }
        total = Util.round2(total);
        inv.setItem(SLOT_INFO, Util.icon(Material.PAPER, "<white>Total: <green>" + plugin.money(total),
                "<gray>" + items + " sellable item(s)",
                bad > 0 ? "<red>" + bad + " stack(s) cannot be sold (returned)" : "<gray>Put items in the top slots"));
        inv.setItem(SLOT_SELL, Util.icon(Material.EMERALD, "<green>SELL NOW",
                "<gray>You get: <green>" + plugin.money(total)));
    }

    /** Jual semua item sellable di menu jual. */
    public void sellContents(Player p, Inventory inv) {
        Economy eco = plugin.economy();
        if (eco == null) {
            plugin.msg(p, "<red>Economy plugin is not enabled yet.");
            return;
        }
        double total = 0;
        int count = 0;
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < PAGE_SIZE; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir()) continue;
            double v = plugin.sell().stackValue(it);
            if (v <= 0) continue;
            total += v;
            count += it.getAmount();
            slots.add(i);
        }
        total = Util.round2(total);
        if (slots.isEmpty() || total <= 0) {
            plugin.msg(p, "<red>You have no sellable items.");
            return;
        }
        EconomyResponse r = eco.depositPlayer(p, total);
        if (!r.transactionSuccess()) {
            plugin.msg(p, "<red>Failed to deposit money; the items were not sold.");
            return;
        }
        for (int i : slots) inv.setItem(i, null);
        refreshSell(inv);
        plugin.msg(p, "<green>Sold <white>" + count + "<green> items for <white>" + plugin.money(total) + "<green>.");
    }

    /** Kembalikan item yang tersisa di menu jual ke pemain. */
    public void returnSellItems(Player p, Inventory inv) {
        for (int i = 0; i < PAGE_SIZE; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir()) continue;
            inv.setItem(i, null);
            for (ItemStack left : p.getInventory().addItem(it).values()) {
                p.getWorld().dropItem(p.getLocation(), left);
            }
        }
    }

    // ---------- SHOP ----------

    public void openShopMenu(Player p) {
        List<ShopManager.Category> cats = plugin.shop().categories();
        MenuHolder h = new MenuHolder(MenuHolder.Type.SHOP_MENU, 0, null);
        Inventory inv = Bukkit.createInventory(h, 36, Util.mm("<dark_green>Shop - Choose a Category"));
        h.setInventory(inv);

        ItemStack pane = Util.icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) inv.setItem(i, pane);

        for (int i = 0; i < cats.size() && i < CATEGORY_SLOTS.length; i++) {
            ShopManager.Category c = cats.get(i);
            int slot = CATEGORY_SLOTS[i];
            inv.setItem(slot, Util.icon(c.icon(), "<green>" + c.name(), "<gray>" + c.entries().size() + " items",
                    "<yellow>Click to open"));
            h.refs[slot] = c;
        }
        p.openInventory(inv);
    }

    public void openShop(Player p, ShopManager.Category cat, int page) {
        List<ShopManager.Entry> all = cat.entries();
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));

        MenuHolder h = new MenuHolder(MenuHolder.Type.SHOP, page, cat);
        Inventory inv = Bukkit.createInventory(h, 54,
                Util.mm("<dark_green>" + cat.name() + " <gray>(" + (page + 1) + "/" + pages + ")"));
        h.setInventory(inv);

        for (int i = 0; i < PAGE_SIZE; i++) {
            int idx = page * PAGE_SIZE + i;
            if (idx >= all.size()) break;
            ShopManager.Entry e = all.get(idx);
            ItemStack it = new ItemStack(e.material());
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = new ArrayList<>();
            lore.add(Util.mm("<!italic><gray>Price: <green>" + plugin.money(e.price()) + " <gray>/ item"));
            lore.add(Util.mm(""));
            lore.add(Util.mm("<!italic><yellow>Left click: buy 1"));
            lore.add(Util.mm("<!italic><yellow>Right click: buy 16"));
            lore.add(Util.mm("<!italic><yellow>Shift + left click: buy 64"));
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
            h.refs[i] = e;
        }
        bottomRow(inv, page, pages);
        inv.setItem(SLOT_MINE, Util.icon(Material.ARROW, "<yellow>Back to categories"));
        p.openInventory(inv);
    }

    // ---------- AUCTION HOUSE ----------

    public void openAuction(Player p, int page) {
        List<AuctionManager.Listing> all = plugin.auction().active();
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));

        MenuHolder h = new MenuHolder(MenuHolder.Type.AH, page, null);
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
        inv.setItem(SLOT_MINE, Util.icon(Material.CHEST, "<aqua>My Listings", "<gray>View and cancel your listings"));
        inv.setItem(SLOT_CLAIM, claimIcon(p));
        p.openInventory(inv);
    }

    public void openMine(Player p) {
        List<AuctionManager.Listing> mine = plugin.auction().of(p.getUniqueId());

        MenuHolder h = new MenuHolder(MenuHolder.Type.MINE, 0, null);
        Inventory inv = Bukkit.createInventory(h, 54, Util.mm("<dark_aqua>My Listings"));
        h.setInventory(inv);

        for (int i = 0; i < PAGE_SIZE && i < mine.size(); i++) {
            AuctionManager.Listing l = mine.get(i);
            inv.setItem(i, listingIcon(l, true));
            h.refs[i] = l.id();
        }
        bottomRow(inv, 0, 1);
        inv.setItem(SLOT_MINE, Util.icon(Material.ARROW, "<yellow>Back to Auction House"));
        inv.setItem(SLOT_CLAIM, claimIcon(p));
        p.openInventory(inv);
    }

    private ItemStack claimIcon(Player p) {
        int c = plugin.auction().claimCount(p.getUniqueId());
        return Util.icon(Material.ENDER_CHEST, "<green>Claim items (" + c + ")",
                "<gray>Expired or cancelled items,", "<gray>or items that did not fit in your inventory.");
    }

    private ItemStack listingIcon(AuctionManager.Listing l, boolean mine) {
        ItemStack it = l.item().clone();
        ItemMeta meta = it.getItemMeta();
        List<Component> lore = new ArrayList<>();
        List<Component> existing = meta.lore();
        if (existing != null) lore.addAll(existing);

        lore.add(Util.mm(""));
        lore.add(Util.mm("<!italic><gray>Price: <green>" + plugin.money(l.price())));
        lore.add(Util.mm("<!italic><gray>Seller: <white>" + l.sellerName()));
        lore.add(Util.mm("<!italic><gray>Time left: <white>"
                + Util.duration(l.expiresAt() - System.currentTimeMillis())));
        lore.add(Util.mm(mine
                ? "<!italic><red>Click to cancel"
                : "<!italic><yellow>Click to buy"));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }
}
