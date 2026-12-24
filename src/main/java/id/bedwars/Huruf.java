package id.bedwars;

import org.bukkit.*;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;

import java.util.*;

/** Stand On The Letter: berdiri di block yang namanya diawali huruf yang disebut. */
class Huruf implements Listener {

    // lantai 7x7 petak, tiap petak 3x3 block
    private static final int TILES = 7, SIZE = 3, FULL = TILES * SIZE, HEIGHT = 100;
    private static final int MIN = 2, MAX = 8, WAIT = 15;

    private static final Material[] POOL = {
            Material.AMETHYST_BLOCK, Material.ANDESITE, Material.BRICKS, Material.BOOKSHELF, Material.BEDROCK,
            Material.COBBLESTONE, Material.CLAY, Material.COAL_BLOCK, Material.CRAFTING_TABLE,
            Material.DIRT, Material.DIAMOND_BLOCK, Material.DIORITE, Material.EMERALD_BLOCK, Material.END_STONE,
            Material.GLASS, Material.GOLD_BLOCK, Material.GRANITE, Material.GLOWSTONE,
            Material.HAY_BLOCK, Material.HONEYCOMB_BLOCK, Material.IRON_BLOCK, Material.LAPIS_BLOCK,
            Material.MELON, Material.MOSS_BLOCK, Material.NETHERRACK, Material.NOTE_BLOCK,
            Material.OBSIDIAN, Material.OAK_PLANKS, Material.PUMPKIN, Material.PRISMARINE,
            Material.QUARTZ_BLOCK, Material.REDSTONE_BLOCK, Material.STONE, Material.SANDSTONE,
            Material.SPONGE, Material.TNT, Material.TERRACOTTA};

    private final BedWars plugin;
    private final CrystalPvP inventories;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Random random = new Random();
    private final Material[][] floor = new Material[TILES][TILES];
    private boolean running, dropping;
    private int countdown = -1, round, timeLeft, roundTime;
    private char letter;
    private BossBar bar;

    Huruf(BedWars plugin, CrystalPvP inventories) {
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
            default -> p.sendMessage(ChatColor.YELLOW + "/huruf | /huruf leave | /huruf stop | /huruf buildarena");
        }
    }

    void join(Player p) {
        UUID id = p.getUniqueId();
        if (plugin.isBusy(id)) return;
        if (arena() == null) {
            p.sendMessage(ChatColor.RED + "The arena does not exist yet. An admin must run /huruf buildarena first.");
            return;
        }
        plugin.dequeueAll(id);
        if (queue.add(id)) countdown = queue.size() >= MAX ? 3 : WAIT;
        Bukkit.broadcastMessage(ChatColor.GREEN + "[Stand On The Letter] " + p.getName() + " joined the queue ("
                + queue.size() + "/" + MAX + "). Type /huruf to join!");
    }

    private void leave(Player p) {
        boolean queued = queue.remove(p.getUniqueId());
        if (!players.remove(p.getUniqueId())) {
            if (queued && p.isOnline()) p.sendMessage("You left the queue.");
            return;
        }
        out(p);
        checkWin();
    }

    // ---------- Game ----------

    private void tick() {
        if (!running) {
            tickQueue();
            return;
        }
        timeLeft--;
        if (dropping) {
            if (timeLeft <= 0) nextRound();
            return;
        }
        if (bar != null) {
            bar.setTitle("Letter " + letter + " | " + Math.max(0, timeLeft) + " sec");
            bar.setProgress(Math.max(0, Math.min(1, timeLeft / (double) roundTime)));
        }
        if (timeLeft <= 0) {
            drop();
        } else {
            showLetter();
        }
    }

    private void tickQueue() {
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
                if (p != null) p.sendMessage(ChatColor.YELLOW + "Stand On The Letter starts in " + countdown + "...");
            }
        }
        countdown--;
    }

    private void start() {
        List<Player> list = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead() && !plugin.isBusy(id) && list.size() < MAX) list.add(p);
        }
        if (list.size() < MIN) return;
        shuffleFloor((char) 0);
        bar = Bukkit.createBossBar("Get ready!", BarColor.GREEN, BarStyle.SOLID);
        Location c = arena();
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
            p.teleport(c.clone().add(FULL / 2.0 + Math.cos(angle) * 6, 1, FULL / 2.0 + Math.sin(angle) * 6));
            bar.addPlayer(p);
        }
        running = true;
        round = 0;
        dropping = true;
        timeLeft = 3;
        if (players.size() < MIN) stop();
    }

    private void nextRound() {
        round++;
        dropping = false;
        roundTime = Math.max(4, 11 - round); // makin lama makin cepat
        timeLeft = roundTime;
        List<Material> pool = Arrays.asList(POOL);
        letter = pool.get(random.nextInt(pool.size())).name().charAt(0);
        shuffleFloor(letter);
        bar.setTitle("Letter " + letter + " | " + timeLeft + " sec");
        bar.setProgress(1);
        showLetter();
        forPlayers(p -> p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f));
    }

    private void showLetter() {
        forPlayers(p -> p.sendTitle(ChatColor.YELLOW + "" + ChatColor.BOLD + letter,
                "Stand on a block starting with " + letter + " (" + timeLeft + ")", 0, 25, 0));
    }

    private void drop() {
        dropping = true;
        timeLeft = 3;
        for (int x = 0; x < TILES; x++) {
            for (int z = 0; z < TILES; z++) {
                if (floor[x][z].name().charAt(0) != letter) setTile(x, z, Material.AIR);
            }
        }
        forPlayers(p -> p.playSound(p.getLocation(), Sound.BLOCK_PISTON_CONTRACT, 1f, 0.8f));
    }

    // acak lantai. kalau ada huruf target, minimal 3 petak cocok
    private void shuffleFloor(char target) {
        for (int x = 0; x < TILES; x++) {
            for (int z = 0; z < TILES; z++) floor[x][z] = POOL[random.nextInt(POOL.length)];
        }
        if (target != 0) {
            List<Material> matching = Arrays.stream(POOL).filter(m -> m.name().charAt(0) == target).toList();
            List<Integer> cells = new ArrayList<>();
            for (int i = 0; i < TILES * TILES; i++) cells.add(i);
            Collections.shuffle(cells);
            for (int i = 0; i < 3; i++) {
                floor[cells.get(i) / TILES][cells.get(i) % TILES] = matching.get(random.nextInt(matching.size()));
            }
        }
        for (int x = 0; x < TILES; x++) {
            for (int z = 0; z < TILES; z++) setTile(x, z, floor[x][z]);
        }
    }

    private void setTile(int tx, int tz, Material material) {
        Location c = arena();
        for (int dx = 0; dx < SIZE; dx++) {
            for (int dz = 0; dz < SIZE; dz++) {
                c.getWorld().getBlockAt(c.getBlockX() + tx * SIZE + dx, c.getBlockY(), c.getBlockZ() + tz * SIZE + dz)
                        .setType(material, false);
            }
        }
    }

    private void out(Player p) {
        if (bar != null) bar.removePlayer(p);
        p.sendTitle("", "", 0, 1, 0);
        if (!p.isDead()) inventories.restore(p);
        Bukkit.broadcastMessage(ChatColor.GREEN + "[Stand On The Letter] " + p.getName() + " fell!");
    }

    private void checkWin() {
        if (!running || players.size() > 1) return;
        plugin.won("huruf", players);
        for (UUID id : players) {
            Player winner = Bukkit.getPlayer(id);
            if (winner != null) {
                Bukkit.broadcastMessage(ChatColor.GOLD + "[Stand On The Letter] " + winner.getName() + " WINS!");
            }
        }
        stop();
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
        if (was) shuffleFloor((char) 0);
    }

    private void forPlayers(java.util.function.Consumer<Player> action) {
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) action.accept(p);
        }
    }

    // ---------- Arena ----------

    private Location arena() {
        return plugin.getConfig().getLocation("huruf-arena");
    }

    private void buildArena(Player p) {
        World w = p.getWorld();
        Location old = arena();
        if (w.getEnvironment() != World.Environment.NORMAL || p.getLocation().getY() > 90) {
            p.sendMessage(ChatColor.RED + "Run this from the ground (below Y 90) in the overworld.");
            return;
        }
        if (old != null) {
            shuffleFloor((char) 0);
            p.sendMessage(ChatColor.GREEN + "Arena rebuilt at X " + old.getBlockX() + " Z " + old.getBlockZ() + ".");
            return;
        }
        if (plugin.tooCloseToArena(p.getLocation(), FULL)) {
            p.sendMessage(ChatColor.RED + "Terlalu deket sama arena mini game lain. Jalan menjauh first.");
            return;
        }
        int x = p.getLocation().getBlockX(), z = p.getLocation().getBlockZ();
        for (int dx = -2; dx <= FULL + 2; dx++) {
            for (int dz = -2; dz <= FULL + 2; dz++) {
                for (int dy = -6; dy <= 6; dy++) {
                    if (!w.getBlockAt(x + dx, HEIGHT + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "There are blocks above this spot. Move somewhere else first.");
                        return;
                    }
                }
            }
        }
        plugin.getConfig().set("huruf-arena", new Location(w, x, HEIGHT, z));
        plugin.saveConfig();
        shuffleFloor((char) 0);
        p.sendMessage(ChatColor.GREEN + "Arena is ready! Players can now type /huruf or /minigames.");
    }

    // ---------- Aturan ----------

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (players.contains(p.getUniqueId()) && e.getTo() != null && e.getTo().getY() < arena().getY() - 4) {
            leave(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && players.contains(p.getUniqueId())
                && e.getCause() != EntityDamageEvent.DamageCause.KILL) {
            e.setCancelled(true);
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

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        leave(e.getPlayer());
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (players.contains(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent e) {
        if (!players.contains(e.getPlayer().getUniqueId())) return;
        String cmd = e.getMessage().toLowerCase(Locale.ROOT);
        if (!cmd.equals("/huruf") && !cmd.startsWith("/huruf ")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "You are in a game. Use /huruf leave to exit.");
        }
    }
}
