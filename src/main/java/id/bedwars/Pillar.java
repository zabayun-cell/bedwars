package id.bedwars;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.metadata.FixedMetadataValue;

import java.util.*;

/** Pillar of Fortune: berdiri di tiang, dapat item acak tiap 5 detik, yang terakhir hidup menang. */
class Pillar implements Listener {

    private static final int HEIGHT = 100, TOP = 12, HALF = 24, ROOF = 32;
    private static final int MIN = 2, MAX = 8, WAIT = 15, ITEM_EVERY = 5, TIME_LIMIT = 300;
    private static final String TNT_TAG = "pof-tnt";

    private final BedWars plugin;
    private final CrystalPvP inventories;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Random random = new Random();
    private final List<ItemStack> loot = new ArrayList<>();
    private boolean running;
    private int countdown = -1, seconds;
    private BossBar bar;

    Pillar(BedWars plugin, CrystalPvP inventories) {
        this.plugin = plugin;
        this.inventories = inventories;
    }

    void enable() {
        fillLoot();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    boolean isPlaying(UUID id) {
        return players.contains(id);
    }

    int queued() {
        return queue.size();
    }

    boolean isRunning() {
        return running;
    }

    void dequeue(UUID id) {
        queue.remove(id);
    }

    // ---------- Item acak ----------

    private void add(Material material, int amount, int weight) {
        for (int i = 0; i < weight; i++) loot.add(new ItemStack(material, amount));
    }

    private void fillLoot() {
        add(Material.OAK_PLANKS, 16, 5);
        add(Material.COBBLESTONE, 16, 5);
        add(Material.WHITE_WOOL, 16, 4);
        add(Material.COBWEB, 3, 2);
        add(Material.TNT, 2, 3);
        add(Material.LAVA_BUCKET, 1, 2);
        add(Material.WATER_BUCKET, 1, 2);
        add(Material.SNOWBALL, 8, 3);
        add(Material.EGG, 8, 2);
        add(Material.ENDER_PEARL, 1, 2);
        add(Material.WIND_CHARGE, 4, 2);
        add(Material.WOODEN_SWORD, 1, 2);
        add(Material.STONE_SWORD, 1, 2);
        add(Material.IRON_SWORD, 1, 1);
        add(Material.DIAMOND_SWORD, 1, 1);
        add(Material.STONE_AXE, 1, 1);
        add(Material.IRON_PICKAXE, 1, 1);
        add(Material.BOW, 1, 2);
        add(Material.ARROW, 5, 3);
        add(Material.SHIELD, 1, 1);
        add(Material.FISHING_ROD, 1, 2);
        add(Material.LEATHER_CHESTPLATE, 1, 1);
        add(Material.IRON_HELMET, 1, 1);
        add(Material.IRON_CHESTPLATE, 1, 1);
        add(Material.DIAMOND_BOOTS, 1, 1);
        add(Material.GOLDEN_APPLE, 1, 2);
        add(Material.COOKED_BEEF, 4, 1);
        add(Material.TOTEM_OF_UNDYING, 1, 1);
        ItemStack stick = new ItemStack(Material.STICK);
        ItemMeta meta = stick.getItemMeta();
        meta.setDisplayName(ChatColor.LIGHT_PURPLE + "Knockback Stick");
        meta.addEnchant(Enchantment.KNOCKBACK, 3, true);
        stick.setItemMeta(meta);
        loot.add(stick);
        loot.add(stick);
    }

    // ---------- Command & antrean ----------

    void command(Player p, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "" -> join(p);
            case "leave" -> leave(p);
            case "stop", "buildarena" -> {
                if (!p.hasPermission("bedwars.admin")) {
                    p.sendMessage(ChatColor.RED + "Admins only.");
                } else if (sub.equals("stop")) {
                    queue.clear();
                    countdown = -1;
                    stop();
                    p.sendMessage("The game and queue were stopped.");
                } else if (running) {
                    p.sendMessage(ChatColor.RED + "A game is already running.");
                } else {
                    buildArena(p);
                }
            }
            default -> p.sendMessage(ChatColor.YELLOW + "/pof | /pof leave | /pof stop | /pof buildarena");
        }
    }

    void join(Player p) {
        UUID id = p.getUniqueId();
        if (plugin.isBusy(id)) return;
        if (arena() == null) {
            p.sendMessage(ChatColor.RED + "The arena does not exist yet. An admin must run /pof buildarena first.");
            return;
        }
        plugin.dequeueAll(id);
        if (queue.add(id)) countdown = queue.size() >= MAX ? 3 : WAIT;
        Bukkit.broadcastMessage(ChatColor.GOLD + "[Pillar of Fortune] " + p.getName() + " joined the queue ("
                + queue.size() + "/" + MAX + "). Type /pof to join!");
    }

    private void leave(Player p) {
        boolean queued = queue.remove(p.getUniqueId());
        if (players.contains(p.getUniqueId())) eliminate(p);
        else if (queued && p.isOnline()) p.sendMessage("You left the queue.");
    }

    // ---------- Game ----------

    private void tick() {
        if (running) {
            seconds++;
            int left = ITEM_EVERY - seconds % ITEM_EVERY;
            if (bar != null) {
                bar.setTitle("Next item: " + left + " sec");
                bar.setProgress(left / (double) ITEM_EVERY);
            }
            if (seconds % ITEM_EVERY == 0) giveItems();
            if (seconds >= TIME_LIMIT) {
                Bukkit.broadcastMessage(ChatColor.GOLD + "[Pillar of Fortune] Time is up, it's a draw!");
                stop();
            }
            return;
        }
        if (arena() == null || queue.size() < MIN) {
            countdown = -1;
            return;
        }
        if (countdown < 0) countdown = WAIT;
        if (countdown == 0) {
            countdown = -1;
            start();
            return;
        }
        if (countdown == WAIT || countdown <= 3) {
            for (UUID id : queue) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.sendMessage(ChatColor.YELLOW + "Pillar of Fortune starts in " + countdown + "...");
            }
        }
        countdown--;
    }

    private void giveItems() {
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            p.getInventory().addItem(loot.get(random.nextInt(loot.size())).clone());
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1f);
        }
    }

    private void start() {
        List<Player> list = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead() && !plugin.isBusy(id) && list.size() < MAX) list.add(p);
        }
        if (list.size() < MIN) return;
        reset(list.size()); // jumlah tiang harus sama dengan jumlah pemain
        bar = Bukkit.createBossBar("Get ready!", BarColor.YELLOW, BarStyle.SOLID);
        int i = 0;
        for (Player p : list) {
            p.closeInventory();
            p.leaveVehicle();
            if (!inventories.save(p)) {
                i++;
                continue;
            }
            UUID id = p.getUniqueId();
            queue.remove(id);
            players.add(id);
            p.getInventory().clear();
            p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
            p.setGameMode(GameMode.SURVIVAL);
            p.setHealth(20);
            p.setFoodLevel(20);
            p.setFireTicks(0);
            p.setFallDistance(0);
            p.teleport(pillar(i++, list.size()).add(0.5, TOP + 1, 0.5));
            bar.addPlayer(p);
        }
        running = true;
        seconds = 0;
        if (players.size() < MIN) stop();
    }

    private void eliminate(Player p) {
        if (!players.remove(p.getUniqueId())) return;
        if (bar != null) bar.removePlayer(p);
        if (!p.isDead()) inventories.restore(p);
        Bukkit.broadcastMessage(ChatColor.GOLD + "[Pillar of Fortune] " + p.getName() + " is out!");
        if (running && players.size() <= 1) {
            plugin.won("pof", players);
            for (UUID id : players) {
                Player winner = Bukkit.getPlayer(id);
                if (winner != null) {
                    Bukkit.broadcastMessage(ChatColor.GREEN + "[Pillar of Fortune] " + winner.getName() + " WINS!");
                }
            }
            stop();
        }
    }

    void stop() {
        boolean was = running;
        running = false;
        if (bar != null) bar.removeAll();
        bar = null;
        List<UUID> ids = new ArrayList<>(players);
        players.clear();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead()) inventories.restore(p);
        }
        if (was) reset(MAX);
    }

    // ---------- Arena ----------

    private Location arena() {
        return plugin.getConfig().getLocation("pof-arena");
    }

    private Location pillar(int index, int total) {
        double angle = 2 * Math.PI * index / total;
        Location c = arena();
        return new Location(c.getWorld(), c.getBlockX() + Math.round(Math.cos(angle) * 12),
                c.getBlockY(), c.getBlockZ() + Math.round(Math.sin(angle) * 12));
    }

    private boolean inBox(Location l) {
        Location c = arena();
        return c != null && l.getWorld().equals(c.getWorld())
                && Math.abs(l.getBlockX() - c.getBlockX()) <= HALF
                && Math.abs(l.getBlockZ() - c.getBlockZ()) <= HALF
                && l.getBlockY() >= c.getBlockY() && l.getBlockY() <= c.getBlockY() + ROOF;
    }

    private void buildArena(Player p) {
        World w = p.getWorld();
        Location old = arena();
        if (w.getEnvironment() != World.Environment.NORMAL || p.getLocation().getY() > 90) {
            p.sendMessage(ChatColor.RED + "Run this from the ground (below Y 90) in the overworld.");
            return;
        }
        if (old != null) {
            reset(MAX);
            p.sendMessage(ChatColor.GREEN + "Arena rebuilt at X " + old.getBlockX() + " Z " + old.getBlockZ() + ".");
            return;
        }
        if (plugin.tooCloseToArena(p.getLocation(), HALF)) {
            p.sendMessage(ChatColor.RED + "Terlalu deket sama arena mini game lain. Jalan menjauh first.");
            return;
        }
        int x = p.getLocation().getBlockX(), z = p.getLocation().getBlockZ();
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                for (int dy = 0; dy <= ROOF; dy++) {
                    if (!w.getBlockAt(x + dx, HEIGHT + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "There are blocks above this spot. Move somewhere else first.");
                        return;
                    }
                }
            }
        }
        plugin.getConfig().set("pof-arena", new Location(w, x, HEIGHT, z));
        plugin.saveConfig();
        reset(MAX);
        p.sendMessage(ChatColor.GREEN + "Arena is ready! Players can now type /pof or /minigames.");
    }

    // kosongkan arena lalu pasang tiang sebanyak total
    private void reset(int total) {
        Location c = arena();
        if (c == null) return;
        World w = c.getWorld();
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                for (int dy = 0; dy <= ROOF; dy++) {
                    Block b = w.getBlockAt(c.getBlockX() + dx, c.getBlockY() + dy, c.getBlockZ() + dz);
                    if (!b.isEmpty()) b.setType(Material.AIR, false);
                }
            }
        }
        for (Entity e : w.getNearbyEntities(c, HALF + 2, ROOF + 2, HALF + 2)) {
            if (e instanceof Item || e instanceof Projectile || e instanceof TNTPrimed || e instanceof Chicken) {
                e.remove();
            }
        }
        for (int i = 0; i < total; i++) {
            Location base = pillar(i, total);
            for (int dy = 0; dy <= TOP; dy++) {
                base.clone().add(0, dy, 0).getBlock().setType(Material.BEDROCK, false);
            }
        }
    }

    // ---------- Aturan ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !players.contains(p.getUniqueId())) return;
        if (e.getFinalDamage() < p.getHealth()) return;
        boolean totem = p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
        if (totem && e.getCause() != EntityDamageEvent.DamageCause.VOID) return;
        e.setCancelled(true);
        eliminate(p);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (!players.contains(e.getEntity().getUniqueId())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setKeepLevel(true);
        Player p = e.getEntity();
        Bukkit.getScheduler().runTask(plugin, () -> eliminate(p));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        leave(e.getPlayer());
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!players.contains(p.getUniqueId()) || e.getTo() == null) return;
        Location c = arena();
        if (e.getTo().getY() < c.getY() + 2
                || Math.abs(e.getTo().getBlockX() - c.getBlockX()) > HALF
                || Math.abs(e.getTo().getBlockZ() - c.getBlockZ()) > HALF) {
            eliminate(p);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        boolean playing = players.contains(e.getPlayer().getUniqueId());
        Location l = e.getBlock().getLocation();
        if (playing != inBox(l)) {
            if (playing || !e.getPlayer().isOp()) e.setCancelled(true);
            return;
        }
        if (playing && e.getBlock().getType() == Material.TNT) {
            e.getBlock().setType(Material.AIR);
            TNTPrimed tnt = l.getWorld().spawn(l.clone().add(0.5, 0, 0.5), TNTPrimed.class);
            tnt.setFuseTicks(50);
            tnt.setMetadata(TNT_TAG, new FixedMetadataValue(plugin, true));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        boolean playing = players.contains(e.getPlayer().getUniqueId());
        if (playing) {
            e.setDropItems(false);
            if (!inBox(e.getBlock().getLocation())) e.setCancelled(true);
        } else if (inBox(e.getBlock().getLocation()) && !e.getPlayer().isOp()) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (players.contains(e.getPlayer().getUniqueId()) && !inBox(e.getBlock().getLocation())) e.setCancelled(true);
    }

    // air dan lava gak boleh keluar arena (biar gak ngalir ke SMP di bawah)
    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (inBox(e.getBlock().getLocation()) && !inBox(e.getToBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (e.getSource().getType() == Material.FIRE && inBox(e.getBlock().getLocation())) e.setCancelled(true);
    }

    // TNT dari game cuma boleh ngerusak di dalam arena
    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        if (e.getEntity().hasMetadata(TNT_TAG) || inBox(e.getLocation())) {
            e.blockList().removeIf(b -> !inBox(b.getLocation()) || b.getType() == Material.BEDROCK);
            e.setYield(0f);
        }
    }

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball || e.getEntity() instanceof Egg)) return;
        if (e.getHitEntity() instanceof Player p && players.contains(p.getUniqueId())) {
            p.damage(0.1);
            p.setVelocity(e.getEntity().getVelocity().setY(0).normalize().multiply(0.6).setY(0.35));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHatch(CreatureSpawnEvent e) {
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.EGG && inBox(e.getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                && players.contains(e.getPlayer().getUniqueId()) && !inBox(e.getTo())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (players.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent e) {
        if (!players.contains(e.getPlayer().getUniqueId())) return;
        String cmd = e.getMessage().toLowerCase(Locale.ROOT);
        if (!cmd.equals("/pof") && !cmd.startsWith("/pof ")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "You are in a game. Use /pof leave to exit.");
        }
    }
}
