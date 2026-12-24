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
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.List;
import java.util.Locale;

public class DailyReward extends JavaPlugin implements Listener {

    private static final ZoneId WIB = ZoneId.of("Asia/Jakarta");
    private static final int DAYS = 7, HEAD = 4, INFO = 31, CLOSE = 40, FIRST = 19, PLAY_FIRST = 20, PLAY_BUTTON = 38, GOALS = 5;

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
        Bukkit.getScheduler().runTaskTimer(this, this::playTick, 200L, 200L);
    }

    @Override
    public void onDisable() {
        save();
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
        return load("items." + day);
    }

    private List<ItemStack> load(String key) {
        List<ItemStack> items = new ArrayList<>();
        for (Object o : data.getList(key, List.of())) {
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
            getLogger().severe("Failed to save data.yml: " + e.getMessage());
            return false;
        }
    }

    // ---------- Command ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("This command is for players only.");
            return true;
        }
        if (command.getName().equals("hadiahmain")) {
            playCommand(p, args);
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
                p.sendMessage(ChatColor.GREEN + "Config reloaded.");
            }
            case "reset" -> {
                data.set(path(p) + ".terakhir", null);
                save();
                p.sendMessage(ChatColor.GREEN + "You can claim today's reward again (for testing).");
            }
            case "isi", "fill" -> {
                int day = args.length > 1 ? parse(args[1]) : 0;
                if (day < 1 || day > DAYS) p.sendMessage(ChatColor.YELLOW + "/daily fill <1-7>");
                else edit(p, day);
            }
            default -> p.sendMessage(ChatColor.YELLOW + "/daily | /daily fill <1-7> | /daily reset | /daily reload");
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
        holder.inventory = Bukkit.createInventory(holder, 45, ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + "✦ DAILY REWARD ✦");
        frame(holder.inventory);

        boolean can = canClaim(p);
        int done = claimedUpTo(p), target = target(p);
        for (int day = 1; day <= DAYS; day++) {
            holder.inventory.setItem(FIRST + day - 1, dayItem(day, done, target, can));
        }

        ItemStack head = icon(Material.PLAYER_HEAD, ChatColor.GOLD + "" + ChatColor.BOLD + p.getName(),
                List.of(ChatColor.GRAY + "Day " + Math.min(DAYS, Math.max(done, can ? target : done)) + " of " + DAYS), false);
        if (head.getItemMeta() instanceof SkullMeta skull) {
            skull.setOwningPlayer(p);
            head.setItemMeta(skull);
        }
        holder.inventory.setItem(HEAD, head);

        if (can) {
            holder.inventory.setItem(INFO, icon(Material.PAPER, ChatColor.GREEN + "" + ChatColor.BOLD + "Today's reward is ready to claim",
                    List.of(ChatColor.YELLOW + "Click the glowing box"), true));
        } else {
            Duration left = Duration.between(ZonedDateTime.now(WIB), LocalDate.now(WIB).plusDays(1).atStartOfDay(WIB));
            holder.inventory.setItem(INFO, icon(Material.CLOCK, ChatColor.YELLOW + "" + ChatColor.BOLD + "Come back tomorrow",
                    List.of(ChatColor.GRAY + "New day at 00:00 WIB",
                            ChatColor.GRAY + "Time left: " + left.toHours() + "h " + left.toMinutesPart() + "m"), false));
        }
        holder.inventory.setItem(CLOSE, icon(Material.BARRIER, ChatColor.RED + "Close", List.of(), false));
        int ready = 0;
        for (int g = 1; g <= GOALS; g++) {
            if (seconds(p) >= g * 3600 && !taken(p).contains(g)) ready++;
        }
        holder.inventory.setItem(PLAY_BUTTON, icon(Material.CLOCK, ChatColor.AQUA + "" + ChatColor.BOLD + "Playtime Rewards",
                List.of(line(), ChatColor.GRAY + "Rewards for how long you played today",
                        ready > 0 ? ChatColor.GREEN + "✔ " + ready + " reward(s) ready to claim" : ChatColor.GRAY + "None ready yet",
                        ChatColor.YELLOW + "▶ Click to open", line()), ready > 0));
        p.openInventory(holder.inventory);
        p.playSound(p.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.6f, 1.3f);
    }

    private void frame(Inventory inventory) {
        ItemStack inside = icon(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack purple = icon(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack pink = icon(Material.MAGENTA_STAINED_GLASS_PANE, " ", List.of(), false);
        for (int slot = 0; slot < 45; slot++) {
            boolean edge = slot < 9 || slot >= 36 || slot % 9 == 0 || slot % 9 == 8;
            inventory.setItem(slot, !edge ? inside : slot % 2 == 0 ? purple : pink);
        }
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
        if (items.size() > 8) lore.add(ChatColor.GRAY + "…and " + (items.size() - 8) + " more");
        if (money == 0 && items.isEmpty()) lore.add(ChatColor.GRAY + "Not set up by an admin yet");
        lore.add(line());

        String title = ChatColor.BOLD + "Day " + day + (day == DAYS ? " ★" : "");
        ItemStack item;
        if (day <= done) {
            lore.add(ChatColor.GREEN + "✔ Already claimed");
            item = icon(Material.LIME_STAINED_GLASS_PANE, ChatColor.GREEN + title, lore, false);
        } else if (can && day == target) {
            lore.add(ChatColor.YELLOW + "▶ Click to claim");
            item = icon(day == DAYS ? Material.ENDER_CHEST : Material.CHEST, ChatColor.GOLD + title + " (TODAY)", lore, true);
        } else {
            lore.add(ChatColor.RED + "✖ Not yet");
            item = icon(Material.GRAY_STAINED_GLASS_PANE, ChatColor.GRAY + title, lore, false);
        }
        item.setAmount(day);
        return item;
    }

    private void edit(Player p, int day) {
        Holder holder = new Holder(day);
        holder.inventory = Bukkit.createInventory(holder, 36, (day > DAYS ? "Edit Playtime Reward " + (day - 10) + "h" : "Edit Daily Reward Day " + day) + " (close = save)");
        List<ItemStack> items = day > DAYS ? load("itemsmain." + (day - 10)) : items(day);
        for (int i = 0; i < items.size() && i < 36; i++) holder.inventory.setItem(i, items.get(i));
        p.openInventory(holder.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder holder) || holder.editing > 0
                || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (holder.editing == 0) {
            if (slot == CLOSE) {
                Bukkit.getScheduler().runTask(this, () -> p.closeInventory());
            } else if (slot == PLAY_BUTTON) {
                Bukkit.getScheduler().runTask(this, () -> openPlaytime(p));
            } else if (slot >= FIRST && slot < FIRST + DAYS && canClaim(p) && slot - FIRST + 1 == target(p)) {
                Bukkit.getScheduler().runTask(this, () -> claim(p));
            }
        } else {
            if (slot == CLOSE) {
                Bukkit.getScheduler().runTask(this, () -> openMenu(p));
            } else if (slot >= PLAY_FIRST && slot < PLAY_FIRST + GOALS) {
                int goal = slot - PLAY_FIRST + 1;
                Bukkit.getScheduler().runTask(this, () -> claimPlay(p, goal));
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder holder && holder.editing <= 0) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder holder) || holder.editing <= 0
                || !(e.getPlayer() instanceof Player p)) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : e.getInventory().getContents()) {
            if (item != null) items.add(item.clone());
        }
        boolean main = holder.editing > DAYS;
        data.set((main ? "itemsmain." + (holder.editing - 10) : "items." + holder.editing), items);
        String name = main ? "playtime " + (holder.editing - 10) + "h" : "day " + holder.editing;
        if (save()) p.sendMessage(ChatColor.GREEN + "Reward for " + name + " saved (" + items.size() + " stacks).");
        else p.sendMessage(ChatColor.RED + "Save failed, check the console.");
    }

    // ---------- Ambil hadiah ----------

    private void claim(Player p) {
        p.closeInventory();
        if (!canClaim(p)) {
            p.sendMessage(ChatColor.RED + "Today's reward has already been claimed.");
            return;
        }
        int day = target(p);
        List<ItemStack> items = items(day);
        int money = money(day);
        if (items.isEmpty() && money == 0) {
            p.sendMessage(ChatColor.RED + "The day " + day + " reward has not been set up by an admin yet.");
            return;
        }
        int free = 0;
        for (ItemStack slot : p.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) free++;
        }
        if (free < items.size()) {
            p.sendMessage(ChatColor.RED + "Not enough inventory space. You need " + items.size() + " free slot(s).");
            return;
        }

        String base = path(p);
        int beforeDay = data.getInt(base + ".hari");
        String beforeDate = data.getString(base + ".terakhir");
        data.set(base + ".hari", day);
        data.set(base + ".terakhir", today()); // saved first so it cannot be claimed twice
        if (!save()) {
            data.set(base + ".hari", beforeDay);
            data.set(base + ".terakhir", beforeDate);
            p.sendMessage(ChatColor.RED + "Something went wrong, please try again later.");
            return;
        }
        for (ItemStack item : items) p.getInventory().addItem(item.clone());
        giveMoney(p, money);
        p.sendMessage(ChatColor.GREEN + "Day " + day + " reward claimed!"
                + (money > 0 ? ChatColor.GOLD + " +$" + String.format("%,d", money) : "")
                + (day >= DAYS ? ChatColor.YELLOW + " Tomorrow starts again from day 1." : ""));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        openMenu(p);
    }

    private void giveMoney(Player p, int money) {
        if (money <= 0) return;
        String cmd = getConfig().getString("perintah-uang", "eco give {pemain} {jumlah}")
                .replace("{pemain}", p.getName()).replace("{jumlah}", String.valueOf(money));
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    // ---------- Hadiah main (playtime) ----------

    private final Map<UUID, Long> active = new HashMap<>();
    private final Set<String> notified = new HashSet<>();

    private void ensureToday(Player p) {
        String base = path(p) + ".main";
        if (!today().equals(data.getString(base + ".tanggal"))) {
            data.set(base + ".tanggal", today());
            data.set(base + ".detik", 0);
            data.set(base + ".diambil", new ArrayList<Integer>());
        }
    }

    private int seconds(Player p) {
        ensureToday(p);
        return data.getInt(path(p) + ".main.detik");
    }

    private List<Integer> taken(Player p) {
        ensureToday(p);
        return data.getIntegerList(path(p) + ".main.diambil");
    }

    private int mainMoney(int goal) {
        return Math.max(0, getConfig().getInt("main.uang." + goal, 0));
    }

    private String hm(int seconds) {
        return seconds / 3600 + "h " + seconds % 3600 / 60 + "m";
    }

    // tiap 10 detik: tambah waktu main yang tidak AFK
    private void playTick() {
        long limit = Math.max(1, getConfig().getLong("afk-menit", 5)) * 60_000;
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (now - active.getOrDefault(p.getUniqueId(), 0L) > limit) continue;
            int before = seconds(p);
            data.set(path(p) + ".main.detik", before + 10);
            changed = true;
            for (int g = 1; g <= GOALS; g++) {
                if (before < g * 3600 && before + 10 >= g * 3600 && !taken(p).contains(g)
                        && notified.add(p.getUniqueId() + ":" + today() + ":" + g)) {
                    p.sendMessage(Component.text("⏱ Playtime reward (" + g + "h) is ready to claim! ", NamedTextColor.AQUA)
                            .append(Component.text("[Click here]", NamedTextColor.YELLOW).clickEvent(ClickEvent.runCommand("/hadiahmain"))));
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
                }
            }
        }
        if (changed) save();
    }

    private void playCommand(Player p, String[] args) {
        if (args.length > 0 && (args[0].equalsIgnoreCase("isi") || args[0].equalsIgnoreCase("fill")) && p.hasPermission("daily.admin")) {
            int goal = args.length > 1 ? parse(args[1]) : 0;
            if (goal < 1 || goal > GOALS) p.sendMessage(ChatColor.YELLOW + "/hadiahmain fill <1-" + GOALS + ">");
            else edit(p, goal + 10);
            return;
        }
        openPlaytime(p);
    }

    private void openPlaytime(Player p) {
        Holder holder = new Holder(-1);
        holder.inventory = Bukkit.createInventory(holder, 45, ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + "✦ PLAYTIME REWARDS ✦");
        frame(holder.inventory);
        int sec = seconds(p);
        List<Integer> done = taken(p);
        for (int g = 1; g <= GOALS; g++) {
            List<String> lore = new ArrayList<>();
            lore.add(line());
            int money = mainMoney(g);
            List<ItemStack> items = load("itemsmain." + g);
            if (money > 0) lore.add(ChatColor.GOLD + "$ " + ChatColor.WHITE + String.format("%,d", money));
            for (int i = 0; i < items.size() && i < 8; i++) {
                lore.add(ChatColor.GRAY + "• " + ChatColor.WHITE + items.get(i).getAmount() + "x " + itemName(items.get(i)));
            }
            if (money == 0 && items.isEmpty()) lore.add(ChatColor.GRAY + "Not set up by an admin yet");
            lore.add(line());
            String title = ChatColor.BOLD + "Played " + g + "h";
            ItemStack item;
            if (done.contains(g)) {
                lore.add(ChatColor.GREEN + "✔ Already claimed");
                item = icon(Material.LIME_STAINED_GLASS_PANE, ChatColor.GREEN + title, lore, false);
            } else if (sec >= g * 3600) {
                lore.add(ChatColor.YELLOW + "▶ Click to claim");
                item = icon(Material.CHEST, ChatColor.GOLD + title, lore, true);
            } else {
                lore.add(ChatColor.RED + "✖ " + hm(g * 3600 - sec) + " to go");
                item = icon(Material.GRAY_STAINED_GLASS_PANE, ChatColor.GRAY + title, lore, false);
            }
            item.setAmount(g);
            holder.inventory.setItem(PLAY_FIRST + g - 1, item);
        }
        ItemStack head = icon(Material.PLAYER_HEAD, ChatColor.GOLD + "" + ChatColor.BOLD + p.getName(),
                List.of(ChatColor.GRAY + "Played today: " + ChatColor.WHITE + hm(sec)), false);
        if (head.getItemMeta() instanceof SkullMeta skull) {
            skull.setOwningPlayer(p);
            head.setItemMeta(skull);
        }
        holder.inventory.setItem(HEAD, head);
        holder.inventory.setItem(INFO, icon(Material.CLOCK, ChatColor.YELLOW + "" + ChatColor.BOLD + "Playtime today",
                List.of(ChatColor.WHITE + hm(sec), ChatColor.GRAY + "AFK time is not counted", ChatColor.GRAY + "Resets at 00:00 WIB"), false));
        holder.inventory.setItem(CLOSE, icon(Material.ARROW, ChatColor.YELLOW + "◀ Back", List.of(), false));
        p.openInventory(holder.inventory);
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.2f);
    }

    private void claimPlay(Player p, int goal) {
        p.closeInventory();
        if (seconds(p) < goal * 3600) {
            p.sendMessage(ChatColor.RED + "You haven't played long enough yet.");
            return;
        }
        List<Integer> done = new ArrayList<>(taken(p));
        if (done.contains(goal)) {
            p.sendMessage(ChatColor.RED + "You already claimed this reward today.");
            return;
        }
        List<ItemStack> items = load("itemsmain." + goal);
        int money = mainMoney(goal);
        if (items.isEmpty() && money == 0) {
            p.sendMessage(ChatColor.RED + "This reward has not been set up by an admin yet.");
            return;
        }
        int free = 0;
        for (ItemStack slot : p.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) free++;
        }
        if (free < items.size()) {
            p.sendMessage(ChatColor.RED + "Not enough inventory space. You need " + items.size() + " free slot(s).");
            return;
        }
        List<Integer> before = new ArrayList<>(done);
        done.add(goal);
        data.set(path(p) + ".main.diambil", done); // saved first so it cannot be claimed twice
        if (!save()) {
            data.set(path(p) + ".main.diambil", before);
            p.sendMessage(ChatColor.RED + "Something went wrong, please try again later.");
            return;
        }
        for (ItemStack item : items) p.getInventory().addItem(item.clone());
        giveMoney(p, money);
        p.sendMessage(ChatColor.GREEN + "Playtime reward (" + goal + "h) claimed!" + (money > 0 ? ChatColor.GOLD + " +$" + String.format("%,d", money) : ""));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        openPlaytime(p);
    }

    private void touch(Player p) {
        active.put(p.getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (e.hasChangedBlock()) touch(e.getPlayer());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        touch(e.getPlayer());
    }

    @EventHandler
    public void onChat(AsyncChatEvent e) {
        touch(e.getPlayer());
    }

    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent e) {
        touch(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        active.remove(e.getPlayer().getUniqueId());
        save();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        touch(p);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline() || !canClaim(p)) return;
            p.sendMessage(Component.text("🎁 Your day " + target(p) + " daily reward is waiting! ", NamedTextColor.GOLD)
                    .append(Component.text("[Click here]", NamedTextColor.YELLOW).clickEvent(ClickEvent.runCommand("/daily"))));
        }, 100L);
    }
}
