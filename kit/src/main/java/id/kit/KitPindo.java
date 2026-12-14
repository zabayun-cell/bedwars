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

    private static final long HOUR = 60L * 60 * 1000;
    private static final long ONCE = -1; // cuma sekali seumur hidup
    private static final long RANK_COOLDOWN = 5 * 24 * HOUR;
    private static final int MEMBER_SLOT = 10, BACK_SLOT = 22;

    enum Kit {
        MEMBERGEAR("membergear", "Member Gear", ChatColor.GREEN, Material.IRON_CHESTPLATE, null, 11, ONCE),
        MEMBERSHULKER("membershulker", "Member Shulker Box", ChatColor.GREEN, Material.SHULKER_BOX, null, 15, 5 * HOUR),
        PINDOPLUS("pindoplus", "Pindo+", ChatColor.AQUA, Material.DIAMOND_CHESTPLATE, "kit.pindoplus", 12, RANK_COOLDOWN),
        PINDOPLUSPLUS("pindoplusplus", "Pindo++", ChatColor.GOLD, Material.NETHERITE_CHESTPLATE, "kit.pindoplusplus", 14, RANK_COOLDOWN),
        STREAMER("streamer", "Streamer", ChatColor.LIGHT_PURPLE, Material.SPYGLASS, "kit.streamer", 16, RANK_COOLDOWN);

        final String id, title;
        final ChatColor color;
        final Material icon;
        final String permission;
        final int slot;
        final long cooldown;

        Kit(String id, String title, ChatColor color, Material icon, String permission, int slot, long cooldown) {
            this.id = id;
            this.title = title;
            this.color = color;
            this.icon = icon;
            this.permission = permission;
            this.slot = slot;
            this.cooldown = cooldown;
        }

        // kit member ada di menu dalam
        boolean member() {
            return permission == null;
        }

        static Kit byId(String id) {
            for (Kit kit : values()) {
                if (kit.id.equalsIgnoreCase(id)) return kit;
            }
            return null;
        }
    }

    private static class Holder implements InventoryHolder {
        final Kit editing; // null = menu
        final boolean memberMenu;
        Inventory inventory;

        Holder(Kit editing, boolean memberMenu) {
            this.editing = editing;
            this.memberMenu = memberMenu;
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
        // isi kit member versi lama dipindah ke Member Gear
        if (data.contains("items.member") && !data.contains("items.membergear")) {
            data.set("items.membergear", data.get("items.member"));
            data.set("items.member", null);
            save();
        }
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
            p.sendMessage(ChatColor.YELLOW + "/kit isi <membergear|membershulker|pindoplus|pindoplusplus|streamer> atau /kit tes <nama>");
        } else if (sub.equals("isi")) {
            edit(p, kit);
        } else if (give(p, kit)) {
            p.sendMessage(ChatColor.GREEN + "Tes kit " + kit.title + ". Jeda gak kepake.");
        }
        return true;
    }

    // ---------- Menu ----------

    private void openMenu(Player p) {
        Holder holder = menu(false, "KIT LAPINDO");
        holder.inventory.setItem(MEMBER_SLOT, icon(Material.CHEST, ChatColor.GREEN + "" + ChatColor.BOLD + "Kit Member",
                List.of(ChatColor.GRAY + "Gear dan Shulker Box", ChatColor.YELLOW + "Klik buat buka")));
        for (Kit kit : Kit.values()) {
            if (!kit.member()) button(p, holder, kit);
        }
        p.openInventory(holder.inventory);
    }

    private void openMemberMenu(Player p) {
        Holder holder = menu(true, "KIT MEMBER");
        for (Kit kit : Kit.values()) {
            if (kit.member()) button(p, holder, kit);
        }
        holder.inventory.setItem(BACK_SLOT, icon(Material.ARROW, ChatColor.YELLOW + "Kembali", List.of()));
        p.openInventory(holder.inventory);
    }

    private Holder menu(boolean memberMenu, String title) {
        Holder holder = new Holder(null, memberMenu);
        holder.inventory = Bukkit.createInventory(holder, 27, ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + title);
        ItemStack pane = icon(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < 27; slot++) holder.inventory.setItem(slot, pane);
        return holder;
    }

    private void button(Player p, Holder holder, Kit kit) {
        List<String> lore = new ArrayList<>();
        lore.add(ChatColor.GRAY + rule(kit));
        if (!allowed(p, kit)) {
            lore.add(ChatColor.RED + "Terkunci: khusus rank " + kit.title);
        } else if (remaining(p, kit) > 0) {
            lore.add(ChatColor.RED + (kit.cooldown == ONCE ? "Udah pernah diambil" : "Tunggu " + time(remaining(p, kit))));
        } else if (items(kit).isEmpty()) {
            lore.add(ChatColor.GRAY + "Belum diisi admin");
        } else {
            lore.add(ChatColor.YELLOW + "Klik buat ambil");
        }
        Material material = allowed(p, kit) ? kit.icon : Material.BARRIER;
        holder.inventory.setItem(kit.slot, icon(material, kit.color + "" + ChatColor.BOLD + "Kit " + kit.title, lore));
    }

    private String rule(Kit kit) {
        if (kit.cooldown == ONCE) return "Cuma bisa diambil sekali";
        long hours = kit.cooldown / HOUR;
        return "Bisa diambil " + (hours >= 24 ? hours / 24 + " hari" : hours + " jam") + " sekali";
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
        Holder holder = new Holder(kit, false);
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
        int slot = e.getRawSlot();
        if (!holder.memberMenu && slot == MEMBER_SLOT) {
            Bukkit.getScheduler().runTask(this, () -> openMemberMenu(p));
        } else if (holder.memberMenu && slot == BACK_SLOT) {
            Bukkit.getScheduler().runTask(this, () -> openMenu(p));
        }
        for (Kit kit : Kit.values()) {
            if (kit.member() != holder.memberMenu || slot != kit.slot) continue;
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
            p.sendMessage(ChatColor.RED + (kit.cooldown == ONCE
                    ? "Kit " + kit.title + " cuma bisa diambil sekali."
                    : "Tunggu " + time(left) + " lagi."));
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
        p.sendMessage(ChatColor.GREEN + "Kit " + kit.title + " diambil. " + (kit.cooldown == ONCE ? "Ini cuma sekali ya." : "Bisa lagi " + time(kit.cooldown) + " lagi."));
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
        long used = data.getLong("used." + p.getUniqueId() + "." + kit.id);
        if (used == 0) return 0;
        if (kit.cooldown == ONCE) return Long.MAX_VALUE;
        return used + kit.cooldown - System.currentTimeMillis();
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
