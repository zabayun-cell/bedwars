package id.bedwars;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

/** Kucing-kucingan: yang jadi mukul orang buat oper, yang jadi pas waktu habis kalah. */
class Kejar implements Listener {

    private static final int HALF = 15, HEIGHT = 140, MIN = 2, MAX = 5, WAIT = 15, SECONDS = 60;

    private final BedWars plugin;
    private final CrystalPvP inventories;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Random random = new Random();
    private boolean running;
    private int countdown = -1;
    private int round; // biar task lama gak jalan di ronde baru
    private UUID it;
    private long canTagAt;
    private int timeLeft;
    private BossBar bar;

    Kejar(BedWars plugin, CrystalPvP inventories) {
        this.plugin = plugin;
        this.inventories = inventories;
    }

    void enable() {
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

    private boolean busy(UUID id) {
        return plugin.isBusy(id);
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
            default -> p.sendMessage(ChatColor.YELLOW + "/kejar | /kejar leave | /kejar stop | /kejar buildarena");
        }
    }

    void join(Player p) {
        UUID id = p.getUniqueId();
        if (players.contains(id) || busy(id)) return;
        if (arena() == null) {
            p.sendMessage(ChatColor.RED + "The arena does not exist yet. An admin must run /kejar buildarena first.");
            return;
        }
        plugin.dequeueAll(id);
        // tiap ada yang join, waktu tunggu diulang 15 detik
        if (queue.add(id)) countdown = queue.size() >= MAX ? 3 : WAIT;
        Bukkit.broadcastMessage(ChatColor.AQUA + "[Chase] " + p.getName() + " joined the queue ("
                + queue.size() + "/" + MAX + "). Type /kejar to join!");
    }

    private void leave(Player p) {
        UUID id = p.getUniqueId();
        boolean queued = queue.remove(id);
        if (!players.remove(id)) {
            if (queued && p.isOnline()) p.sendMessage("You left the queue.");
            return;
        }
        if (bar != null) bar.removePlayer(p);
        if (!p.isDead()) inventories.restore(p);
        say(p.getName() + " left.");
        if (players.size() < 2) {
            say("Not enough players, game cancelled.");
            stop();
        } else if (id.equals(it)) {
            makeIt(randomPlayer());
        }
    }

    // ---------- Game ----------

    private void tick() {
        if (running) {
            if (it == null) return; // masih diacak
            timeLeft--;
            updateBar();
            if (timeLeft <= 0) finish();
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
        if (countdown == WAIT || countdown == 10 || countdown <= 3) {
            for (UUID id : queue) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.sendMessage(ChatColor.YELLOW + "Chase starts in " + countdown + "...");
            }
        }
        countdown--;
    }

    private void start() {
        List<Player> list = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead() && !busy(id) && list.size() < MAX) list.add(p);
        }
        if (list.size() < MIN) return;
        Location c = arena();
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i);
            p.closeInventory();
            p.leaveVehicle();
            if (!inventories.save(p)) continue;
            UUID id = p.getUniqueId();
            queue.remove(id);
            players.add(id);
            p.getInventory().clear();
            p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
            p.setGameMode(GameMode.ADVENTURE);
            p.setHealth(20);
            p.setFoodLevel(20);
            double angle = 2 * Math.PI * i / list.size();
            Location spawn = c.clone().add(0.5 + Math.cos(angle) * 9, 1, 0.5 + Math.sin(angle) * 9);
            spawn.setYaw((float) Math.toDegrees(angle) + 90f);
            p.teleport(spawn);
        }
        if (players.size() < MIN) {
            stop();
            return;
        }
        running = true;
        it = null;
        round++;
        bar = Bukkit.createBossBar("Picking who is It...", BarColor.YELLOW, BarStyle.SOLID);
        players.forEach(id -> bar.addPlayer(Bukkit.getPlayer(id)));
        pick(0, round);
    }

    // animasi acak nama, makin lama makin pelan
    private void pick(int step, int forRound) {
        if (!running || forRound != round) return;
        if (step >= 20) {
            timeLeft = SECONDS;
            makeIt(randomPlayer());
            updateBar();
            return;
        }
        List<UUID> ids = new ArrayList<>(players);
        Player shown = Bukkit.getPlayer(ids.get(step % ids.size()));
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || shown == null) continue;
            p.sendTitle(ChatColor.YELLOW + shown.getName(), "Who will be It?", 0, 15, 0);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.5f);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> pick(step + 1, forRound), 2L + step / 3);
    }

    private UUID randomPlayer() {
        List<UUID> ids = new ArrayList<>(players);
        return ids.get(random.nextInt(ids.size()));
    }

    private void makeIt(UUID id) {
        if (it != null) {
            Player before = Bukkit.getPlayer(it);
            if (before != null && players.contains(it)) {
                before.getInventory().setHelmet(null);
                before.setGlowing(false);
                before.removePotionEffect(PotionEffectType.SPEED);
            }
        }
        it = id;
        canTagAt = System.currentTimeMillis() + 1500; // jeda biar gak langsung dibalas
        Player p = Bukkit.getPlayer(id);
        if (p == null) return;
        p.getInventory().setHelmet(new ItemStack(Material.RED_WOOL));
        p.setGlowing(true);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * SECONDS, 0, false, false));
        p.sendTitle(ChatColor.RED + "YOU ARE IT!", "Hit another player", 5, 30, 5);
        p.playSound(p.getLocation(), Sound.ENTITY_CAT_AMBIENT, 1f, 1f);
        say(ChatColor.RED + p.getName() + " is now It!");
    }

    private void updateBar() {
        Player p = it == null ? null : Bukkit.getPlayer(it);
        if (bar == null || p == null) return;
        bar.setColor(BarColor.RED);
        bar.setTitle("It: " + p.getName() + " | " + timeLeft + " sec");
        bar.setProgress(Math.max(0, Math.min(1, timeLeft / (double) SECONDS)));
    }

    private void finish() {
        Player loser = Bukkit.getPlayer(it);
        if (loser != null) {
            plugin.won("kejar", players.stream().filter(id -> !id.equals(it)).toList());
            Bukkit.broadcastMessage(ChatColor.GOLD + "[Chase] Time is up! " + loser.getName() + " LOSES!");
            for (UUID id : players) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.sendTitle(ChatColor.RED + loser.getName() + " loses!",
                        id.equals(it) ? "Try again!" : "You survived!", 5, 60, 10);
            }
        }
        stop();
    }

    void stop() {
        running = false;
        it = null;
        if (bar != null) bar.removeAll();
        bar = null;
        List<UUID> ids = new ArrayList<>(players);
        players.clear();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            p.setGlowing(false);
            if (!p.isDead()) inventories.restore(p);
        }
    }

    private void say(String message) {
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(message);
        }
    }

    // ---------- Aturan ----------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player victim) || !players.contains(victim.getUniqueId())) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.KILL) return;
        e.setCancelled(true);
        if (running && it != null && e instanceof EntityDamageByEntityEvent hit
                && hit.getDamager() instanceof Player attacker
                && attacker.getUniqueId().equals(it)
                && !victim.getUniqueId().equals(it)
                && System.currentTimeMillis() >= canTagAt) {
            makeIt(victim.getUniqueId());
            updateBar();
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (!players.contains(e.getEntity().getUniqueId())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setKeepLevel(true);
        e.getEntity().setGlowing(false);
        Player p = e.getEntity();
        Bukkit.getScheduler().runTask(plugin, () -> leave(p));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        e.getPlayer().setGlowing(false);
        leave(e.getPlayer());
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!players.contains(p.getUniqueId()) || e.getTo() == null) return;
        Location c = arena();
        if (Math.abs(e.getTo().getBlockX() - c.getBlockX()) > HALF
                || Math.abs(e.getTo().getBlockZ() - c.getBlockZ()) > HALF
                || e.getTo().getY() < c.getY() || e.getTo().getY() > c.getY() + 10) {
            e.setTo(c.clone().add(0.5, 1, 0.5));
        }
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (players.contains(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (players.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (players.contains(e.getWhoClicked().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (players.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent e) {
        if (!players.contains(e.getPlayer().getUniqueId())) return;
        String cmd = e.getMessage().toLowerCase(Locale.ROOT);
        if (!cmd.equals("/kejar") && !cmd.startsWith("/kejar ")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "You are in a game. Use /kejar leave to exit.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Location c = arena();
        Location l = e.getBlock().getLocation();
        if (c != null && l.getWorld().equals(c.getWorld()) && !e.getPlayer().isOp()
                && Math.abs(l.getBlockX() - c.getBlockX()) <= HALF + 1
                && Math.abs(l.getBlockZ() - c.getBlockZ()) <= HALF + 1
                && l.getBlockY() >= c.getBlockY() && l.getBlockY() <= c.getBlockY() + 8) {
            e.setCancelled(true);
        }
    }

    // ---------- Arena ----------

    private Location arena() {
        return plugin.getConfig().getLocation("kejar-arena");
    }

    private void buildArena(Player p) {
        World w = p.getWorld();
        Location old = arena();
        if (w.getEnvironment() != World.Environment.NORMAL || p.getLocation().getY() > 125) {
            p.sendMessage(ChatColor.RED + "Run this from the ground (below Y 125) in the overworld.");
            return;
        }
        if (old != null) {
            fill(old);
            p.sendMessage(ChatColor.GREEN + "Arena rebuilt at X " + old.getBlockX() + " Z " + old.getBlockZ() + ".");
            return;
        }
        int x = p.getLocation().getBlockX(), z = p.getLocation().getBlockZ();
        for (int dx = -HALF - 1; dx <= HALF + 1; dx++) {
            for (int dz = -HALF - 1; dz <= HALF + 1; dz++) {
                for (int dy = 0; dy <= 8; dy++) {
                    if (!w.getBlockAt(x + dx, HEIGHT + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "There are blocks above this spot. Move somewhere else first.");
                        return;
                    }
                }
            }
        }
        Location c = new Location(w, x, HEIGHT, z);
        plugin.getConfig().set("kejar-arena", c);
        plugin.saveConfig();
        fill(c);
        p.sendMessage(ChatColor.GREEN + "Arena is ready! Players can now type /kejar or /minigames.");
    }

    private void fill(Location c) {
        for (int dx = -HALF - 1; dx <= HALF + 1; dx++) {
            for (int dz = -HALF - 1; dz <= HALF + 1; dz++) {
                for (int dy = 0; dy <= 8; dy++) {
                    Block b = c.getWorld().getBlockAt(c.getBlockX() + dx, c.getBlockY() + dy, c.getBlockZ() + dz);
                    Material m = blockAt(dx, dy, dz);
                    if (b.getType() != m) b.setType(m, false);
                }
            }
        }
    }

    private Material blockAt(int x, int y, int z) {
        int ax = Math.abs(x), az = Math.abs(z);
        if (ax > HALF || az > HALF) {
            return y == 0 ? Material.SEA_LANTERN : y <= 2 ? Material.ORANGE_CONCRETE : Material.BARRIER;
        }
        if (y == 0) {
            if (ax <= 1 && az <= 1) return Material.YELLOW_CONCRETE;
            return (Math.floorDiv(x, 4) + Math.floorDiv(z, 4)) % 2 == 0 ? Material.LIME_CONCRETE : Material.GREEN_CONCRETE;
        }
        // 4 tiang di tengah
        if (ax >= 4 && ax <= 5 && az >= 4 && az <= 5) return y <= 3 ? Material.OAK_LOG : Material.AIR;
        // 4 tembok pendek dengan undakan
        if ((az == 11 && ax <= 4) || (ax == 11 && az <= 4)) return y <= 2 ? Material.BRICKS : Material.AIR;
        if (y == 1 && ((az == 10 && ax == 4) || (ax == 10 && az == 4))) return Material.BRICKS;
        return Material.AIR;
    }
}
