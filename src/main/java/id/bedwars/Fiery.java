package id.bedwars;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.*;

/** Fiery Footwork: platform kayu di atas lava, ditembaki blaze. Yang terakhir bertahan menang. */
class Fiery implements Listener {

    private static final int HEIGHT = 100, RADIUS = 19, TOP = 22;
    private static final int FLOOR = 8, FLOOR_RADIUS = 12; // tinggi dan lebar platform
    private static final int MIN = 2, MAX = 5, WAIT = 30, TIME_LIMIT = 300;

    private final BedWars plugin;
    private final CrystalPvP inventories;
    private final NamespacedKey key;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Set<UUID> down = new HashSet<>(); // sudah jatuh, jadi penonton
    private final Set<Block> burning = new HashSet<>();
    private final List<Blaze> blazes = new ArrayList<>();
    private final Random random = new Random();
    private boolean running;
    private final Map<UUID, Long> lastHit = new HashMap<>();
    private int countdown = -1, ticks, round, nextShot;
    private BossBar bar;

    Fiery(BedWars plugin, CrystalPvP inventories) {
        this.plugin = plugin;
        this.inventories = inventories;
        this.key = new NamespacedKey(plugin, "fiery");
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::queueTick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::gameTick, 1L, 1L);
    }

    boolean isPlaying(UUID id) {
        return players.contains(id);
    }

    boolean isRunning() {
        return running;
    }

    int queued() {
        return queue.size();
    }

    void dequeue(UUID id) {
        queue.remove(id);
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
            default -> p.sendMessage(ChatColor.YELLOW + "/fiery | /fiery leave | /fiery stop | /fiery buildarena");
        }
    }

    void join(Player p) {
        UUID id = p.getUniqueId();
        if (plugin.isBusy(id)) return;
        if (arena() == null) {
            p.sendMessage(ChatColor.RED + "The arena does not exist yet. An admin must run /fiery buildarena first.");
            return;
        }
        plugin.dequeueAll(id);
        if (queue.add(id)) countdown = queue.size() >= MAX ? 3 : WAIT;
        Bukkit.broadcastMessage(ChatColor.RED + "[Fiery Footwork] " + p.getName() + " joined the queue ("
                + queue.size() + "/" + MAX + "). Type /fiery to join!");
    }

    private void leave(Player p) {
        UUID id = p.getUniqueId();
        boolean queued = queue.remove(id);
        if (!players.remove(id)) {
            if (queued && p.isOnline()) p.sendMessage("You left the queue.");
            return;
        }
        down.remove(id);
        if (bar != null) bar.removePlayer(p);
        if (!p.isDead()) inventories.restore(p);
        checkWin();
    }

    private void queueTick() {
        if (running) return;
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
                if (p != null) p.sendMessage(ChatColor.YELLOW + "Fiery Footwork starts in " + countdown + "...");
            }
        }
        countdown--;
    }

    // ---------- Game ----------

    private void start() {
        Location c = arena();
        if (c.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
            Bukkit.broadcastMessage(ChatColor.RED + "[Fiery Footwork] Difficulty is Peaceful, so Blazes cannot spawn.");
            queue.clear();
            return;
        }
        List<Player> list = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead() && !plugin.isBusy(id) && list.size() < MAX) list.add(p);
        }
        if (list.size() < MIN) return;
        reset();
        int i = 0;
        for (Player p : list) {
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
            p.setFireTicks(0);
            p.setFallDistance(0);
            double angle = 2 * Math.PI * i++ / list.size();
            p.teleport(c.clone().add(0.5 + Math.cos(angle) * 7, FLOOR + 1, 0.5 + Math.sin(angle) * 7));
        }
        running = true;
        round++;
        ticks = 0;
        nextShot = 60;
        bar = Bukkit.createBossBar("Fiery Footwork", BarColor.RED, BarStyle.SOLID);
        for (UUID id : players) bar.addPlayer(Bukkit.getPlayer(id));
        if (players.size() < MIN) {
            stop();
            return;
        }
        spawnBlazes();
    }

    private void spawnBlazes() {
        for (int[] pos : new int[][]{{15, 0}, {-15, 0}, {0, 15}, {0, -15}}) {
            Location at = arena().clone().add(pos[0] + 0.5, FLOOR + 4, pos[1] + 0.5);
            Blaze blaze = at.getWorld().spawn(at, Blaze.class, b -> {
                b.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
                b.setAI(false);
                b.setInvulnerable(true);
                b.setPersistent(false);
                b.setRemoveWhenFarAway(false);
            });
            if (blaze.isValid()) blazes.add(blaze);
        }
        if (blazes.isEmpty()) {
            say(ChatColor.RED + "Blaze failed to spawn (maybe blocked by another plugin). Game cancelled.");
            stop();
        }
    }

    private void gameTick() {
        if (!running) return;
        ticks++;
        int seconds = ticks / 20;
        if (--nextShot <= 0) {
            shoot();
            nextShot = Math.max(8, 30 - seconds / 6); // makin lama makin ngebut
        }
        if (ticks % 20 != 0) return;
        if (bar != null) bar.setTitle("Fiery Footwork | " + seconds + " sec | " + alive().size() + " players left");
        if (seconds >= 10) {
            // platform pelan-pelan kebakar sendiri, biar rondenya pasti selesai
            List<Block> wood = wood();
            Collections.shuffle(wood);
            int amount = 1 + seconds / 15;
            for (Block b : wood.subList(0, Math.min(amount, wood.size()))) ignite(b);
        }
        if (seconds >= TIME_LIMIT) {
            Bukkit.broadcastMessage(ChatColor.GOLD + "[Fiery Footwork] Time is up, it's a draw!");
            stop();
        }
    }

    private void shoot() {
        List<Player> targets = alive();
        blazes.removeIf(b -> !b.isValid());
        if (targets.isEmpty() || blazes.isEmpty()) return;
        Blaze blaze = blazes.get(random.nextInt(blazes.size()));
        Player target = targets.get(random.nextInt(targets.size()));
        Location from = blaze.getEyeLocation();
        Vector aim = target.getLocation().add(random.nextDouble() * 3 - 1.5, 0, random.nextDouble() * 3 - 1.5)
                .toVector().subtract(from.toVector()).normalize();
        SmallFireball ball = from.getWorld().spawn(from.clone().add(aim.clone().multiply(1.2)), SmallFireball.class, f -> {
            f.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            f.setIsIncendiary(false);
            f.setPersistent(false);
            f.setShooter(blaze);
        });
        ball.setDirection(aim);
        ball.setVelocity(aim.clone().multiply(0.7));
        from.getWorld().playSound(from, Sound.ENTITY_BLAZE_SHOOT, 1.5f, 1f);
    }

    // ---------- Kebakar ----------

    private boolean isWood(Block b) {
        return Tag.PLANKS.isTagged(b.getType());
    }

    private List<Block> wood() {
        Location c = arena();
        List<Block> list = new ArrayList<>();
        for (int dx = -FLOOR_RADIUS; dx <= FLOOR_RADIUS; dx++) {
            for (int dz = -FLOOR_RADIUS; dz <= FLOOR_RADIUS; dz++) {
                Block b = c.getWorld().getBlockAt(c.getBlockX() + dx, c.getBlockY() + FLOOR, c.getBlockZ() + dz);
                if (isWood(b) && !burning.contains(b)) list.add(b);
            }
        }
        return list;
    }

    // api muncul dulu, 2 detik kemudian kayunya hilang
    private void ignite(Block b) {
        if (!isWood(b) || !burning.add(b)) return;
        Block above = b.getRelative(BlockFace.UP);
        if (above.isEmpty()) above.setType(Material.FIRE, false);
        int forRound = round;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!running || forRound != round) return;
            b.setType(Material.AIR, false);
            if (above.getType() == Material.FIRE) above.setType(Material.AIR, false);
            b.getWorld().spawnParticle(Particle.SMOKE, b.getLocation().add(0.5, 0.5, 0.5), 8, 0.3, 0.3, 0.3, 0.01);
        }, 40L);
    }

    private void burnAround(Block center) {
        ignite(center);
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            if (random.nextBoolean()) ignite(center.getRelative(face));
        }
    }

    // ---------- Selesai ----------

    private List<Player> alive() {
        List<Player> list = new ArrayList<>();
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !down.contains(id)) list.add(p);
        }
        return list;
    }

    private void fall(Player p) {
        down.add(p.getUniqueId());
        p.setGameMode(GameMode.SPECTATOR);
        p.setFireTicks(0);
        p.teleport(arena().clone().add(0.5, FLOOR + 10, 0.5));
        Bukkit.broadcastMessage(ChatColor.RED + "[Fiery Footwork] " + p.getName() + " fell!");
        checkWin();
    }

    private void checkWin() {
        if (!running) return;
        List<Player> left = alive();
        if (left.size() > 1) return;
        if (left.isEmpty()) {
            Bukkit.broadcastMessage(ChatColor.GOLD + "[Fiery Footwork] Nobody won!");
        } else {
            Player winner = left.get(0);
            plugin.won("fiery", List.of(winner.getUniqueId()));
            Bukkit.broadcastMessage(ChatColor.GOLD + "[Fiery Footwork] " + winner.getName() + " WINS!");
        }
        stop();
    }

    void stop() {
        boolean was = running;
        running = false;
        round++;
        if (bar != null) bar.removeAll();
        bar = null;
        List<UUID> ids = new ArrayList<>(players);
        players.clear();
        down.clear();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead()) inventories.restore(p);
        }
        blazes.forEach(Entity::remove);
        blazes.clear();
        if (was) reset();
    }

    private void say(String message) {
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(message);
        }
    }

    // ---------- Arena ----------

    private Location arena() {
        return plugin.getConfig().getLocation("fiery-arena");
    }

    private boolean inBox(Location l) {
        Location c = arena();
        return c != null && l.getWorld().equals(c.getWorld())
                && Math.abs(l.getBlockX() - c.getBlockX()) <= RADIUS
                && Math.abs(l.getBlockZ() - c.getBlockZ()) <= RADIUS
                && l.getBlockY() >= c.getBlockY() - 1 && l.getBlockY() <= c.getBlockY() + TOP;
    }

    private void buildArena(Player p) {
        World w = p.getWorld();
        if (arena() != null) {
            reset();
            p.sendMessage(ChatColor.GREEN + "Arena rebuilt at X " + arena().getBlockX() + " Z " + arena().getBlockZ() + ".");
            return;
        }
        if (w.getEnvironment() != World.Environment.NORMAL || p.getLocation().getY() > 90) {
            p.sendMessage(ChatColor.RED + "Run this from the ground (below Y 90) in the overworld.");
            return;
        }
        if (plugin.tooCloseToArena(p.getLocation(), RADIUS + 2)) {
            p.sendMessage(ChatColor.RED + "Terlalu deket sama arena mini game lain. Jalan menjauh first.");
            return;
        }
        int x = p.getLocation().getBlockX(), z = p.getLocation().getBlockZ();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                for (int dy = -1; dy <= TOP; dy++) {
                    if (!w.getBlockAt(x + dx, HEIGHT + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "There are blocks above this spot. Move somewhere else first.");
                        return;
                    }
                }
            }
        }
        plugin.getConfig().set("fiery-arena", new Location(w, x, HEIGHT, z));
        plugin.saveConfig();
        reset();
        p.sendMessage(ChatColor.GREEN + "Arena is ready! Players can now type /fiery or /minigames.");
    }

    // bangun ulang: kolam lava, platform kayu, dan tiang blaze
    private void reset() {
        Location c = arena();
        if (c == null) return;
        burning.clear();
        World w = c.getWorld();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                for (int dy = -1; dy <= TOP; dy++) {
                    Block b = w.getBlockAt(c.getBlockX() + dx, c.getBlockY() + dy, c.getBlockZ() + dz);
                    Material m = blockAt(dx, dy, dz);
                    if (b.getType() != m) b.setType(m, false);
                }
            }
        }
        for (Entity e : w.getNearbyEntities(c, RADIUS + 2, TOP + 2, RADIUS + 2)) {
            if (e.getPersistentDataContainer().has(key, PersistentDataType.BYTE) || e instanceof Item) e.remove();
        }
    }

    private Material blockAt(int x, int y, int z) {
        double d = Math.sqrt(x * x + z * z);
        // tiang tempat blaze melayang
        if ((Math.abs(x) == 17 && z == 0) || (Math.abs(z) == 17 && x == 0)) {
            if (y >= 0 && y <= FLOOR + 5) return y == FLOOR + 5 ? Material.GLOWSTONE : Material.NETHER_BRICKS;
        }
        if (d <= 18.5) {
            if (y == -1) return Material.BEDROCK;
            if (d > 17.5 && y <= 2) return Material.NETHER_BRICKS; // bibir kolam
            if (y == 0 && d <= 17.5) return Material.LAVA;
        }
        if (y == FLOOR && d <= FLOOR_RADIUS + 0.4) {
            if (d > 9) return Material.DARK_OAK_PLANKS;
            if (d > 5) return Material.SPRUCE_PLANKS;
            return Material.OAK_PLANKS;
        }
        return Material.AIR;
    }

    // ---------- Aturan ----------

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof SmallFireball ball)
                || !ball.getPersistentDataContainer().has(key, PersistentDataType.BYTE)) return;
        e.setCancelled(true);
        ball.remove();
        if (!running) return;
        if (e.getHitBlock() != null) {
            burnAround(e.getHitBlock());
        } else if (e.getHitEntity() instanceof Player p && players.contains(p.getUniqueId())
                && !down.contains(p.getUniqueId())) {
            p.setVelocity(ball.getVelocity().setY(0).normalize().multiply(0.6).setY(0.35));
            p.setFireTicks(80);
            burnAround(p.getLocation().subtract(0, 0.5, 0).getBlock());
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!players.contains(p.getUniqueId()) || e.getTo() == null) return;
        Location c = arena();
        if (down.contains(p.getUniqueId())) {
            if (!inBox(e.getTo())) e.setTo(c.clone().add(0.5, FLOOR + 10, 0.5));
        } else if (e.getTo().getY() < c.getY() + FLOOR - 3 || !inBox(e.getTo())) {
            fall(p);
        }
    }

    // pukulan antar pemain: cuma dorongan, darah gak berkurang
    @EventHandler
    public void onPunch(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        Player attacker = e.getPlayer();
        if (!players.contains(attacker.getUniqueId())) return;
        e.setCancelled(true);
        if (!running || down.contains(attacker.getUniqueId()) || !(e.getAttacked() instanceof Player victim)
                || !players.contains(victim.getUniqueId()) || down.contains(victim.getUniqueId())) return;
        long now = System.currentTimeMillis();
        if (now - lastHit.getOrDefault(victim.getUniqueId(), 0L) < 500) return;
        lastHit.put(victim.getUniqueId(), now);
        Vector push = attacker.getLocation().getDirection().setY(0);
        if (push.lengthSquared() < 0.01) return;
        victim.setVelocity(push.normalize().multiply(attacker.isSprinting() ? 0.85 : 0.55).setY(0.38));
        victim.playSound(victim.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 1f);
        attacker.playSound(victim.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 1f);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !players.contains(p.getUniqueId())
                || e.getCause() == EntityDamageEvent.DamageCause.KILL) return;
        boolean fire = e.getCause() == EntityDamageEvent.DamageCause.FIRE
                || e.getCause() == EntityDamageEvent.DamageCause.FIRE_TICK;
        if (!running || !fire || down.contains(p.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        e.setCancelled(false);
        if (e.getFinalDamage() >= p.getHealth()) { // hangus = gugur
            e.setCancelled(true);
            fall(p);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (!players.contains(e.getEntity().getUniqueId())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setKeepLevel(true);
        Player p = e.getEntity();
        Bukkit.getScheduler().runTask(plugin, () -> leave(p));
    }

    // kebakarnya diatur plugin, api bawaan gak boleh nyebar di arena
    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (inBox(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (inBox(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (inBox(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (inBox(e.getBlock().getLocation()) && !e.getPlayer().isOp()) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        leave(e.getPlayer());
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (players.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent e) {
        if (!players.contains(e.getPlayer().getUniqueId())) return;
        String cmd = e.getMessage().toLowerCase(Locale.ROOT);
        if (!cmd.equals("/fiery") && !cmd.startsWith("/fiery ")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "You are in a game. Use /fiery leave to exit.");
        }
    }
}
