package id.bedwars;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** /gacha: roda yang berputar. Bayar Chip, dapat item custom. */
class Gacha implements Listener {

    enum Prize {BUSUR, SHIELD, UNDO}

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final int[] RING = {12, 13, 14, 23, 32, 31, 30, 21};
    private static final Prize[] RING_PRIZE = {Prize.BUSUR, Prize.SHIELD, Prize.BUSUR, Prize.UNDO, Prize.BUSUR, Prize.SHIELD, Prize.BUSUR, Prize.SHIELD};
    private static final int BUTTON = 22, SALDO = 4, INFO = 40, CLOSE = 44, SIZE = 45;

    private static class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final BedWars plugin;
    private final Chip chip;
    private final Items items;
    private final Set<UUID> spinning = new HashSet<>();
    private final Map<UUID, Prize> pending = new HashMap<>();

    Gacha(BedWars plugin, Chip chip, Items items) {
        this.plugin = plugin;
        this.chip = chip;
        this.items = items;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    void disable() {
        for (Map.Entry<UUID, Prize> en : new HashMap<>(pending).entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) give(p, en.getValue());
        }
        pending.clear();
    }

    // ---------- Config ----------

    private int price() {
        return plugin.getConfig().getInt("gacha.harga", 50);
    }

    private int pityLimit() {
        return plugin.getConfig().getInt("gacha.pity", 30);
    }

    private int weight(Prize pr) {
        return switch (pr) {
            case BUSUR -> plugin.getConfig().getInt("gacha.peluang.busur", 60);
            case SHIELD -> plugin.getConfig().getInt("gacha.peluang.shield", 30);
            case UNDO -> plugin.getConfig().getInt("gacha.peluang.undo", 10);
        };
    }

    private int totalWeight() {
        int t = 0;
        for (Prize pr : Prize.values()) t += Math.max(0, weight(pr));
        return Math.max(1, t);
    }

    private Prize roll() {
        int r = ThreadLocalRandom.current().nextInt(totalWeight());
        for (Prize pr : Prize.values()) {
            r -= Math.max(0, weight(pr));
            if (r < 0) return pr;
        }
        return Prize.BUSUR;
    }

    // ---------- Menu ----------

    private static Component text(String legacy) {
        return LEGACY.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }

    private ItemStack icon(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(text(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(text(s));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    private String name(Prize pr) {
        return switch (pr) {
            case BUSUR -> "&c&lBusur TNT";
            case SHIELD -> "&9&lShield Redo";
            case UNDO -> "&d&lPedang Undo";
        };
    }

    private ItemStack prizeIcon(Prize pr, boolean lit) {
        ItemStack it = switch (pr) {
            case BUSUR -> items.busur();
            case SHIELD -> items.shield();
            case UNDO -> items.pedangBaru();
        };
        ItemMeta m = it.getItemMeta();
        m.displayName(text((lit ? "&a&l▶ " : "") + name(pr)));
        m.lore(List.of(text("&7Peluang: &e" + weight(pr) * 100 / totalWeight() + "%")));
        m.setEnchantmentGlintOverride(lit ? Boolean.TRUE : null);
        it.setItemMeta(m);
        return it;
    }

    private void fill(Inventory inv, int lit) {
        ItemStack pane = icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < SIZE; i++) inv.setItem(i, pane);
        for (int i = 0; i < RING.length; i++) inv.setItem(RING[i], prizeIcon(RING_PRIZE[i], i == lit));
        inv.setItem(CLOSE, icon(Material.BARRIER, "&cTutup"));
    }

    private void refresh(Inventory inv, Player p, boolean busy) {
        UUID id = p.getUniqueId();
        inv.setItem(SALDO, icon(Material.GOLD_NUGGET, "&6&lChip kamu: &e" + chip.get(id),
                "&7Tarikan tanpa Undo: &f" + chip.pity(id) + "&7/&f" + pityLimit(),
                "&7Tukar kepala: &e/tukarkepala"));
        inv.setItem(BUTTON, busy ? icon(Material.CLOCK, "&e&lMemutar...")
                : icon(Material.NETHER_STAR, "&a&lTARIK", "&7Harga: &e" + price() + " Chip", "&7(" + price() / Math.max(1, plugin.getConfig().getInt("kepala-chip", 10)) + " kepala)"));
        inv.setItem(INFO, icon(Material.BOOK, "&b&lInfo Peluang",
                "&cBusur TNT: &f" + weight(Prize.BUSUR) * 100 / totalWeight() + "%",
                "&9Shield Redo: &f" + weight(Prize.SHIELD) * 100 / totalWeight() + "%",
                "&dPedang Undo: &f" + weight(Prize.UNDO) * 100 / totalWeight() + "%",
                "",
                "&7Pity: &f" + pityLimit() + " &7tarikan tanpa Undo,",
                "&7tarikan berikutnya &ddijamin Undo&7."));
    }

    void open(Player p) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, SIZE, text("&5&lGacha Lapindo"));
        holder.inventory = inv;
        fill(inv, -1);
        refresh(inv, p, spinning.contains(p.getUniqueId()));
        p.openInventory(inv);
    }

    // ---------- Event ----------

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (e.getSlot() == CLOSE) p.closeInventory();
        else if (e.getSlot() == BUTTON) pull(p);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Prize pr = pending.remove(e.getPlayer().getUniqueId());
        spinning.remove(e.getPlayer().getUniqueId());
        if (pr != null) give(e.getPlayer(), pr);
    }

    // ---------- Tarik ----------

    private void pull(Player p) {
        UUID id = p.getUniqueId();
        if (spinning.contains(id)) return;
        if (plugin.isBusy(id)) {
            p.sendMessage("§cGacha tidak bisa dipakai saat main mini games.");
            return;
        }
        int price = price();
        if (chip.get(id) < price) {
            p.sendMessage("§cChip kurang. Butuh " + price + " Chip, kamu punya " + chip.get(id) + ".");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        chip.take(id, price);
        int pity = chip.pity(id);
        Prize prize = pity + 1 >= pityLimit() ? Prize.UNDO : roll();
        chip.setPity(id, prize == Prize.UNDO ? 0 : pity + 1);

        List<Integer> options = new ArrayList<>();
        for (int i = 0; i < RING_PRIZE.length; i++) if (RING_PRIZE[i] == prize) options.add(i);
        int target = options.get(ThreadLocalRandom.current().nextInt(options.size()));
        int total = 24 + target;

        spinning.add(id);
        pending.put(id, prize);
        Inventory top = p.getOpenInventory().getTopInventory();
        if (top.getHolder() instanceof Holder) refresh(top, p, true);
        step(p, 0, total, prize);
    }

    private void step(Player p, int i, int total, Prize prize) {
        UUID id = p.getUniqueId();
        if (!pending.containsKey(id)) return; // sudah dikirim (pemain keluar)
        Inventory top = p.getOpenInventory().getTopInventory();
        if (top.getHolder() instanceof Holder) {
            fill(top, i % RING.length);
            refresh(top, p, true);
        }
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 0.8f + (i % 8) * 0.08f);
        if (i >= total) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> finish(p, prize), 10L);
            return;
        }
        long delay = 1 + (long) (i * i) / 120;
        Bukkit.getScheduler().runTaskLater(plugin, () -> step(p, i + 1, total, prize), delay);
    }

    private void finish(Player p, Prize prize) {
        UUID id = p.getUniqueId();
        if (pending.remove(id) == null) return;
        spinning.remove(id);
        give(p, prize);
        Inventory top = p.getOpenInventory().getTopInventory();
        if (top.getHolder() instanceof Holder) refresh(top, p, false);
        p.sendMessage("§aKamu dapat: " + name(prize).replace('&', '§') + "§a!");
        if (prize == Prize.UNDO) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            p.getWorld().spawnParticle(Particle.FIREWORK, p.getLocation().add(0, 1, 0), 60, 0.6, 0.8, 0.6, 0.1);
            Bukkit.broadcastMessage("§d§l" + p.getName() + " §dmendapat §l Pedang Undo §ddari Gacha!");
        } else {
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        }
    }

    private void give(Player p, Prize prize) {
        ItemStack item = switch (prize) {
            case BUSUR -> items.busur();
            case SHIELD -> items.shield();
            case UNDO -> items.pedangBaru();
        };
        for (ItemStack left : p.getInventory().addItem(item).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }
}
