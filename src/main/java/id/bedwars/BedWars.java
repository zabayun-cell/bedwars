package id.bedwars;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Bed;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class BedWars extends JavaPlugin implements Listener {

    enum Team {
        RED(ChatColor.RED, Color.RED), BLUE(ChatColor.BLUE, Color.BLUE),
        GREEN(ChatColor.GREEN, Color.LIME), YELLOW(ChatColor.YELLOW, Color.YELLOW);

        final ChatColor chat;
        final Color armor;

        Team(ChatColor chat, Color armor) {
            this.chat = chat;
            this.armor = armor;
        }

        Material wool() {
            return Material.valueOf(name() + "_WOOL");
        }
    }

    record Saved(ItemStack[] items, Location location, GameMode mode) {}

    record Offer(Material item, int amount, Material currency, int price) {}

    static class ShopHolder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    // null material = wool warna tim
    private final List<Offer> offers = List.of(
            new Offer(null, 16, Material.IRON_INGOT, 4),
            new Offer(Material.OAK_PLANKS, 16, Material.GOLD_INGOT, 4),
            new Offer(Material.END_STONE, 12, Material.IRON_INGOT, 24),
            new Offer(Material.STONE_SWORD, 1, Material.IRON_INGOT, 10),
            new Offer(Material.IRON_SWORD, 1, Material.GOLD_INGOT, 7),
            new Offer(Material.DIAMOND_SWORD, 1, Material.DIAMOND, 4),
            new Offer(Material.IRON_CHESTPLATE, 1, Material.GOLD_INGOT, 12),
            new Offer(Material.SHEARS, 1, Material.IRON_INGOT, 20),
            new Offer(Material.WOODEN_PICKAXE, 1, Material.IRON_INGOT, 10),
            new Offer(Material.WOODEN_AXE, 1, Material.IRON_INGOT, 10),
            new Offer(Material.GOLDEN_APPLE, 1, Material.GOLD_INGOT, 3));

    static class MenuHolder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final int ARENA_VERSION = 5;
    private final Map<UUID, Inventory> stashes = new HashMap<>();
    static class GamesHolder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private CrystalPvP cpvp;
    private Kejar kejar;
    private Npc npc;
    private Pillar pof;
    private Huruf huruf;
    private Lomba lomba;
    private Tv tv;
    private AntiStack antiStack;
    private Boss boss;
    private Fiery fiery;
    private Leaderboard leaderboard;
    private ServerEvents events;
    private Bansos bansos;
    private FlyLimit flyLimit;
    private Welcome welcome;
    private final Set<UUID> soloQueue = new LinkedHashSet<>();
    private final Set<UUID> teamQueue = new LinkedHashSet<>();
    private int countdown = -1;
    private boolean countdownSolo;
    private final Map<UUID, Team> players = new LinkedHashMap<>();
    private final Map<UUID, Saved> saved = new HashMap<>();
    private final Set<UUID> eliminated = new HashSet<>();
    private final Set<UUID> respawning = new HashSet<>();
    private final Set<Team> aliveBeds = new HashSet<>();
    private final Set<Location> placed = new HashSet<>();
    private final Map<Location, BlockData> bedBackup = new HashMap<>();
    private boolean running;
    private int seconds;
    private NamespacedKey shopKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        cpvp = new CrystalPvP(this);
        cpvp.enable();
        kejar = new Kejar(this, cpvp);
        kejar.enable();
        pof = new Pillar(this, cpvp);
        pof.enable();
        huruf = new Huruf(this, cpvp);
        huruf.enable();
        lomba = new Lomba(this, cpvp);
        lomba.enable();
        tv = new Tv(this);
        tv.enable();
        antiStack = new AntiStack(this);
        antiStack.enable();
        boss = new Boss(this, cpvp);
        boss.enable();
        fiery = new Fiery(this, cpvp);
        fiery.enable();
        leaderboard = new Leaderboard(this);
        events = new ServerEvents(this);
        events.enable();
        bansos = new Bansos(this);
        bansos.enable();
        welcome = new Welcome(this);
        welcome.enable();
        chip = new Chip(this);
        chip.enable();
        items = new Items(this);
        items.enable();
        gacha = new Gacha(this, chip, items);
        gacha.enable();
        new Heads(this).enable();
        npc = new Npc(this);
        getServer().getPluginManager().registerEvents(npc, this);
        shopKey = new NamespacedKey(this, "shop");
        getServer().getPluginManager().registerEvents(this, this);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickQueue();
                tickGenerators();
            }
        }.runTaskTimer(this, 20L, 20L);
        flyLimit = new FlyLimit(this);
        getServer().getPluginManager().registerEvents(flyLimit, this);
        // /fly dari plugin lain dimatiin selama main mini game
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.getAllowFlight()) continue;
                if (!noFly(p)) {
                    flyLimit.tick(p, 2);
                    continue;
                }
                p.setFlying(false);
                p.setAllowFlight(false);
                p.setFallDistance(0f);
                p.sendMessage(ChatColor.RED + "You cannot fly during a mini game.");
            }
        }, 1L, 2L);
    }

    // penonton (spectator) tetap boleh terbang
    private boolean noFly(Player p) {
        GameMode mode = p.getGameMode();
        return (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE) && isBusy(p.getUniqueId());
    }

    @EventHandler
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        if (e.isFlying() && noFly(e.getPlayer())) e.setCancelled(true);
    }

    @Override
    public void onDisable() {
        if (gacha != null) gacha.disable();
        flyLimit.save();
        events.stop();
        boss.stop();
        fiery.stop();
        huruf.stop();
        lomba.stop();
        tv.disable();
        pof.stop();
        kejar.stop();
        cpvp.disable();
        endGame(null);
    }

    // ---------- Command & menu ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("chip")) {
            chip.chipCommand(sender, args);
            return true;
        }
        if (command.getName().equals("tukarkepala")) {
            chip.exchangeCommand(sender, args);
            return true;
        }
        if (command.getName().equals("gacha")) {
            if (sender instanceof Player gp) gacha.open(gp);
            else sender.sendMessage("Players only.");
            return true;
        }
        if (command.getName().equals("sambutan")) {
            welcome.command(sender, args);
            return true;
        }
        if (command.getName().equals("bansos")) {
            bansos.command(sender, args);
            return true;
        }
        if (command.getName().equals("event")) {
            events.command(sender, args);
            return true;
        }
        if (command.getName().equals("leaderboard")) {
            leaderboard.command(sender, args);
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("This command is for players only.");
            return true;
        }
        if (command.getName().equals("tv")) {
            tv.command(p, args);
            return true;
        }
        if (command.getName().equals("npc")) {
            npc.command(p, args);
            return true;
        }
        if (command.getName().equals("fiery")) {
            fiery.command(p, args);
            return true;
        }
        if (fiery.isPlaying(p.getUniqueId())) return true;
        if (command.getName().equals("boss")) {
            boss.command(p, args);
            return true;
        }
        if (boss.isPlaying(p.getUniqueId())) return true;
        if (command.getName().equals("huruf")) {
            huruf.command(p, args);
            return true;
        }
        if (huruf.isPlaying(p.getUniqueId())) return true;
        if (command.getName().equals("lomba")) {
            lomba.command(p, args);
            return true;
        }
        if (lomba.isPlaying(p.getUniqueId())) return true;
        if (command.getName().equals("pof")) {
            pof.command(p, args);
            return true;
        }
        if (pof.isPlaying(p.getUniqueId())) return true;
        if (command.getName().equals("kejar")) {
            kejar.command(p, args);
            return true;
        }
        if (kejar.isPlaying(p.getUniqueId())) return true;
        if (command.getName().equals("cpvp")) {
            cpvp.command(p, args);
            return true;
        }
        if (cpvp.isFighting(p.getUniqueId())) return true;
        if (command.getName().equals("minigames")) {
            openGames(p);
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "" -> openMenu(p);
            case "leave" -> leave(p);
            case "stop", "buildarena" -> {
                if (!p.hasPermission("bedwars.admin")) {
                    p.sendMessage(ChatColor.RED + "Admins only.");
                } else if (sub.equals("stop")) {
                    endGame(null);
                    soloQueue.clear();
                    teamQueue.clear();
                    countdown = -1;
                    p.sendMessage("Game and queues stopped.");
                } else if (running) {
                    p.sendMessage(ChatColor.RED + "A game is already running.");
                } else {
                    buildArena(p);
                }
            }
            default -> p.sendMessage(ChatColor.YELLOW + "/bedwars | /bedwars leave | /bedwars stop | /bedwars buildarena");
        }
        return true;
    }

    void dequeueAll(UUID id) {
        dequeue(id);
        cpvp.dequeue(id);
        dequeueKejar(id);
    }

    void dequeueKejar(UUID id) {
        kejar.dequeue(id);
        pof.dequeue(id);
        huruf.dequeue(id);
        lomba.dequeue(id);
        boss.dequeue(id);
        fiery.dequeue(id);
    }

    boolean isTagging(UUID id) {
        return kejar.isPlaying(id) || pof.isPlaying(id) || huruf.isPlaying(id) || lomba.isPlaying(id) || boss.isPlaying(id) || fiery.isPlaying(id);
    }

    Chip chip;
    Items items;
    Gacha gacha;

    boolean isBusy(UUID id) {
        return isPlaying(id) || cpvp.isFighting(id) || isTagging(id);
    }

    boolean isPlaying(UUID id) {
        return players.containsKey(id);
    }

    void dequeue(UUID id) {
        soloQueue.remove(id);
        teamQueue.remove(id);
    }

    private void openGames(Player p) {
        if (isPlaying(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "You are in a game. Use /bedwars leave to quit.");
            return;
        }
        GamesHolder holder = new GamesHolder();
        Inventory menu = Bukkit.createInventory(holder, 45, ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + "LAPINDO MINI GAMES");
        holder.inventory = menu;

        for (int slot = 0; slot < 45; slot++) {
            boolean border = slot < 9 || slot >= 36 || slot % 9 == 0 || slot % 9 == 8;
            Material pane = !border ? Material.BLACK_STAINED_GLASS_PANE
                    : slot % 2 == 0 ? Material.PURPLE_STAINED_GLASS_PANE : Material.MAGENTA_STAINED_GLASS_PANE;
            menu.setItem(slot, icon(pane, " "));
        }
        menu.setItem(4, glow(Material.NETHER_STAR, ChatColor.YELLOW + "" + ChatColor.BOLD + "CHOOSE A GAME",
                "Click a game to join its queue", "See the champions: /leaderboard <game>"));

        menu.setItem(10, game(Material.RED_BED, ChatColor.RED, "BED WARS", "Protect your bed, destroy your enemies' beds",
                "2-8 players", soloQueue.size() + teamQueue.size(), running));
        menu.setItem(12, game(Material.END_CRYSTAL, ChatColor.LIGHT_PURPLE, "CRYSTAL PVP", "Crystal duels, 1v1 or FFA",
                "2-8 players", cpvp.queued(), cpvp.isRunning()));
        menu.setItem(14, game(Material.LEAD, ChatColor.AQUA, "TAG", "Do not be the cat when time runs out",
                "2-5 players", kejar.queued(), kejar.isRunning()));
        menu.setItem(16, game(Material.FIRE_CHARGE, ChatColor.RED, "FIERY FOOTWORK", "Dodge the Blaze shots, do not fall",
                "2-5 players", fiery.queued(), fiery.isRunning()));
        menu.setItem(20, game(Material.BEDROCK, ChatColor.GOLD, "PILLAR OF FORTUNE", "Random item every 5 seconds",
                "2-8 players", pof.queued(), pof.isRunning()));
        menu.setItem(22, game(Material.OAK_SIGN, ChatColor.GREEN, "STAND ON THE LETTER", "Find the block that matches the letter",
                "2-8 players", huruf.queued(), huruf.isRunning()));
        menu.setItem(24, game(Material.MUD, ChatColor.YELLOW, "MUD KING", "Team up against the mud boss",
                "1-5 players", boss.queued(), boss.isRunning()));

        menu.setItem(31, game(Material.PAINTING, ChatColor.LIGHT_PURPLE, "BUILD BATTLE", "Build to the theme and rate each other",
                "2-8 players", lomba.queued(), lomba.isRunning()));

        menu.setItem(39, icon(Material.HOPPER, ChatColor.RED + "Leave queue"));
        menu.setItem(41, icon(Material.BARRIER, ChatColor.RED + "Close"));
        p.openInventory(menu);
    }

    private ItemStack glow(Material material, String name, String... lore) {
        ItemStack item = icon(material, name, lore);
        ItemMeta meta = item.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack game(Material material, ChatColor color, String name, String about, String size,
                           int queue, boolean busy) {
        return glow(material, color + "" + ChatColor.BOLD + name, about, size, "Queue: " + queue,
                busy ? ChatColor.RED + "In progress" : ChatColor.GREEN + "Arena free",
                ChatColor.YELLOW + "Click to play");
    }

    private void gamesClick(Player p, int slot) {
        Runnable action = switch (slot) {
            case 10 -> () -> openMenu(p);
            case 12 -> () -> cpvp.openMenu(p);
            case 14 -> () -> closeThen(p, () -> kejar.join(p));
            case 16 -> () -> closeThen(p, () -> fiery.join(p));
            case 20 -> () -> closeThen(p, () -> pof.join(p));
            case 22 -> () -> closeThen(p, () -> huruf.join(p));
            case 24 -> () -> closeThen(p, () -> boss.join(p));
            case 31 -> () -> closeThen(p, () -> lomba.join(p));
            case 39 -> () -> closeThen(p, () -> {
                dequeueAll(p.getUniqueId());
                p.sendMessage("You left the queue.");
            });
            case 41 -> p::closeInventory;
            default -> null;
        };
        if (action != null) openLater(p, action);
    }

    private void closeThen(Player p, Runnable action) {
        p.closeInventory();
        action.run();
    }

    private void openMenu(Player p) {
        if (players.containsKey(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "You are in a game. Use /bedwars leave to quit.");
            return;
        }
        MenuHolder holder = new MenuHolder();
        holder.inventory = Bukkit.createInventory(holder, 9, "Bed Wars");
        String status = running ? "Arena in use" : "Arena free";
        holder.inventory.setItem(2, icon(Material.IRON_SWORD, ChatColor.GREEN + "SOLO",
                "Free for all, 2-4 players", "Queue: " + soloQueue.size(), status));
        holder.inventory.setItem(4, icon(Material.SHIELD, ChatColor.AQUA + "TEAM",
                "Red vs Blue, up to 4 vs 4", "Starts with at least 4 players", "Queue: " + teamQueue.size()));
        holder.inventory.setItem(6, icon(Material.BARRIER, ChatColor.RED + "Leave queue"));
        p.openInventory(holder.inventory);
    }

    private ItemStack icon(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.stream(lore).map(l -> ChatColor.GRAY + l).toList());
        item.setItemMeta(meta);
        return item;
    }

    private void menuClick(Player p, int slot) {
        if (slot != 2 && slot != 4 && slot != 6) return;
        p.closeInventory();
        if (players.containsKey(p.getUniqueId())) return;
        if (cpvp.isFighting(p.getUniqueId())) return;
        soloQueue.remove(p.getUniqueId());
        teamQueue.remove(p.getUniqueId());
        if (slot == 6) {
            p.sendMessage("You left the queue.");
            return;
        }
        if (getConfig().getInt("arena-version") != ARENA_VERSION) {
            p.sendMessage(ChatColor.RED + "The arena does not exist yet. An admin must run /bedwars buildarena first.");
            return;
        }
        Set<UUID> queue = slot == 2 ? soloQueue : teamQueue;
        cpvp.dequeue(p.getUniqueId());
        dequeueKejar(p.getUniqueId());
        queue.add(p.getUniqueId());
        Bukkit.broadcastMessage(ChatColor.GOLD + "[BedWars] " + p.getName() + " is looking for opponents: "
                + (slot == 2 ? "SOLO" : "TEAM") + " (" + queue.size() + "). Type /bedwars to join!");
    }

    private void leave(Player p) {
        UUID id = p.getUniqueId();
        boolean queued = soloQueue.remove(id);
        queued |= teamQueue.remove(id);
        if (!players.containsKey(id)) {
            if (queued && p.isOnline()) p.sendMessage("You left the queue.");
            return;
        }
        players.remove(id);
        eliminated.remove(id);
        respawning.remove(id);
        restore(p);
        broadcast(p.getName() + " left.");
        checkWin();
    }

    private void spawnShop(Location at) {
        Villager v = at.getWorld().spawn(at, Villager.class);
        v.setAI(false);
        v.setInvulnerable(true);
        v.setRemoveWhenFarAway(false);
        v.setCustomName(ChatColor.GOLD + "SHOP");
        v.setCustomNameVisible(true);
        v.getPersistentDataContainer().set(shopKey, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
    }

    // ---------- Arena otomatis ----------

    private static final int RADIUS = 62, LOW = -26, HIGH = 26;

    private void buildArena(Player p) {
        World w = p.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) {
            p.sendMessage(ChatColor.RED + "Run this in the overworld.");
            return;
        }
        // dari atas bisa jatuh pas arena dibongkar
        if (p.getLocation().getY() > 160) {
            p.sendMessage(ChatColor.RED + "Get down to the ground first, then run this again.");
            return;
        }
        // arena lama (versi mana pun) dibongkar dan dibangun ulang di tempat yang sama
        Location old = getConfig().getLocation("arena");
        int version = getConfig().getInt("arena-version");
        int[] oldBox = version == ARENA_VERSION ? new int[]{RADIUS, LOW, HIGH, RADIUS}
                : version == 4 ? new int[]{62, -10, 26, 62}
                : version == 3 ? new int[]{48, -10, 26, 48} : new int[]{40, -7, 22, 9};
        if (old != null && (old.getWorld() != w
                || Math.abs(p.getLocation().getX() - old.getX()) > 80
                || Math.abs(p.getLocation().getZ() - old.getZ()) > 80)) {
            p.sendMessage(ChatColor.RED + "The old arena is at X " + old.getBlockX() + " Z " + old.getBlockZ() + ". Go there first.");
            return;
        }
        int x = old != null ? old.getBlockX() : p.getLocation().getBlockX();
        int z = old != null ? old.getBlockZ() : p.getLocation().getBlockZ();
        int y = 180;

        // jangan sampai nimpa bangunan orang
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dy = LOW; dy <= HIGH; dy++) {
                for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                    boolean ours = old != null && Math.abs(dx) <= oldBox[0]
                            && dy >= oldBox[1] && dy <= oldBox[2] && Math.abs(dz) <= oldBox[3];
                    if (!ours && !w.getBlockAt(x + dx, y + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "The area above here is occupied by other blocks. Move far away first.");
                        return;
                    }
                }
            }
        }
        if (old != null) clearArena(w, x, y, z, oldBox);

        getConfig().set("lobby", null);
        getConfig().set("teams", null);
        getConfig().set("generators", null);
        getConfig().set("arena", new Location(w, x, y, z));
        getConfig().set("arena-version", ARENA_VERSION);
        center(w, x, y, z);
        base(w, x, y, z, Team.RED, BlockFace.WEST);
        base(w, x, y, z, Team.BLUE, BlockFace.EAST);
        base(w, x, y, z, Team.GREEN, BlockFace.NORTH);
        base(w, x, y, z, Team.YELLOW, BlockFace.SOUTH);
        saveConfig();
        p.sendMessage(ChatColor.GREEN + "Arena ready! Players can now type /bedwars.");
    }

    private void clearArena(World w, int x, int y, int z, int[] box) {
        Location middle = new Location(w, x, y + 8, z);
        for (Entity e : w.getNearbyEntities(middle, box[0] + 2, 40, box[3] + 2)) {
            if (e instanceof Item || e.getPersistentDataContainer()
                    .has(shopKey, org.bukkit.persistence.PersistentDataType.BYTE)) {
                e.remove();
            }
        }
        for (int dx = -box[0]; dx <= box[0]; dx++) {
            for (int dy = box[1]; dy <= box[2]; dy++) {
                for (int dz = -box[3]; dz <= box[3]; dz++) {
                    Block b = w.getBlockAt(x + dx, y + dy, z + dz);
                    if (!b.isEmpty()) b.setType(Material.AIR, false);
                }
            }
        }
    }

    private void set(World w, int x, int y, int z, Material material) {
        w.getBlockAt(x, y, z).setType(material, false);
    }

    private static final Material[] CLIFF = {Material.YELLOW_TERRACOTTA, Material.YELLOW_TERRACOTTA,
            Material.ORANGE_TERRACOTTA, Material.SANDSTONE, Material.WHITE_TERRACOTTA};

    // tebing batu kecil, puncaknya putih
    private void rock(World w, int x, int y, int z, int height) {
        Random random = new Random(x * 17L + z * 31L);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int h = height - (Math.abs(dx) + Math.abs(dz)) - random.nextInt(2);
                for (int dy = 1; dy <= h; dy++) {
                    set(w, x + dx, y + dy, z + dz, dy == h ? Material.SMOOTH_QUARTZ : CLIFF[random.nextInt(CLIFF.length)]);
                }
            }
        }
    }

    // ---------- Pulau melayang: atas rumput, bawah kerucut batu, sulur menjuntai, pohon cemara ----------

    private static final double TAU = Math.PI * 2;
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
    private static final Material[] FLOWERS = {Material.DANDELION, Material.POPPY, Material.CORNFLOWER,
            Material.AZURE_BLUET, Material.PINK_TULIP, Material.OXEYE_DAISY};

    private void floatIsland(World w, int cx, int y, int cz, double radius, int depthMax, double hole, long seed, Material rim) {
        Random rnd = new Random(seed);
        double p1 = rnd.nextDouble() * TAU, p2 = rnd.nextDouble() * TAU;
        int span = (int) Math.ceil(radius * 1.2);
        for (int dx = -span; dx <= span; dx++) {
            for (int dz = -span; dz <= span; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d < hole) continue;
                double theta = Math.atan2(dz, dx);
                double reff = radius * (1 + 0.07 * Math.sin(3 * theta + p1) + 0.05 * Math.sin(5 * theta + p2));
                if (d > reff) continue;
                double n = d / reff;
                double h;
                if (hole > 0) {
                    double t = Math.min(1, Math.max(0, (d - hole) / Math.max(1, reff - hole)));
                    h = 3 + (depthMax - 3) * Math.pow(Math.sin(Math.PI * t), 1.1);
                } else {
                    h = 3 + (depthMax - 3) * Math.pow(1 - n, 1.35);
                }
                Random cr = new Random(seed * 31 + dx * 7919L + dz * 104729L);
                if (n > 0.2 && n < 0.8 && cr.nextInt(16) == 0) h += 2 + cr.nextInt(4);
                int height = (int) h;
                boolean edge = d > reff - 1.1;
                for (int k = 0; k <= height; k++) {
                    Material m;
                    if (k == 0) m = edge && rim != null ? rim : Material.GRASS_BLOCK;
                    else if (k <= 2) m = edge && cr.nextInt(3) == 0 ? Material.TERRACOTTA
                            : cr.nextInt(5) == 0 ? Material.COARSE_DIRT : Material.DIRT;
                    else if (k <= 3 && edge) m = Material.TERRACOTTA;
                    else {
                        double frac = (double) k / Math.max(1, height);
                        int r = cr.nextInt(100);
                        if (frac < 0.55) m = r < 50 ? Material.STONE : r < 75 ? Material.ANDESITE
                                : r < 90 ? Material.COBBLESTONE : Material.MOSSY_COBBLESTONE;
                        else m = r < 45 ? Material.DEEPSLATE : r < 75 ? Material.COBBLED_DEEPSLATE
                                : r < 90 ? Material.TUFF : Material.BLACKSTONE;
                    }
                    set(w, cx + dx, y - k, cz + dz, m);
                }
                if (edge) vines(w, cx + dx, y, cz + dz, cr);
            }
        }
    }

    // sulur menjuntai dari pinggir pulau
    private void vines(World w, int x, int y, int z, Random cr) {
        for (BlockFace f : SIDES) {
            if (cr.nextInt(5) != 0) continue;
            int nx = x + f.getModX(), nz = z + f.getModZ();
            if (!w.getBlockAt(nx, y - 1, nz).isEmpty()) continue;
            int len = 3 + cr.nextInt(8);
            MultipleFacing v = (MultipleFacing) Material.VINE.createBlockData();
            v.setFace(f.getOppositeFace(), true);
            for (int i = 1; i <= len; i++) {
                Block b = w.getBlockAt(nx, y - i, nz);
                if (!b.isEmpty()) break;
                b.setBlockData(v, false);
            }
        }
    }

    private void tree(World w, int x, int y, int z) {
        if (w.getBlockAt(x, y, z).getType() != Material.GRASS_BLOCK) return;
        w.generateTree(new Location(w, x, y + 1, z), new Random(x * 31L + z), TreeType.REDWOOD);
    }

    // rumput, pakis, dan bunga di atas pulau
    private void decorate(World w, int cx, int y, int cz, int span, long seed, java.util.function.BiPredicate<Integer, Integer> skip) {
        for (int dx = -span; dx <= span; dx++) {
            for (int dz = -span; dz <= span; dz++) {
                if (skip.test(dx, dz)) continue;
                Block top = w.getBlockAt(cx + dx, y, cz + dz);
                if (top.getType() != Material.GRASS_BLOCK || !w.getBlockAt(cx + dx, y + 1, cz + dz).isEmpty()) continue;
                Random cr = new Random(seed + dx * 6151L + dz * 3571L);
                int r = cr.nextInt(100);
                Material m = r < 12 ? Material.SHORT_GRASS : r < 16 ? Material.FERN
                        : r < 19 ? FLOWERS[cr.nextInt(FLOWERS.length)] : null;
                if (m != null) set(w, cx + dx, y + 1, cz + dz, m);
            }
        }
    }

    // pulau tengah: cincin dengan lubang di tengah
    private void center(World w, int x, int y, int z) {
        floatIsland(w, x, y, z, 14.3, 20, 4.5, x * 31L + z, null);
        for (int i = 0; i < 4; i++) {
            double angle = Math.PI / 4 + i * Math.PI / 2;
            tree(w, x + (int) Math.round(Math.cos(angle) * 11), y, z + (int) Math.round(Math.sin(angle) * 11));
        }
        decorate(w, x, y, z, 18, x * 17L + z, (dx, dz) -> false);
        smallIslands(w, x, y, z);
    }

    private void smallIslands(World w, int x, int y, int z) {
        int n = 0;
        // 4 pulau diamond di antara tim
        for (int dx = -30; dx <= 30; dx += 60) {
            for (int dz = -30; dz <= 30; dz += 60) {
                floatIsland(w, x + dx, y, z + dz, 5.5, 9, 0, (x + dx) * 31L + z + dz, null);
                set(w, x + dx, y, z + dz, Material.DIAMOND_BLOCK);
                getConfig().set("generators.diamond.d" + n++, new Location(w, x + dx + 0.5, y + 1, z + dz + 0.5));
                tree(w, x + dx + (dx > 0 ? 3 : -3), y, z + dz + (dz > 0 ? 3 : -3));
                decorate(w, x + dx, y, z + dz, 7, (x + dx) * 13L + z + dz, (ex, ez) -> Math.abs(ex) <= 1 && Math.abs(ez) <= 1);
            }
        }
        // pulau mungil buat batu loncatan
        for (int[] pos : new int[][]{{24, 52}, {-24, 52}, {24, -52}, {-24, -52}, {52, 24}, {52, -24}, {-52, 24}, {-52, -24}}) {
            floatIsland(w, x + pos[0], y, z + pos[1], 3.4, 5, 0, (x + pos[0]) * 31L + z + pos[1], null);
            set(w, x + pos[0], y + 1, z + pos[1], FLOWERS[Math.floorMod(pos[0] + pos[1], FLOWERS.length)]);
        }
    }

    // pulau tim. u = arah ke tengah, v = ke samping
    private void base(World w, int x, int y, int z, Team team, BlockFace side) {
        BlockFace toMid = side.getOppositeFace();
        int fx = toMid.getModX(), fz = toMid.getModZ();
        int cx = x + side.getModX() * 46, cz = z + side.getModZ() * 46;
        java.util.function.BiFunction<Integer, Integer, int[]> at =
                (u, v) -> new int[]{cx + u * fx - v * fz, cz + u * fz + v * fx};
        floatIsland(w, cx, y, cz, 13.3, 22, 0, cx * 31L + cz, Material.valueOf(team.name() + "_TERRACOTTA"));
        // jalan setapak dari rumah ke arah tengah
        for (int u = 0; u <= 13; u++) {
            for (int v = -1; v <= 1; v++) {
                int[] c = at.apply(u, v);
                if (w.getBlockAt(c[0], y, c[1]).getType() == Material.GRASS_BLOCK) set(w, c[0], y, c[1], Material.DIRT_PATH);
            }
        }

        String path = "teams." + team.name();
        float yaw = fx > 0 ? -90f : fx < 0 ? 90f : fz > 0 ? 0f : 180f;
        int[] spawn = at.apply(-1, 0);
        getConfig().set(path + ".spawn", new Location(w, spawn[0] + 0.5, y + 1, spawn[1] + 0.5, yaw, 0f));

        // bed
        int[] bedPos = at.apply(6, 0);
        Block foot = w.getBlockAt(bedPos[0], y + 1, bedPos[1]);
        Material bedType = Material.valueOf(team.name() + "_BED");
        for (Bed.Part part : Bed.Part.values()) {
            Bed data = (Bed) bedType.createBlockData();
            data.setPart(part);
            data.setFacing(toMid);
            Block block = part == Bed.Part.FOOT ? foot : foot.getRelative(toMid);
            block.setBlockData(data, false);
        }
        getConfig().set(path + ".bed", foot.getLocation());

        // rumah base: generator, shop, ender chest. depannya terbuka ke arah tengah
        for (int u = -11; u <= -3; u++) {
            for (int v = -5; v <= 5; v++) {
                int[] c = at.apply(u, v);
                boolean sideWall = Math.abs(v) == 5, back = u == -11, front = u == -3;
                boolean corner = sideWall && (back || front);
                for (int dy = 1; dy <= 4; dy++) {
                    boolean window = sideWall && !corner && (dy == 2 || dy == 3) && u >= -8 && u <= -6;
                    boolean door = front && Math.abs(v) <= 2 && dy <= 3;
                    if (!(sideWall || back || front) || window || door) continue;
                    set(w, c[0], y + dy, c[1], corner ? Material.STRIPPED_SPRUCE_LOG : Material.STONE_BRICKS);
                }
                set(w, c[0], y + 5, c[1], sideWall || back || front ? team.wool() : Material.SPRUCE_PLANKS);
                if (u >= -10 && u <= -4 && Math.abs(v) <= 3) set(w, c[0], y + 6, c[1], team.wool());
            }
        }
        for (int v = -3; v <= 3; v += 6) {
            int[] lamp = at.apply(-7, v);
            set(w, lamp[0], y + 4, lamp[1], Material.SEA_LANTERN);
        }
        int[] g = at.apply(-9, 0);
        set(w, g[0], y, g[1], Material.IRON_BLOCK);
        Location gen = new Location(w, g[0] + 0.5, y + 1, g[1] + 0.5);
        getConfig().set("generators.iron." + team.name(), gen);
        getConfig().set("generators.gold." + team.name(), gen);

        int[] shop = at.apply(-6, -3);
        spawnShop(new Location(w, shop[0] + 0.5, y + 1, shop[1] + 0.5));
        int[] chest = at.apply(-6, 4);
        org.bukkit.block.data.Directional ender =
                (org.bukkit.block.data.Directional) Material.ENDER_CHEST.createBlockData();
        ender.setFacing(at.apply(0, -1)[0] > cx ? BlockFace.EAST : at.apply(0, -1)[0] < cx ? BlockFace.WEST
                : at.apply(0, -1)[1] > cz ? BlockFace.SOUTH : BlockFace.NORTH);
        w.getBlockAt(chest[0], y + 1, chest[1]).setBlockData(ender, false);

        // tebing hias dan bendera
        for (int[] pos : new int[][]{{3, 9}, {3, -9}, {-6, 9}, {-6, -9}}) {
            int[] c = at.apply(pos[0], pos[1]);
            tree(w, c[0], y, c[1]);
        }
        int[] flag = at.apply(-12, 0);
        for (int dy = 1; dy <= 10; dy++) set(w, flag[0], y + dy, flag[1], Material.OAK_FENCE);
        for (int v = 1; v <= 3; v++) {
            int[] c = at.apply(-12, v);
            set(w, c[0], y + 9, c[1], team.wool());
            set(w, c[0], y + 10, c[1], team.wool());
        }
        decorate(w, cx, y, cz, 15, cx * 17L + cz, (dx, dz) -> {
            int u = dx * fx + dz * fz, v = dz * fx - dx * fz;
            return (u >= -12 && u <= -2 && Math.abs(v) <= 6) || Math.abs(v) <= 1 || (u >= 4 && u <= 8 && Math.abs(v) <= 2);
        });
    }

    // ---------- Matchmaking ----------

    private void tickQueue() {
        if (running) return;
        if (countdown >= 0 && (countdownSolo ? soloQueue.size() < 2 : teamQueue.size() < 4)) {
            countdown = -1;
            Bukkit.broadcastMessage(ChatColor.RED + "[BedWars] Not enough players, countdown cancelled.");
        }
        if (countdown < 0) {
            if (soloQueue.size() >= 2) countdownSolo = true;
            else if (teamQueue.size() >= 4) countdownSolo = false;
            else return;
            countdown = 30;
        }
        Set<UUID> queue = countdownSolo ? soloQueue : teamQueue;
        int max = countdownSolo ? 4 : 8;
        if (queue.size() >= max && countdown > 5) countdown = 5;
        if (countdown == 0) {
            countdown = -1;
            startGame(queue, max);
            return;
        }
        if (countdown == 30 || countdown == 20 || countdown == 10 || countdown <= 5) {
            for (UUID id : queue) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.sendMessage(ChatColor.YELLOW + "Game starts in " + countdown + " seconds...");
            }
        }
        countdown--;
    }

    private void startGame(Set<UUID> queue, int max) {
        List<Player> list = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead() && !cpvp.isFighting(id) && !isTagging(id) && list.size() < max) list.add(p);
        }
        if (list.size() < (countdownSolo ? 2 : 4)) return;
        Collections.shuffle(list);
        int teams = countdownSolo ? list.size() : 2;
        running = true;
        seconds = 0;
        aliveBeds.clear();
        bedBackup.clear();
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i);
            Team team = Team.values()[i % teams];
            UUID id = p.getUniqueId();
            soloQueue.remove(id);
            teamQueue.remove(id);
            p.leaveVehicle();
            saved.put(id, new Saved(p.getInventory().getContents().clone(), p.getLocation(), p.getGameMode()));
            players.put(id, team);
            aliveBeds.add(team);
            spawnPlayer(p);
            p.sendMessage("You are on team " + team.chat + team.name());
        }
        for (Team t : aliveBeds) {
            for (Block b : bedBlocks(bedOf(t).getBlock())) {
                bedBackup.put(b.getLocation(), b.getBlockData().clone());
            }
        }
        broadcast(ChatColor.GREEN + "Game started!");
    }

    void won(String game, Collection<UUID> winners) {
        leaderboard.win(game, winners);
    }

    private void endGame(Team winner) {
        if (winner != null && running) {
            won("bw", players.entrySet().stream()
                    .filter(entry -> entry.getValue() == winner).map(Map.Entry::getKey).toList());
        }
        if (winner != null) {
            Bukkit.broadcastMessage(winner.chat + "Team " + winner.name() + " won Bed Wars!");
        }
        if (running) {
            placed.forEach(l -> l.getBlock().setType(Material.AIR, false));
            bedBackup.forEach((l, data) -> l.getBlock().setBlockData(data, false));
            for (Location l : generatorLocations()) {
                l.getWorld().getNearbyEntities(l, 3, 3, 3).stream()
                        .filter(e -> e instanceof Item).forEach(Entity::remove);
            }
        }
        running = false;
        placed.clear();
        bedBackup.clear();
        aliveBeds.clear();
        stashes.clear();
        eliminated.clear();
        respawning.clear();
        List<UUID> ids = new ArrayList<>(players.keySet());
        players.clear();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) restore(p);
        }
    }

    private void checkWin() {
        if (!running) return;
        Set<Team> left = new HashSet<>();
        players.forEach((id, team) -> {
            if (!eliminated.contains(id)) left.add(team);
        });
        if (left.size() <= 1) {
            endGame(left.isEmpty() ? null : left.iterator().next());
        }
    }

    private void kill(Player p) {
        UUID id = p.getUniqueId();
        if (respawning.contains(id) || eliminated.contains(id)) return;
        Team team = players.get(id);
        Player killer = p.getKiller();
        for (ItemStack item : p.getInventory().getContents()) {
            if (item != null && killer != null && isCurrency(item.getType())) {
                killer.getInventory().addItem(item.clone());
            }
        }
        reset(p, GameMode.SPECTATOR);
        p.teleport(spawnOf(team).clone().add(0, 10, 0));
        if (!aliveBeds.contains(team)) {
            eliminated.add(id);
            broadcast(team.chat + p.getName() + " was eliminated!");
            checkWin();
            return;
        }
        respawning.add(id);
        p.sendMessage("Respawning in 5 seconds...");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (running && respawning.remove(id) && p.isOnline()) spawnPlayer(p);
        }, 100L);
    }

    private void spawnPlayer(Player p) {
        Team team = players.get(p.getUniqueId());
        reset(p, GameMode.SURVIVAL);
        p.teleport(spawnOf(team));
        p.getInventory().addItem(new ItemStack(Material.WOODEN_SWORD));
        p.getInventory().setHelmet(leather(Material.LEATHER_HELMET, team));
        p.getInventory().setChestplate(leather(Material.LEATHER_CHESTPLATE, team));
        p.getInventory().setLeggings(leather(Material.LEATHER_LEGGINGS, team));
        p.getInventory().setBoots(leather(Material.LEATHER_BOOTS, team));
    }

    private ItemStack leather(Material m, Team team) {
        ItemStack item = new ItemStack(m);
        LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        meta.setColor(team.armor);
        meta.setUnbreakable(true);
        item.setItemMeta(meta);
        return item;
    }

    private void reset(Player p, GameMode mode) {
        p.closeInventory();
        p.getInventory().clear();
        p.setGameMode(mode);
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
    }

    private void restore(Player p) {
        Saved s = saved.remove(p.getUniqueId());
        if (s == null) return;
        reset(p, s.mode());
        p.getInventory().setContents(s.items());
        p.teleport(s.location());
    }

    // ---------- Generator ----------

    private List<Location> generatorLocations() {
        List<Location> list = new ArrayList<>();
        for (String type : List.of("iron", "gold", "diamond")) {
            ConfigurationSection s = getConfig().getConfigurationSection("generators." + type);
            if (s != null) s.getKeys(false).forEach(k -> list.add(s.getLocation(k)));
        }
        return list;
    }

    private void tickGenerators() {
        if (!running) return;
        seconds++;
        drop("iron", Material.IRON_INGOT, 1, 48);
        drop("gold", Material.GOLD_INGOT, 8, 16);
        drop("diamond", Material.DIAMOND, 30, 4);
    }

    private void drop(String type, Material material, int every, int max) {
        ConfigurationSection s = getConfig().getConfigurationSection("generators." + type);
        if (s == null || seconds % every != 0) return;
        for (String key : s.getKeys(false)) {
            Location l = s.getLocation(key);
            int lying = l.getWorld().getNearbyEntities(l, 2, 2, 2).stream()
                    .filter(e -> e instanceof Item i && i.getItemStack().getType() == material)
                    .mapToInt(e -> ((Item) e).getItemStack().getAmount()).sum();
            if (lying < max) {
                l.getWorld().dropItem(l, new ItemStack(material)).setVelocity(new org.bukkit.util.Vector());
            }
        }
    }

    // ---------- Shop ----------

    @EventHandler
    public void onShopClick(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getPersistentDataContainer()
                .has(shopKey, org.bukkit.persistence.PersistentDataType.BYTE)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        Team team = players.get(p.getUniqueId());
        if (!running || team == null) return;
        ShopHolder holder = new ShopHolder();
        holder.inventory = Bukkit.createInventory(holder, 18, "Shop");
        for (int i = 0; i < offers.size(); i++) {
            Offer o = offers.get(i);
            ItemStack icon = new ItemStack(o.item() == null ? team.wool() : o.item(), o.amount());
            ItemMeta meta = icon.getItemMeta();
            meta.setLore(List.of(ChatColor.GRAY + "Price: " + o.price() + " " + o.currency().name()));
            icon.setItemMeta(meta);
            holder.inventory.setItem(i, icon);
        }
        p.openInventory(holder.inventory);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getInventory().getHolder() instanceof GamesHolder) {
            e.setCancelled(true);
            gamesClick(p, e.getRawSlot());
            return;
        }
        if (e.getInventory().getHolder() instanceof MenuHolder) {
            e.setCancelled(true);
            menuClick(p, e.getRawSlot());
            return;
        }
        if (!players.containsKey(p.getUniqueId())) return;
        if (e.getSlotType() == InventoryType.SlotType.ARMOR) {
            e.setCancelled(true);
            return;
        }
        if (!(e.getInventory().getHolder() instanceof ShopHolder)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        Team team = players.get(p.getUniqueId());
        if (slot < 0 || slot >= offers.size() || team == null) return;
        Offer o = offers.get(slot);
        if (!p.getInventory().containsAtLeast(new ItemStack(o.currency()), o.price())) {
            p.sendMessage(ChatColor.RED + "Not enough resources.");
            return;
        }
        p.getInventory().removeItem(new ItemStack(o.currency(), o.price()));
        ItemStack bought = new ItemStack(o.item() == null ? team.wool() : o.item(), o.amount());
        if (bought.getType() == Material.IRON_CHESTPLATE) {
            p.getInventory().setChestplate(bought);
        } else {
            p.getInventory().addItem(bought);
        }
    }

    @EventHandler
    public void onShopDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof ShopHolder
                || e.getInventory().getHolder() instanceof MenuHolder
                || e.getInventory().getHolder() instanceof GamesHolder) e.setCancelled(true);
    }

    // ender chest di game = peti sementara, ender chest asli SMP gak bisa diakses
    @EventHandler
    public void onEnderChest(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!players.containsKey(p.getUniqueId()) || e.getClickedBlock() == null
                || e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                || e.getClickedBlock().getType() != Material.ENDER_CHEST) return;
        e.setCancelled(true);
        if (p.getGameMode() != GameMode.SURVIVAL) return;
        p.openInventory(stashes.computeIfAbsent(p.getUniqueId(),
                id -> Bukkit.createInventory(null, 27, "Ender Chest (Bed Wars)")));
    }

    // ---------- Block & bed ----------

    private List<Block> bedBlocks(Block block) {
        if (!(block.getBlockData() instanceof Bed bed)) return List.of(block);
        Block other = block.getRelative(bed.getPart() == Bed.Part.FOOT
                ? bed.getFacing() : bed.getFacing().getOppositeFace());
        return List.of(block, other);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (running && players.containsKey(e.getPlayer().getUniqueId())) {
            placed.add(e.getBlock().getLocation());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!players.containsKey(p.getUniqueId())) return;
        Block block = e.getBlock();
        if (running && placed.remove(block.getLocation())) return;
        e.setCancelled(true);
        if (!running || !Tag.BEDS.isTagged(block.getType())) return;
        List<Block> parts = bedBlocks(block);
        for (Team t : new ArrayList<>(aliveBeds)) {
            Location bed = bedOf(t);
            if (parts.stream().noneMatch(b -> b.getLocation().equals(bed))) continue;
            if (players.get(p.getUniqueId()) == t) {
                p.sendMessage(ChatColor.RED + "That is your own team's bed!");
                return;
            }
            aliveBeds.remove(t);
            parts.forEach(b -> b.setType(Material.AIR, false));
            broadcast(t.chat + "Team " + t.name() + "'s bed was destroyed by " + p.getName() + "!");
        }
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        // cuma arena Bed Wars, ledakan di tempat lain gak diganggu
        if (running) e.blockList().removeIf(b -> inBedArena(b.getLocation()) && !placed.contains(b.getLocation()));
    }

    @EventHandler
    public void onBedEnter(PlayerBedEnterEvent e) {
        if (players.containsKey(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    // ---------- Player ----------

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !players.containsKey(p.getUniqueId())) return;
        if (!running) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent hit) {
            Entity source = hit.getDamager();
            if (source instanceof Projectile pr && pr.getShooter() instanceof Player shooter) source = shooter;
            if (source instanceof Player a && players.get(a.getUniqueId()) == players.get(p.getUniqueId())) {
                e.setCancelled(true);
                return;
            }
        }
        if (e.getFinalDamage() >= p.getHealth()) {
            e.setCancelled(true);
            kill(p);
        }
    }

    // jaga-jaga kalau mati lewat cara lain, misal /kill
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (players.containsKey(e.getEntity().getUniqueId())) e.getDrops().clear();
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (running && players.containsKey(p.getUniqueId())) {
            Bukkit.getScheduler().runTask(this, () -> kill(p));
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!running || !players.containsKey(p.getUniqueId()) || p.getGameMode() != GameMode.SURVIVAL) return;
        Team team = players.get(p.getUniqueId());
        if (e.getTo() != null && e.getTo().getY() < spawnOf(team).getY() - getConfig().getInt("void-depth", 30)) {
            kill(p);
        }
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (players.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (players.containsKey(e.getPlayer().getUniqueId())
                && !isCurrency(e.getItemDrop().getItemStack().getType())) e.setCancelled(true);
    }

    @EventHandler
    public void onCraft(CraftItemEvent e) {
        if (players.containsKey(e.getWhoClicked().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        leave(e.getPlayer());
    }

    // ---------- Util ----------

    // supaya arena baru gak numpuk (dan kehapus) oleh arena lain
    boolean tooCloseToArena(Location l, int radius) {
        String[] keys = {"arena", "cpvp-arena", "kejar-arena", "pof-arena", "huruf-arena", "boss-arena", "fiery-arena", "lomba-arena"};
        int[] radii = {RADIUS, 22, 17, 24, 24, 20, 21, 52};
        for (int i = 0; i < keys.length; i++) {
            Location c = getConfig().getLocation(keys[i]);
            if (c == null || !c.getWorld().equals(l.getWorld())) continue;
            // arena huruf disimpan sebagai pojok, bukan tengah
            double offset = keys[i].equals("huruf-arena") ? 10 : 0;
            int limit = radius + radii[i] + 4;
            if (Math.abs(l.getX() - c.getX() - offset) < limit && Math.abs(l.getZ() - c.getZ() - offset) < limit) return true;
        }
        return false;
    }

    private void openLater(Player p, Runnable open) {
        Bukkit.getScheduler().runTask(this, open);
    }

    private boolean inBedArena(Location l) {
        Location c = getConfig().getLocation("arena");
        return c != null && l.getWorld().equals(c.getWorld())
                && Math.abs(l.getBlockX() - c.getBlockX()) <= RADIUS
                && Math.abs(l.getBlockZ() - c.getBlockZ()) <= RADIUS
                && l.getBlockY() >= c.getBlockY() + LOW && l.getBlockY() <= c.getBlockY() + HIGH;
    }

    private boolean isCurrency(Material m) {
        return m == Material.IRON_INGOT || m == Material.GOLD_INGOT || m == Material.DIAMOND;
    }

    private Location spawnOf(Team t) {
        return getConfig().getLocation("teams." + t.name() + ".spawn");
    }

    // lokasi block, sudah bulat
    private Location bedOf(Team t) {
        return getConfig().getLocation("teams." + t.name() + ".bed");
    }

    private void broadcast(String message) {
        for (UUID id : players.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(message);
        }
    }
}
