package id.daily;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DailyReward extends JavaPlugin implements Listener {

    private static final ZoneId WIB = ZoneId.of("Asia/Jakarta");
    private static final int DAYS = 7, HEAD = 4, INFO = 31, CLOSE = 40, FIRST = 19;

    private static class Holder implements InventoryHolder {
        final int editing; // 0 = menu, 1..7 = admin lagi ngisi hadiah hari itu
        Inventory inventory;

        Holder(int editing) {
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
        saveDefaultConfig();
        getDataFolder().mkdirs();
        file = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(file);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Holder) p.closeInventory();
        }
    }

    // ---------- Data ----------

    private String today() {
        return LocalDate.now(WIB).toString();
    }

    private String path(Player p) {
        return "players." + p.getUniqueId();
    }

    private boolean canClaim(Player p) {
        return !today().equals(data.getString(path(p) + ".terakhir"));
    }

    private int streak(Player p) {
        return data.getInt(path(p) + ".hari");
    }

    // hari yang sudah diambil di putaran ini (selesai hari ke-7 dan sudah ganti hari = putaran baru)
    private int claimedUpTo(Player p) {
        int day = streak(p);
        return day >= DAYS && canClaim(p) ? 0 : day;
    }

    private int target(Player p) {
        return claimedUpTo(p) + 1;
    }

    private List<ItemStack> items(int day) {
        List<ItemStack> items = new ArrayList<>();
        for (Object o : data.getList("items." + day, List.of())) {
            if (o instanceof ItemStack item) items.add(item);
        }
        return items;
    }

    private int money(int day) {
        return Math.max(0, getConfig().getInt("uang." + day, 0));
    }

    private boolean save() {
        try {
            data.save(file);
            return true;
        } catch (IOException e) {
            getLogger().severe("Gagal simpan data.yml: " + e.getMessage());
            return false;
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
        if (sub.isEmpty() || !p.hasPermission("daily.admin")) {
            openMenu(p);
            return true;
        }
        switch (sub) {
            case "reload" -> {
                reloadConfig();
                p.sendMessage(ChatColor.GREEN + "Config dimuat ulang.");
            }
            case "reset" -> {
                data.set(path(p) + ".terakhir", null);
                save();
                p.sendMessage(ChatColor.GREEN + "Kamu bisa ambil hadiah lagi hari ini (buat tes).");
            }
            case "isi" -> {
                int day = args.length > 1 ? parse(args[1]) : 0;
                if (day < 1 || day > DAYS) p.sendMessage(ChatColor.YELLOW + "/daily isi <1-7>");
                else edit(p, day);
            }
            default -> p.sendMessage(ChatColor.YELLOW + "/daily | /daily isi <1-7> | /daily reset | /daily reload");
        }
        return true;
    }

    private int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ---------- Menu ----------

    private ItemStack icon(Material material, String name, List<String> lore, boolean glow) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.values());
        if (glow) meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    private String line() {
        return ChatColor.DARK_GRAY + "" + ChatColor.STRIKETHROUGH + "                        ";
    }

    private String itemName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) return item.getItemMeta().getDisplayName();
        StringBuilder out = new StringBuilder();
        for (String word : item.getType().name().toLowerCase(Locale.ROOT).split("_")) {
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    private void openMenu(Player p) {
        Holder holder = new Holder(0);
        holder.inventory = Bukkit.createInventory(holder, 45, ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + "✦ HADIAH HARIAN ✦");
        ItemStack inside = icon(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack purple = icon(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack pink = icon(Material.MAGENTA_STAINED_GLASS_PANE, " ", List.of(), false);
        for (int slot = 0; slot < 45; slot++) {
            boolean edge = slot < 9 || slot >= 36 || slot % 9 == 0 || slot % 9 == 8;
            holder.inventory.setItem(slot, !edge ? inside : slot % 2 == 0 ? purple : pink);
        }

        boolean can = canClaim(p);
        int done = claimedUpTo(p), target = target(p);
        for (int day = 1; day <= DAYS; day++) {
            holder.inventory.setItem(FIRST + day - 1, dayItem(day, done, target, can));
        }

        ItemStack head = icon(Material.PLAYER_HEAD, ChatColor.GOLD + "" + ChatColor.BOLD + p.getName(),
                List.of(ChatColor.GRAY + "Hari ke-" + Math.min(DAYS, Math.max(done, can ? target : done)) + " dari " + DAYS), false);
        if (head.getItemMeta() instanceof SkullMeta skull) {
            skull.setOwningPlayer(p);
            head.setItemMeta(skull);
        }
        holder.inventory.setItem(HEAD, head);

        if (can) {
            holder.inventory.setItem(INFO, icon(Material.PAPER, ChatColor.GREEN + "" + ChatColor.BOLD + "Hadiah hari ini siap diambil",
                    List.of(ChatColor.YELLOW + "Klik kotak yang nyala"), true));
        } else {
            Duration left = Duration.between(ZonedDateTime.now(WIB), LocalDate.now(WIB).plusDays(1).atStartOfDay(WIB));
            holder.inventory.setItem(INFO, icon(Material.CLOCK, ChatColor.YELLOW + "" + ChatColor.BOLD + "Besok bisa ambil lagi",
                    List.of(ChatColor.GRAY + "Ganti hari jam 00.00 WIB",
                            ChatColor.GRAY + "Sisa " + left.toHours() + " jam " + left.toMinutesPart() + " menit"), false));
        }
        holder.inventory.setItem(CLOSE, icon(Material.BARRIER, ChatColor.RED + "Tutup", List.of(), false));
        p.openInventory(holder.inventory);
        p.playSound(p.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.6f, 1.3f);
    }

    private ItemStack dayItem(int day, int done, int target, boolean can) {
        List<String> lore = new ArrayList<>();
        lore.add(line());
        int money = money(day);
        List<ItemStack> items = items(day);
        if (money > 0) lore.add(ChatColor.GOLD + "$ " + ChatColor.WHITE + String.format("%,d", money));
        for (int i = 0; i < items.size() && i < 8; i++) {
            lore.add(ChatColor.GRAY + "• " + ChatColor.WHITE + items.get(i).getAmount() + "x " + itemName(items.get(i)));
        }
        if (items.size() > 8) lore.add(ChatColor.GRAY + "…dan " + (items.size() - 8) + " lagi");
        if (money == 0 && items.isEmpty()) lore.add(ChatColor.GRAY + "Belum diisi admin");
        lore.add(line());

        String title = ChatColor.BOLD + "Hari " + day + (day == DAYS ? " ★" : "");
        ItemStack item;
        if (day <= done) {
            lore.add(ChatColor.GREEN + "✔ Sudah diambil");
            item = icon(Material.LIME_STAINED_GLASS_PANE, ChatColor.GREEN + title, lore, false);
        } else if (can && day == target) {
            lore.add(ChatColor.YELLOW + "▶ Klik buat ambil");
            item = icon(day == DAYS ? Material.ENDER_CHEST : Material.CHEST, ChatColor.GOLD + title + " (HARI INI)", lore, true);
        } else {
            lore.add(ChatColor.RED + "✖ Belum waktunya");
            item = icon(Material.GRAY_STAINED_GLASS_PANE, ChatColor.GRAY + title, lore, false);
        }
        item.setAmount(day);
        return item;
    }

    private void edit(Player p, int day) {
        Holder holder = new Holder(day);
        holder.inventory = Bukkit.createInventory(holder, 36, "Isi Hadiah Hari " + day + " (tutup = simpan)");
        List<ItemStack> items = items(day);
        for (int i = 0; i < items.size() && i < 36; i++) holder.inventory.setItem(i, items.get(i));
        p.openInventory(holder.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder holder) || holder.editing != 0
                || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot == CLOSE) {
            Bukkit.getScheduler().runTask(this, () -> p.closeInventory());
        } else if (slot >= FIRST && slot < FIRST + DAYS && canClaim(p) && slot - FIRST + 1 == target(p)) {
            Bukkit.getScheduler().runTask(this, () -> claim(p));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder holder && holder.editing == 0) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder holder) || holder.editing == 0
                || !(e.getPlayer() instanceof Player p)) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : e.getInventory().getContents()) {
            if (item != null) items.add(item.clone());
        }
        data.set("items." + holder.editing, items);
        if (save()) p.sendMessage(ChatColor.GREEN + "Hadiah hari " + holder.editing + " disimpan (" + items.size() + " tumpukan).");
        else p.sendMessage(ChatColor.RED + "Gagal simpan, cek konsol.");
    }

    // ---------- Ambil hadiah ----------

    private void claim(Player p) {
        p.closeInventory();
        if (!canClaim(p)) {
            p.sendMessage(ChatColor.RED + "Hadiah hari ini sudah diambil.");
            return;
        }
        int day = target(p);
        List<ItemStack> items = items(day);
        int money = money(day);
        if (items.isEmpty() && money == 0) {
            p.sendMessage(ChatColor.RED + "Hadiah hari " + day + " belum diisi admin.");
            return;
        }
        int free = 0;
        for (ItemStack slot : p.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) free++;
        }
        if (free < items.size()) {
            p.sendMessage(ChatColor.RED + "Inventory kurang kosong. Butuh " + items.size() + " slot.");
            return;
        }

        String base = path(p);
        int beforeDay = data.getInt(base + ".hari");
        String beforeDate = data.getString(base + ".terakhir");
        data.set(base + ".hari", day);
        data.set(base + ".terakhir", today()); // dicatat dulu biar gak bisa dobel
        if (!save()) {
            data.set(base + ".hari", beforeDay);
            data.set(base + ".terakhir", beforeDate);
            p.sendMessage(ChatColor.RED + "Lagi ada masalah, coba lagi nanti.");
            return;
        }
        for (ItemStack item : items) p.getInventory().addItem(item.clone());
        if (money > 0) {
            String cmd = getConfig().getString("perintah-uang", "eco give {pemain} {jumlah}")
                    .replace("{pemain}", p.getName()).replace("{jumlah}", String.valueOf(money));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }
        p.sendMessage(ChatColor.GREEN + "Hadiah hari " + day + " diambil!"
                + (money > 0 ? ChatColor.GOLD + " +$" + String.format("%,d", money) : "")
                + (day >= DAYS ? ChatColor.YELLOW + " Besok mulai dari hari 1 lagi." : ""));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        openMenu(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline() || !canClaim(p)) return;
            p.sendMessage(Component.text("🎁 Hadiah harian hari ke-" + target(p) + " belum diambil! ", NamedTextColor.GOLD)
                    .append(Component.text("[Klik di sini]", NamedTextColor.YELLOW).clickEvent(ClickEvent.runCommand("/daily"))));
        }, 100L);
    }
}
