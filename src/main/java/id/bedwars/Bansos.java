package id.bedwars;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;

/** Bansos bulanan: tanggal 1 jam 19.00-20.00 WIB, hanya untuk yang online dan tidak AFK. */
class Bansos implements Listener {

    private static final ZoneId WIB = ZoneId.of("Asia/Jakarta");
    private static final int DAY = 1, HOUR = 19;
    private static final long AFK_MILLIS = 5 * 60 * 1000;

    private static class ContentHolder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final BedWars plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, Long> lastActive = new HashMap<>();

    Bansos(BedWars plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bansos.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getOnlinePlayers().forEach(this::active);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 100L);
    }

    // ---------- Command ----------

    void command(CommandSender sender, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (sub.isEmpty()) {
            sender.sendMessage(ChatColor.GOLD + "Bansos cair tiap tanggal 1, jam 19.00-20.00 WIB. Wajib online!");
            return;
        }
        if (!sender.hasPermission("bedwars.admin")) {
            sender.sendMessage(ChatColor.RED + "Khusus admin.");
            return;
        }
        switch (sub) {
            case "isi" -> {
                if (sender instanceof Player p) editContents(p);
            }
            case "tes" -> {
                if (!(sender instanceof Player p)) return;
                if (plugin.isBusy(p.getUniqueId())) p.sendMessage(ChatColor.RED + "Keluar dari mini game dulu.");
                else if (isEmpty()) p.sendMessage(ChatColor.RED + "Bansos masih kosong. /bansos isi dulu.");
                else give(p);
            }
            case "duit" -> {
                if (args.length < 2) {
                    sender.sendMessage("Contoh: /bansos duit eco give %player% 1000");
                    return;
                }
                String cmd = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                if (!cmd.contains("%player%")) {
                    sender.sendMessage(ChatColor.RED + "Harus ada %player% di command-nya.");
                    return;
                }
                List<String> commands = commands();
                commands.add(cmd);
                plugin.getConfig().set("bansos.commands", commands);
                plugin.saveConfig();
                sender.sendMessage(ChatColor.GREEN + "Ditambahkan: /" + cmd);
            }
            case "hapusduit" -> {
                plugin.getConfig().set("bansos.commands", null);
                plugin.saveConfig();
                sender.sendMessage("Semua command bansos dihapus.");
            }
            case "cek" -> {
                sender.sendMessage(ChatColor.GOLD + "Jadwal: tanggal 1, 19.00-20.00 WIB. Sekarang: "
                        + ZonedDateTime.now(WIB).toLocalDateTime().withNano(0).toString().replace('T', ' '));
                for (ItemStack item : items()) {
                    sender.sendMessage("- " + item.getAmount() + "x " + item.getType().name());
                }
                commands().forEach(c -> sender.sendMessage("- /" + c));
                if (isEmpty()) sender.sendMessage(ChatColor.RED + "Bansos masih kosong.");
            }
            default -> sender.sendMessage(ChatColor.YELLOW + "/bansos | isi | duit <command> | hapusduit | cek | tes");
        }
    }

    private void editContents(Player p) {
        ContentHolder holder = new ContentHolder();
        holder.inventory = Bukkit.createInventory(holder, 27, "Isi Bansos (tutup = simpan)");
        List<ItemStack> items = items();
        for (int i = 0; i < items.size() && i < 27; i++) holder.inventory.setItem(i, items.get(i));
        p.openInventory(holder.inventory);
        p.sendMessage(ChatColor.YELLOW + "Taruh item buat bansos di sini, lalu tutup. "
                + "Item yang ditaruh tersimpan di peti ini sebagai contoh isi bansos.");
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof ContentHolder) || !(e.getPlayer() instanceof Player p)) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : e.getInventory().getContents()) {
            if (item != null) items.add(item.clone());
        }
        plugin.getConfig().set("bansos.items", items);
        plugin.saveConfig();
        p.sendMessage(ChatColor.GREEN + "Isi bansos disimpan (" + items.size() + " tumpukan).");
    }

    // ---------- Isi ----------

    private List<ItemStack> items() {
        List<ItemStack> items = new ArrayList<>();
        for (Object o : plugin.getConfig().getList("bansos.items", List.of())) {
            if (o instanceof ItemStack item) items.add(item);
        }
        return items;
    }

    private List<String> commands() {
        return new ArrayList<>(plugin.getConfig().getStringList("bansos.commands"));
    }

    private boolean isEmpty() {
        return items().isEmpty() && commands().isEmpty();
    }

    private void give(Player p) {
        for (ItemStack item : items()) {
            for (ItemStack left : p.getInventory().addItem(item.clone()).values()) {
                p.getWorld().dropItem(p.getLocation(), left).setOwner(p.getUniqueId());
            }
        }
        for (String command : commands()) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", p.getName()));
        }
        p.sendTitle(ChatColor.GOLD + "BANSOS CAIR!", "Cek inventory kamu", 10, 60, 10);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    // ---------- Jadwal ----------

    private void save() throws IOException {
        data.save(file);
    }

    private void tick() {
        ZonedDateTime now = ZonedDateTime.now(WIB);
        if (now.getDayOfMonth() != DAY || isEmpty()) return;
        String month = now.getYear() + "-" + now.getMonthValue();
        try {
            if (now.getHour() == HOUR - 1 && now.getMinute() >= 50 && !month.equals(data.getString("warned"))) {
                data.set("warned", month);
                save();
                Bukkit.broadcastMessage(ChatColor.GOLD + "[Bansos] 10 menit lagi bansos cair! Jangan AFK.");
            }
            if (now.getHour() != HOUR) return;
            if (!month.equals(data.getString("month"))) {
                data.set("month", month);
                data.set("claimed", null);
                save();
                Bukkit.broadcastMessage(ChatColor.GOLD + "[Bansos] BANSOS CAIR! Berlaku sampai jam 20.00 WIB.");
            }
            List<String> claimed = data.getStringList("claimed");
            for (Player p : Bukkit.getOnlinePlayers()) {
                String id = p.getUniqueId().toString();
                // yang lagi main mini game nunggu selesai dulu, biar itemnya gak ketimpa
                if (claimed.contains(id) || p.isDead() || plugin.isBusy(p.getUniqueId()) || afk(p)) continue;
                claimed.add(id);
                data.set("claimed", claimed);
                save(); // dicatat dulu baru dikasih, biar gak bisa dobel
                give(p);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Gagal simpan bansos.yml, pembagian ditunda: " + e.getMessage());
        }
    }

    // ---------- AFK ----------

    private void active(Player p) {
        lastActive.put(p.getUniqueId(), System.currentTimeMillis());
    }

    private boolean afk(Player p) {
        return System.currentTimeMillis() - lastActive.getOrDefault(p.getUniqueId(), 0L) > AFK_MILLIS;
    }

    // gerakin kamera dianggap aktif; kedorong air gak dihitung
    @EventHandler
    public void onLook(PlayerMoveEvent e) {
        if (e.getTo() != null && (e.getFrom().getYaw() != e.getTo().getYaw()
                || e.getFrom().getPitch() != e.getTo().getPitch())) active(e.getPlayer());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        active(e.getPlayer());
    }

    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent e) {
        active(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        active(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastActive.remove(e.getPlayer().getUniqueId());
    }
}
