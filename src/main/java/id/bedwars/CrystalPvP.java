package id.bedwars;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.*;

class CrystalPvP implements Listener {

    static class MenuHolder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final int RADIUS = 20, WALL = 18, HEIGHT = 220;

    private final Set<UUID> duelQueue = new LinkedHashSet<>();
    private final Set<UUID> ffaQueue = new LinkedHashSet<>();
    private final Set<UUID> fighters = new LinkedHashSet<>();
    private boolean running;
    private boolean countdownDuel;
    private int countdown = -1;

    private final BedWars plugin;

    CrystalPvP(BedWars plugin) {
        this.plugin = plugin;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickQueue, 20L, 20L);
    }

    void disable() {
        stopMatch();
    }

    boolean isFighting(UUID id) {
        return fighters.contains(id);
    }

    int queued() {
        return duelQueue.size() + ffaQueue.size();
    }

    boolean isRunning() {
        return running;
    }

    void dequeue(UUID id) {
        duelQueue.remove(id);
        ffaQueue.remove(id);
    }

    // ---------- Command & menu ----------

    void command(Player p, String[] args) {
        if (plugin.isPlaying(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "You are currently playing Bed Wars.");
            return;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "" -> openMenu(p);
            case "leave" -> leave(p);
            case "stop", "buildarena" -> {
                if (!p.hasPermission("cpvp.admin")) {
                    p.sendMessage(ChatColor.RED + "Admins only.");
                } else if (sub.equals("stop")) {
                    duelQueue.clear();
                    ffaQueue.clear();
                    countdown = -1;
                    stopMatch();
                    p.sendMessage("Match and queues stopped.");
                } else if (running) {
                    p.sendMessage(ChatColor.RED + "A match is in progress.");
                } else {
                    buildArena(p);
                }
            }
            default -> p.sendMessage(ChatColor.YELLOW + "/cpvp | /cpvp leave | /cpvp stop | /cpvp buildarena");
        }
    }

    void openMenu(Player p) {
        if (fighters.contains(p.getUniqueId())) return;
        MenuHolder holder = new MenuHolder();
        holder.inventory = Bukkit.createInventory(holder, 9, "Crystal PvP");
        holder.inventory.setItem(2, icon(Material.DIAMOND_SWORD, ChatColor.GREEN + "1v1 (queued: " + duelQueue.size() + ")"));
        holder.inventory.setItem(4, icon(Material.END_CRYSTAL, ChatColor.LIGHT_PURPLE + "FFA 2-8 (queued: " + ffaQueue.size() + ")"));
        holder.inventory.setItem(6, icon(Material.BARRIER, ChatColor.RED + "Leave queue"));
        p.openInventory(holder.inventory);
    }

    private ItemStack icon(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuHolder) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot != 2 && slot != 4 && slot != 6) return;
        p.closeInventory();
        if (fighters.contains(p.getUniqueId()) || plugin.isPlaying(p.getUniqueId())) return;
        duelQueue.remove(p.getUniqueId());
        ffaQueue.remove(p.getUniqueId());
        if (slot == 6) {
            p.sendMessage("You left the queue.");
            return;
        }
        if (arena() == null) {
            p.sendMessage(ChatColor.RED + "No arena yet. An admin must run /cpvp buildarena first.");
            return;
        }
        plugin.dequeue(p.getUniqueId());
        plugin.dequeueKejar(p.getUniqueId());
        (slot == 2 ? duelQueue : ffaQueue).add(p.getUniqueId());
        Bukkit.broadcastMessage(ChatColor.LIGHT_PURPLE + "[CrystalPvP] " + p.getName() + " is looking for an opponent ("
                + (slot == 2 ? "1v1" : "FFA") + "). Type /cpvp to join!");
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuHolder) e.setCancelled(true);
    }

    private void leave(Player p) {
        duelQueue.remove(p.getUniqueId());
        ffaQueue.remove(p.getUniqueId());
        if (fighters.contains(p.getUniqueId())) eliminate(p);
        else p.sendMessage("You are not in a queue.");
    }

    // ---------- Match ----------

    private void tickQueue() {
        if (running || arena() == null) return;
        if (countdown >= 0 && (countdownDuel ? duelQueue : ffaQueue).size() < 2) countdown = -1;
        if (countdown < 0) {
            if (duelQueue.size() >= 2) {
                countdownDuel = true;
                countdown = 5;
            } else if (ffaQueue.size() >= 2) {
                countdownDuel = false;
                countdown = 20;
            } else {
                return;
            }
        }
        Set<UUID> queue = countdownDuel ? duelQueue : ffaQueue;
        if (countdown > 0) {
            if (countdown <= 5 || countdown % 10 == 0) {
                for (UUID id : queue) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) p.sendMessage(ChatColor.YELLOW + "Starting in " + countdown + "...");
                }
            }
            countdown--;
            return;
        }
        countdown = -1;
        start(queue, countdownDuel ? 2 : 8);
    }

    private void start(Set<UUID> queue, int max) {
        List<Player> list = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead() && !plugin.isPlaying(id) && !plugin.isTagging(id) && list.size() < max) list.add(p);
        }
        if (list.size() < 2) return;
        resetArena();
        running = true;
        Location c = arena();
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i);
            duelQueue.remove(p.getUniqueId());
            ffaQueue.remove(p.getUniqueId());
            p.closeInventory();
            p.leaveVehicle();
            if (!save(p)) {
                p.sendMessage(ChatColor.RED + "Failed to save your inventory, so you were left out of the match.");
                continue;
            }
            fighters.add(p.getUniqueId());
            clean(p);
            p.setLevel(0);
            p.setExp(0);
            double angle = 2 * Math.PI * i / list.size();
            Location spawn = c.clone().add(0.5 + Math.cos(angle) * 14, 3, 0.5 + Math.sin(angle) * 14);
            spawn.setYaw((float) Math.toDegrees(angle) + 90f);
            p.teleport(spawn);
            kit(p);
        }
        if (fighters.size() < 2) stopMatch();
    }

    private void eliminate(Player p) {
        if (!fighters.remove(p.getUniqueId())) return;
        removePearls(p);
        if (!p.isDead()) restore(p);
        Bukkit.broadcastMessage(ChatColor.LIGHT_PURPLE + "[CrystalPvP] " + p.getName() + " was eliminated!");
        if (running && fighters.size() <= 1) {
            plugin.won("cpvp", fighters);
            for (UUID id : fighters) {
                Player winner = Bukkit.getPlayer(id);
                if (winner != null) Bukkit.broadcastMessage(ChatColor.GOLD + "[CrystalPvP] " + winner.getName() + " wins!");
            }
            stopMatch();
        }
    }

    private void stopMatch() {
        boolean was = running;
        running = false;
        for (UUID id : new ArrayList<>(fighters)) {
            fighters.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            removePearls(p);
            if (!p.isDead()) restore(p);
        }
        if (was) resetArena();
    }

    private void removePearls(Player p) {
        Location c = arena();
        if (c == null) return;
        for (EnderPearl pearl : c.getWorld().getEntitiesByClass(EnderPearl.class)) {
            if (p.equals(pearl.getShooter())) pearl.remove();
        }
    }

    // ---------- Kit & inventory ----------

    private void clean(Player p) {
        p.getInventory().clear();
        p.setGameMode(GameMode.SURVIVAL);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setSaturation(10);
        p.setFireTicks(0);
        p.setFallDistance(0);
    }

    private ItemStack enchanted(Material material, Enchantment enchantment, int level) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.addEnchant(enchantment, level, true);
        meta.addEnchant(Enchantment.UNBREAKING, 3, true);
        meta.addEnchant(Enchantment.MENDING, 1, true);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack splash(org.bukkit.potion.PotionType type) {
        ItemStack item = new ItemStack(Material.SPLASH_POTION);
        org.bukkit.inventory.meta.PotionMeta meta = (org.bukkit.inventory.meta.PotionMeta) item.getItemMeta();
        meta.setBasePotionType(type);
        item.setItemMeta(meta);
        return item;
    }

    private void kit(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.setHelmet(enchanted(Material.DIAMOND_HELMET, Enchantment.PROTECTION, 4));
        inv.setChestplate(enchanted(Material.DIAMOND_CHESTPLATE, Enchantment.PROTECTION, 4));
        inv.setLeggings(enchanted(Material.DIAMOND_LEGGINGS, Enchantment.BLAST_PROTECTION, 4));
        inv.setBoots(enchanted(Material.DIAMOND_BOOTS, Enchantment.PROTECTION, 4));
        ItemStack sword = enchanted(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 5);
        sword.addUnsafeEnchantment(Enchantment.FIRE_ASPECT, 2);

        // hotbar
        inv.setItem(0, sword);
        inv.setItem(1, new ItemStack(Material.END_CRYSTAL, 64));
        inv.setItem(2, new ItemStack(Material.OBSIDIAN, 64));
        inv.setItem(3, new ItemStack(Material.ENDER_PEARL, 16));
        inv.setItem(4, new ItemStack(Material.GOLDEN_APPLE, 64));
        inv.setItem(5, enchanted(Material.DIAMOND_PICKAXE, Enchantment.EFFICIENCY, 5));
        inv.setItem(6, new ItemStack(Material.EXPERIENCE_BOTTLE, 64));
        inv.setItem(7, splash(org.bukkit.potion.PotionType.STRONG_REGENERATION));
        inv.setItem(8, splash(org.bukkit.potion.PotionType.LONG_FIRE_RESISTANCE));
        inv.setItemInOffHand(new ItemStack(Material.TOTEM_OF_UNDYING));

        // cadangan
        for (int slot = 9; slot <= 17; slot++) inv.setItem(slot, new ItemStack(Material.TOTEM_OF_UNDYING));
        for (int slot = 18; slot <= 20; slot++) inv.setItem(slot, new ItemStack(Material.END_CRYSTAL, 64));
        for (int slot = 21; slot <= 23; slot++) inv.setItem(slot, new ItemStack(Material.OBSIDIAN, 64));
        for (int slot = 24; slot <= 26; slot++) inv.setItem(slot, new ItemStack(Material.EXPERIENCE_BOTTLE, 64));
        for (int slot = 27; slot <= 31; slot++) inv.setItem(slot, splash(org.bukkit.potion.PotionType.STRONG_REGENERATION));
        for (int slot = 32; slot <= 34; slot++) inv.setItem(slot, splash(org.bukkit.potion.PotionType.LONG_FIRE_RESISTANCE));
        inv.setItem(35, new ItemStack(Material.ENDER_PEARL, 16));
    }

    private File savedFile(UUID id) {
        return new File(plugin.getDataFolder(), "saved/" + id + ".yml");
    }

    // disimpan ke file, jadi tetap aman kalau server mati mendadak
    boolean save(Player p) {
        YamlConfiguration data = new YamlConfiguration();
        data.set("items", Arrays.asList(p.getInventory().getContents()));
        data.set("location", p.getLocation());
        data.set("mode", p.getGameMode().name());
        data.set("health", p.getHealth());
        data.set("food", p.getFoodLevel());
        data.set("level", p.getLevel());
        data.set("exp", (double) p.getExp());
        data.set("effects", new ArrayList<>(p.getActivePotionEffects()));
        try {
            data.save(savedFile(p.getUniqueId()));
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save inventory of " + p.getName() + ": " + e.getMessage());
            return false;
        }
    }

    void restore(Player p) {
        File file = savedFile(p.getUniqueId());
        if (!file.exists()) return;
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        p.closeInventory();
        clean(p);
        List<?> items = data.getList("items", List.of());
        ItemStack[] contents = new ItemStack[items.size()];
        for (int i = 0; i < contents.length; i++) contents[i] = (ItemStack) items.get(i);
        p.getInventory().setContents(contents);
        p.setGameMode(GameMode.valueOf(data.getString("mode", "SURVIVAL")));
        p.setHealth(Math.max(1, Math.min(20, data.getDouble("health", 20))));
        p.setFoodLevel(data.getInt("food", 20));
        if (data.contains("level")) {
            p.setLevel(data.getInt("level"));
            p.setExp((float) data.getDouble("exp"));
        }
        for (Object effect : data.getList("effects", List.of())) {
            p.addPotionEffect((org.bukkit.potion.PotionEffect) effect);
        }
        Location back = data.getLocation("location");
        if (back != null) p.teleport(back);
        if (!file.delete()) plugin.getLogger().warning("Failed to delete " + file.getName());
    }

    // ---------- Arena ----------

    private Location arena() {
        return plugin.getConfig().getLocation("cpvp-arena");
    }

    private void buildArena(Player p) {
        World w = p.getWorld();
        Location old = arena();
        if (w.getEnvironment() != World.Environment.NORMAL || p.getLocation().getY() > 160) {
            p.sendMessage(ChatColor.RED + "Run this on the ground in the overworld.");
            return;
        }
        if (old != null) {
            resetArena();
            p.sendMessage(ChatColor.GREEN + "Arena reset at X " + old.getBlockX() + " Z " + old.getBlockZ() + ".");
            return;
        }
        int x = p.getLocation().getBlockX(), z = p.getLocation().getBlockZ();
        for (int dx = -RADIUS - 1; dx <= RADIUS + 1; dx++) {
            for (int dz = -RADIUS - 1; dz <= RADIUS + 1; dz++) {
                for (int dy = 0; dy <= WALL; dy++) {
                    if (!w.getBlockAt(x + dx, HEIGHT + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "There are blocks above here. Move somewhere else first.");
                        return;
                    }
                }
            }
        }
        plugin.getConfig().set("cpvp-arena", new Location(w, x, HEIGHT, z));
        plugin.saveConfig();
        resetArena();
        p.sendMessage(ChatColor.GREEN + "Arena built! Players can now type /cpvp.");
    }

    // bangun ulang dari nol: kawah, obsidian, dan sisa block hilang semua
    private void resetArena() {
        Location c = arena();
        if (c == null) return;
        World w = c.getWorld();
        for (int dx = -RADIUS - 1; dx <= RADIUS + 1; dx++) {
            for (int dz = -RADIUS - 1; dz <= RADIUS + 1; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                for (int dy = 0; dy <= WALL; dy++) {
                    Material m = Material.AIR;
                    if (d <= RADIUS) {
                        if (dy == 0) m = Material.BEDROCK;
                        else if (dy == 1) m = Material.DIRT;
                        else if (dy == 2) m = d > RADIUS - 2 ? Material.POLISHED_BLACKSTONE : Material.GRASS_BLOCK;
                    } else if (d <= RADIUS + 1.5) {
                        m = dy <= 2 ? Material.BEDROCK : Material.BARRIER;
                    }
                    Block b = w.getBlockAt(c.getBlockX() + dx, c.getBlockY() + dy, c.getBlockZ() + dz);
                    if (b.getType() != m) b.setType(m, false);
                }
            }
        }
        for (Entity e : w.getNearbyEntities(c, RADIUS + 3, 40, RADIUS + 3)) {
            if (e instanceof EnderCrystal || e instanceof Item || e instanceof EnderPearl
                    || e instanceof ExperienceOrb) e.remove();
        }
    }

    private boolean inArena(Location l) {
        Location c = arena();
        return c != null && l.getWorld().equals(c.getWorld())
                && Math.abs(l.getBlockX() - c.getBlockX()) <= RADIUS + 1
                && Math.abs(l.getBlockZ() - c.getBlockZ()) <= RADIUS + 1
                && l.getBlockY() >= c.getBlockY() - 1 && l.getBlockY() <= c.getBlockY() + WALL + 5;
    }

    // ---------- Aturan di arena ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !fighters.contains(p.getUniqueId())) return;
        if (e.getFinalDamage() < p.getHealth()) return;
        boolean totem = p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
        if (totem && e.getCause() != EntityDamageEvent.DamageCause.VOID) return;
        e.setCancelled(true);
        eliminate(p);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (!fighters.contains(e.getEntity().getUniqueId())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setKeepLevel(true);
        Player p = e.getEntity();
        Bukkit.getScheduler().runTask(plugin, () -> eliminate(p));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!fighters.contains(p.getUniqueId())) restore(p);
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && !p.isDead() && !fighters.contains(p.getUniqueId())) restore(p);
        }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        duelQueue.remove(e.getPlayer().getUniqueId());
        ffaQueue.remove(e.getPlayer().getUniqueId());
        eliminate(e.getPlayer());
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (fighters.contains(p.getUniqueId()) && e.getTo() != null && !inArena(e.getTo())) {
            e.setTo(arena().clone().add(0.5, 4, 0.5));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                && fighters.contains(e.getPlayer().getUniqueId()) && !inArena(e.getTo())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (fighters.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    // cegah /ec, /home, dll biar item kit gak bocor ke SMP
    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent e) {
        if (!fighters.contains(e.getPlayer().getUniqueId())) return;
        String cmd = e.getMessage().toLowerCase(Locale.ROOT);
        if (!cmd.equals("/cpvp") && !cmd.startsWith("/cpvp ")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "You are in a match. Use /cpvp leave to quit.");
        }
    }

    // yang gak ikut match gak bisa utak-atik arena
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (fighters.contains(e.getPlayer().getUniqueId())) {
            e.setDropItems(false);
        } else if (inArena(e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!fighters.contains(e.getPlayer().getUniqueId()) && inArena(e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    // ledakan di arena gak ngejatuhin item
    @EventHandler
    public void onEntityExplode(EntityExplodeEvent e) {
        if (inArena(e.getLocation())) e.setYield(0f);
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent e) {
        if (inArena(e.getBlock().getLocation())) e.setYield(0f);
    }
}
