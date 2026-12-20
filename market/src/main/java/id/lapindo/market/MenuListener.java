package id.lapindo.market;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.UUID;

public final class MenuListener implements Listener {
    private final LapindoMarket plugin;

    MenuListener(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof MenuHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof MenuHolder h)) return;
        e.setCancelled(true); // semua klik di menu dibatalkan, termasuk shift-click dari inventory bawah
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;

        int slot = e.getSlot();

        // navigasi
        if (slot == Menus.SLOT_PREV && h.type != MenuHolder.Type.MINE) {
            reopen(p, h, h.page - 1);
            return;
        }
        if (slot == Menus.SLOT_NEXT && h.type != MenuHolder.Type.MINE) {
            reopen(p, h, h.page + 1);
            return;
        }
        if (h.type != MenuHolder.Type.SHOP) {
            if (slot == Menus.SLOT_MINE) {
                later(() -> {
                    if (h.type == MenuHolder.Type.AH) plugin.menus().openMine(p);
                    else plugin.menus().openAuction(p, 0);
                });
                return;
            }
            if (slot == Menus.SLOT_CLAIM) {
                claim(p);
                later(() -> reopen(p, h, h.page));
                return;
            }
        }

        if (slot < 0 || slot >= Menus.PAGE_SIZE) return;
        Object ref = h.refs[slot];
        if (ref == null) return;

        switch (h.type) {
            case SHOP -> {
                int qty = switch (e.getClick()) {
                    case LEFT -> 1;
                    case RIGHT -> 16;
                    case SHIFT_LEFT -> 64;
                    default -> 0;
                };
                if (qty > 0 && ref instanceof ShopManager.Entry entry) {
                    plugin.shop().buy(p, entry, qty);
                }
            }
            case AH, MINE -> {
                if (!(ref instanceof UUID id)) return;
                AuctionManager.Listing l = plugin.auction().active().stream()
                        .filter(x -> x.id().equals(id)).findFirst().orElse(null);
                boolean mine = l != null && l.seller().equals(p.getUniqueId());

                String err;
                if (h.type == MenuHolder.Type.MINE || mine) {
                    err = plugin.auction().cancel(p, id);
                    if (err == null) plugin.msg(p, "<green>Listing dibatalkan, item dikembalikan.");
                } else {
                    err = plugin.auction().buy(p, id);
                    if (err == null && l != null) {
                        plugin.msg(p, "<green>Berhasil beli <white>" + l.item().getAmount() + "x "
                                + Util.pretty(l.item().getType()) + "<green> seharga <white>"
                                + plugin.money(l.price()) + "<green>.");
                    }
                }
                if (err != null) plugin.msg(p, "<red>" + err);
                later(() -> reopen(p, h, h.page));
            }
        }
    }

    private void claim(Player p) {
        int before = plugin.auction().claimCount(p.getUniqueId());
        if (before == 0) {
            plugin.msg(p, "<gray>Tidak ada item untuk diambil.");
            return;
        }
        int got = plugin.auction().claimAll(p);
        int left = plugin.auction().claimCount(p.getUniqueId());
        plugin.msg(p, "<green>Mengambil <white>" + got + "<green> item."
                + (left > 0 ? " <yellow>" + left + " item masih tersisa (inventory penuh)." : ""));
    }

    private void reopen(Player p, MenuHolder h, int page) {
        switch (h.type) {
            case SHOP -> plugin.menus().openShop(p, page);
            case AH -> plugin.menus().openAuction(p, page);
            case MINE -> plugin.menus().openMine(p);
        }
    }

    private void later(Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            int c = plugin.auction().claimCount(p.getUniqueId());
            if (c > 0) {
                plugin.msg(p, "<yellow>Lo punya <white>" + c + "<yellow> item menunggu. Ambil pakai <white>/ah claim<yellow>.");
            }
        }, 40L);
    }
}
