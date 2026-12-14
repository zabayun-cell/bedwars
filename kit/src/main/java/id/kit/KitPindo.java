package id.kit;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class KitPindo extends JavaPlugin implements Listener {

    private static final long COOLDOWN = 5L * 24 * 60 * 60 * 1000; // 5 hari

    enum Kit {
        MEMBER("member", "Member", ChatColor.GREEN, Material.IRON_CHESTPLATE, null, 10),
        PINDOPLUS("pindoplus", "Pindo+", ChatColor.AQUA, Material.DIAMOND_CHESTPLATE, "kit.pindoplus", 12),
        PINDOPLUSPLUS("pindoplusplus", "Pindo++", ChatColor.GOLD, Material.NETHERITE_CHESTPLATE, "kit.pindoplusplus", 14),
        STREAMER("streamer", "Streamer", ChatColor.LIGHT_PURPLE, Material.SPYGLASS, "kit.streamer", 16);

        final String id, title;
        final ChatColor color;
        final Material icon;
        final String permission;
        final int slot;

        Kit(String id, String title, ChatColor color, Material icon, String permission, int slot) {
            this.id = id;
            this.title = title;
            this.color = color;
            this.icon = icon;
            this.permission = permission;
            this.slot = slot;
        }

        static Kit byId(String id) {
            for (Kit kit : values()) {
                if (kit.id.equalsIgnoreCase(id)) return kit;
            }
            return null;
        }
    }

    private static class Holder implements InventoryHolder {
        final Kit editing; // null = menu utama
        Inventory inventory;

        Holder(Kit editing) {
            this.editing = editing;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private File file;
    private YamlConfiguration data;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        file = new File(getDataFolder(), "kits.yml");
        data = YamlConfiguration.loadConfiguration(file);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        // simpan peti yang masih dibuka admin
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Holder) p.closeInventory();
        }
    }

    // ---------- Command ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Command ini cuma buat player.");
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (sub.isEmpty()) {
            openMenu(p);
            return true;
        }
        if (!p.hasPermission("kit.admin")) {
            p.sendMessage(ChatColor.RED + "Ketik /kit aja.");
            return true;
        }
        Kit kit = args.length > 1 ? Kit.byId(args[1]) : null;
        if (kit == null || !(sub.equals("isi") || sub.equals("tes"))) {
            p.sendMessage(ChatColor.YELLOW + "/kit isi <member|pindoplus|pindoplusplus|streamer> atau /kit tes <nama>");
        } else if (sub.equals("isi")) {
            edit(p, kit);
        } else if (give(p, kit)) {
            p.sendMessage(ChatColor.GREEN + "Tes kit " + kit.title + ". Jeda 5 hari gak kepake.");
        }
        return true;
    }

    // ---------- Menu ----------

    private void openMenu(Player p) {
        Holder holder = new Holder(null);
        holder.inventory = Bukkit.createInventory(holder, 27, ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + "KIT LAPINDO");
        ItemStack pane = icon(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < 27; slot++) holder.inventory.setItem(slot, pane);
        for (Kit kit : Kit.values()) {
            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + "Bisa diambil 5 hari sekali");
            if (!allowed(p, kit)) {
                lore.add(ChatColor.RED + "Terkunci: khusus rank " + kit.title);
            } else if (remaining(p, kit) > 0) {
                lore.add(ChatColor.RED + "Tunggu " + time(remaining(p, kit)));
            } else if (items(kit).isEmpty()) {
                lore.add(ChatColor.GRAY + "Belum diisi admin");
            } else {
                lore.add(ChatColor.YELLOW + "Klik buat ambil");
            }
            Material material = allowed(p, kit) ? kit.icon : Material.BARRIER;
            holder.inventory.setItem(kit.slot, icon(material, kit.color + "" + ChatColor.BOLD + "Kit " + kit.title, lore));
        }
        p.openInventory(holder.inventory);
    }

    private ItemStack icon(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private void edit(Player p, Kit kit) {
        Holder holder = new Holder(kit);
        holder.inventory = Bukkit.createInventory(holder, 36, "Isi Kit " + kit.title + " (tutup = simpan)");
        List<ItemStack> items = items(kit);
        for (int i = 0; i < items.size() && i < 36; i++) holder.inventory.setItem(i, items.get(i));
        p.openInventory(holder.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder holder) || holder.editing != null
                || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        for (Kit kit : Kit.values()) {
            if (e.getRawSlot() != kit.slot) continue;
            Bukkit.getScheduler().runTask(this, () -> claim(p, kit));
            return;
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder holder && holder.editing == null) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder holder) || holder.editing == null
                || !(e.getPlayer() instanceof Player p)) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : e.getInventory().getContents()) {
            if (item != null) items.add(item.clone());
        }
        data.set("items." + holder.editing.id, items);
        if (save()) p.sendMessage(ChatColor.GREEN + "Kit " + holder.editing.title + " disimpan (" + items.size() + " tumpukan).");
        else p.sendMessage(ChatColor.RED + "Gagal simpan, cek konsol.");
    }

    // ---------- Ambil kit ----------

    private void claim(Player p, Kit kit) {
        p.closeInventory();
        if (!allowed(p, kit)) {
            p.sendMessage(ChatColor.RED + "Kit ini khusus rank " + kit.title + ".");
            return;
        }
        long left = remaining(p, kit);
        if (left > 0) {
            p.sendMessage(ChatColor.RED + "Tunggu " + time(left) + " lagi.");
            return;
        }
        String path = "used." + p.getUniqueId() + "." + kit.id;
        long before = data.getLong(path);
        data.set(path, System.currentTimeMillis()); // dicatat dulu biar gak bisa dobel
        if (!save()) {
            data.set(path, before);
            p.sendMessage(ChatColor.RED + "Lagi ada masalah, coba lagi nanti.");
            return;
        }
        if (!give(p, kit)) {
            data.set(path, before);
            save();
            return;
        }
        p.sendMessage(ChatColor.GREEN + "Kit " + kit.title + " diambil. Bisa lagi 5 hari lagi.");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
    }

    private boolean give(Player p, Kit kit) {
        if (busy(p)) {
            p.sendMessage(ChatColor.RED + "Keluar dari mini game dulu.");
            return false;
        }
        List<ItemStack> items = items(kit);
        if (items.isEmpty()) {
            p.sendMessage(ChatColor.RED + "Kit ini belum diisi admin.");
            return false;
        }
        int free = 0;
        for (ItemStack slot : p.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) free++;
        }
        if (free < items.size()) {
            p.sendMessage(ChatColor.RED + "Inventory kurang kosong. Butuh " + items.size() + " slot.");
            return false;
        }
        for (ItemStack item : items) p.getInventory().addItem(item.clone());
        return true;
    }

    // lagi main mini game (inventory-nya bakal ditimpa waktu selesai)
    private boolean busy(Player p) {
        Plugin games = Bukkit.getPluginManager().getPlugin("BedWarsSimple");
        if (games == null || !games.isEnabled()) return false;
        try {
            var method = games.getClass().getDeclaredMethod("isBusy", UUID.class);
            method.setAccessible(true);
            return (boolean) method.invoke(games, p.getUniqueId());
        } catch (ReflectiveOperationException e) {
            getLogger().warning("Gak bisa cek status mini game: " + e.getMessage());
            return true;
        }
    }

    // ---------- Data ----------

    private boolean allowed(Player p, Kit kit) {
        return kit.permission == null || p.hasPermission(kit.permission);
    }

    private long remaining(Player p, Kit kit) {
        return data.getLong("used." + p.getUniqueId() + "." + kit.id) + COOLDOWN - System.currentTimeMillis();
    }

    private String time(long millis) {
        long minutes = Math.max(1, (millis + 59_999) / 60_000);
        long days = minutes / 1440, hours = minutes % 1440 / 60;
        if (days > 0) return days + " hari " + hours + " jam";
        if (hours > 0) return hours + " jam " + minutes % 60 + " menit";
        return minutes + " menit";
    }

    private List<ItemStack> items(Kit kit) {
        List<ItemStack> items = new ArrayList<>();
        for (Object o : data.getList("items." + kit.id, List.of())) {
            if (o instanceof ItemStack item) items.add(item);
        }
        return items;
    }

    private boolean save() {
        try {
            data.save(file);
            return true;
        } catch (IOException e) {
            getLogger().severe("Gagal simpan kits.yml: " + e.getMessage());
            return false;
        }
    }
}
