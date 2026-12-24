package id.bedwars;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

import java.util.*;

/**
 * Lomba Build: tiap pemain dapat plot sendiri, bangun sesuai tema (5 menit),
 * lalu semua keliling dan saling kasih bintang 1-5. Rata-rata tertinggi menang.
 */
class Lomba implements Listener {

    static class Holder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private enum Phase { IDLE, BUILD, VOTE, RESULT }

    private record Score(UUID id, double average, int count) { }

    // 4 x 2 plot, tiap plot 21x21 (area bangun 19x19 di dalam bingkai)
    private static final int COLS = 4, ROWS = 2, PLOT = 21, GAP = 5, PITCH = PLOT + GAP;
    private static final int WIDTH = COLS * PITCH - GAP, DEPTH = ROWS * PITCH - GAP;
    private static final int HEIGHT = 120, MAXH = 32;
    private static final int MIN = 2, MAX = 8, WAIT = 30, VOTE_TIME = 15, RESULT_TIME = 12;

    private static final List<String> THEMES = List.of(
            "Space Station", "UFO", "Alien Planet", "Time Machine", "Underwater City", "Volcano",
            "Lost Civilization", "Wizard Tower", "Haunted House", "Robot Factory",
            "Burger", "Pizza", "Ice Cream", "Candy Shop", "Bakery", "Coffee Shop", "Supermarket",
            "Restaurant", "School", "Hospital",
            "Halloween", "Christmas", "Easter", "Winter Wonderland", "Summer Beach", "Birthday Party",
            "Valentine's Day", "New Year", "Haunted Forest", "Pumpkin Festival");

    // block yang gak boleh dipasang
    private static final Set<String> BANNED_BLOCKS = Set.of(
            "TNT", "LAVA", "FIRE", "SOUL_FIRE", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK",
            "STRUCTURE_BLOCK", "STRUCTURE_VOID", "JIGSAW", "BARRIER", "LIGHT", "SPAWNER", "TRIAL_SPAWNER", "VAULT",
            "END_PORTAL", "END_PORTAL_FRAME", "NETHER_PORTAL", "END_GATEWAY", "BEDROCK", "RESPAWN_ANCHOR");

    // item yang gak boleh dipakai (spawn mob, kendaraan, api, lempar, dll)
    private static final Set<String> BANNED_ITEMS = Set.of(
            "LAVA_BUCKET", "FLINT_AND_STEEL", "FIRE_CHARGE", "ENDER_PEARL", "ENDER_EYE", "CHORUS_FRUIT",
            "WIND_CHARGE", "TRIDENT", "BOW", "CROSSBOW", "SNOWBALL", "EGG", "EXPERIENCE_BOTTLE", "FIREWORK_ROCKET",
            "END_CRYSTAL", "ARMOR_STAND", "TNT_MINECART", "DEBUG_STICK", "SPLASH_POTION", "LINGERING_POTION",
            "POWDER_SNOW_BUCKET", "BONE_MEAL");

    private final BedWars plugin;
    private final CrystalPvP inventories;
    private final NamespacedKey key;
    private final Random random = new Random();
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Map<UUID, Integer> plotOf = new LinkedHashMap<>();
    private final List<UUID> order = new ArrayList<>();
    private final Map<UUID, Map<UUID, Integer>> votes = new HashMap<>();
    private final Map<UUID, Long> resetAsk = new HashMap<>();
    private final Set<Integer> used = new HashSet<>();
    private final ArrayDeque<Integer> cleanQueue = new ArrayDeque<>();
    private Phase phase = Phase.IDLE;
    private boolean cleaning;
    private int countdown = -1, timeLeft, totalTime, judging = -1;
    private String theme, lastTheme;
    private BossBar bar;

    Lomba(BedWars plugin, CrystalPvP inventories) {
        this.plugin = plugin;
        this.inventories = inventories;
        this.key = new NamespacedKey(plugin, "lomba");
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        // bersihin plot pelan-pelan, satu per 2 tick
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (cleanQueue.isEmpty()) {
                cleaning = false;
                return;
            }
            clearPlot(cleanQueue.poll());
            if (cleanQueue.isEmpty()) cleaning = false;
        }, 40L, 2L);
    }

    boolean isPlaying(UUID id) {
        return plotOf.containsKey(id);
    }

    int queued() {
        return queue.size();
    }

    boolean isRunning() {
        return phase != Phase.IDLE || cleaning;
    }

    void dequeue(UUID id) {
        queue.remove(id);
    }

    // ---------- Command & antrean ----------

    void command(Player p, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        boolean in = isPlaying(p.getUniqueId());
        switch (sub) {
            case "" -> {
                if (in) info(p);
                else join(p);
            }
            case "leave" -> leave(p);
            case "info" -> {
                if (in) info(p);
            }
            case "reset" -> {
                if (in) reset(p);
            }
            case "item" -> {
                if (in) giveItems(p);
            }
            case "stop", "buildarena" -> {
                if (!p.hasPermission("bedwars.admin")) {
                    p.sendMessage(ChatColor.RED + "Admins only.");
                } else if (sub.equals("stop")) {
                    queue.clear();
                    countdown = -1;
                    if (phase != Phase.IDLE) finish();
                    p.sendMessage("Game and queue stopped.");
                } else if (phase != Phase.IDLE || cleaning) {
                    p.sendMessage(ChatColor.RED + "A game is running.");
                } else {
                    buildArena(p);
                }
            }
            default -> p.sendMessage(ChatColor.YELLOW + "/lomba | /lomba leave | /lomba reset | /lomba info | /lomba item");
        }
    }

    void join(Player p) {
        UUID id = p.getUniqueId();
        if (plugin.isBusy(id)) return;
        if (arena() == null) {
            p.sendMessage(ChatColor.RED + "The arena does not exist yet. An admin must run /lomba buildarena first.");
            return;
        }
        plugin.dequeueAll(id);
        if (queue.add(id)) countdown = queue.size() >= MAX ? 3 : WAIT;
        Bukkit.broadcastMessage(ChatColor.LIGHT_PURPLE + "[Build Contest] " + p.getName() + " joined the queue ("
                + queue.size() + "/" + MAX + "). Type /lomba to join!");
        if (phase != Phase.IDLE || cleaning) {
            p.sendMessage(ChatColor.YELLOW + "A contest is running. You are queued for the next round.");
        }
    }

    private void leave(Player p) {
        UUID id = p.getUniqueId();
        boolean queued = queue.remove(id);
        Integer idx = plotOf.remove(id);
        if (idx == null) {
            if (queued && p.isOnline()) p.sendMessage("You left the queue.");
            return;
        }
        votes.remove(id);
        if (bar != null) bar.removePlayer(p);
        p.closeInventory();
        if (!p.isDead()) inventories.restore(p);
        Bukkit.broadcastMessage(ChatColor.LIGHT_PURPLE + "[Build Contest] " + p.getName() + " left.");
        if (phase != Phase.IDLE && plotOf.size() < MIN) abort("Not enough players, contest cancelled.");
    }

    // ---------- Alur game ----------

    private void tick() {
        switch (phase) {
            case IDLE -> tickQueue();
            case BUILD -> tickBuild();
            case VOTE -> tickVote();
            case RESULT -> {
                timeLeft--;
                if (timeLeft <= 0) finish();
            }
        }
    }

    private void tickQueue() {
        if (cleaning || arena() == null || queue.size() < MIN) {
            if (queue.size() < MIN) countdown = -1;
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
                if (p != null) p.sendMessage(ChatColor.YELLOW + "Build Contest starts in " + countdown + "...");
            }
        }
        countdown--;
    }

    private int buildSeconds() {
        return Math.max(30, plugin.getConfig().getInt("lomba.waktu-bangun", 300));
    }

    private String pickTheme() {
        List<String> list = plugin.getConfig().getStringList("lomba.tema");
        if (list.isEmpty()) list = THEMES;
        String pick;
        int tries = 0;
        do {
            pick = list.get(random.nextInt(list.size()));
        } while (pick.equals(lastTheme) && list.size() > 1 && ++tries < 20);
        lastTheme = pick;
        return pick;
    }

    private void start() {
        List<Player> list = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead() && !plugin.isBusy(id) && list.size() < MAX) list.add(p);
        }
        if (list.size() < MIN) return;
        Collections.shuffle(list);
        theme = pickTheme();
        totalTime = buildSeconds();
        timeLeft = totalTime;
        order.clear();
        plotOf.clear();
        votes.clear();
        used.clear();
        judging = -1;
        bar = Bukkit.createBossBar("Theme: " + theme, BarColor.PURPLE, BarStyle.SOLID);
        for (Player p : list) {
            p.closeInventory();
            p.leaveVehicle();
            if (!inventories.save(p)) continue;
            UUID id = p.getUniqueId();
            queue.remove(id);
            int idx = plotOf.size();
            plotOf.put(id, idx);
            order.add(id);
            used.add(idx);
            prepare(p);
            p.teleport(spawnOf(idx));
            bar.addPlayer(p);
            giveItems(p, Phase.BUILD);
            p.sendTitle(ChatColor.GOLD + "" + ChatColor.BOLD + theme, ChatColor.YELLOW + "Build to the theme! "
                    + clock(totalTime), 10, 80, 20);
            p.sendMessage(ChatColor.LIGHT_PURPLE + "[Build Contest] Theme: " + ChatColor.GOLD + ChatColor.BOLD + theme
                    + ChatColor.LIGHT_PURPLE + ". Time: " + clock(totalTime) + ". Your plot is number " + (idx + 1) + ".");
            p.sendMessage(ChatColor.GRAY + "Banned: TNT, lava, command blocks, spawning mobs. Menu items are on the right side of your hotbar.");
        }
        if (plotOf.size() < MIN) {
            abort("Not enough players, contest cancelled.");
            return;
        }
        phase = Phase.BUILD;
    }

    private void prepare(Player p) {
        p.getInventory().clear();
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        p.setGameMode(GameMode.CREATIVE);
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setAllowFlight(true);
    }

    private void tickBuild() {
        timeLeft--;
        if (bar != null) {
            bar.setTitle("Theme: " + theme + " | " + clock(Math.max(0, timeLeft)));
            bar.setProgress(Math.max(0, Math.min(1, timeLeft / (double) totalTime)));
        }
        if (timeLeft == 60 || timeLeft == 30 || timeLeft == 10 || (timeLeft <= 5 && timeLeft > 0)) {
            forPlayers(p -> {
                p.sendMessage(ChatColor.YELLOW + "[Build Contest] Time left: " + clock(timeLeft) + "!");
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, timeLeft <= 5 ? 1.8f : 1.2f);
            });
        }
        if (timeLeft <= 0) startVote();
    }

    private void startVote() {
        phase = Phase.VOTE;
        judging = -1;
        forPlayers(p -> {
            p.closeInventory();
            p.setAllowFlight(true);
            giveItems(p, Phase.VOTE);
            p.sendTitle(ChatColor.GOLD + "" + ChatColor.BOLD + "TIME IS UP!", ChatColor.YELLOW + "Time to rate the builds", 5, 40, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        });
        nextPlot();
    }

    private void nextPlot() {
        judging++;
        while (judging < order.size() && !plotOf.containsKey(order.get(judging))) judging++;
        if (judging >= order.size()) {
            showResult();
            return;
        }
        timeLeft = VOTE_TIME;
        UUID owner = order.get(judging);
        String name = nameOf(owner);
        Location view = viewOf(plotOf.get(owner));
        forPlayers(p -> {
            p.closeInventory();
            p.teleport(view);
            p.setAllowFlight(true);
            p.setFlying(true);
            p.sendTitle(ChatColor.GOLD + "Plot " + name, ChatColor.YELLOW + "Use the star in your hotbar to rate", 5, 40, 10);
        });
    }

    private void tickVote() {
        timeLeft--;
        if (judging >= 0 && judging < order.size() && bar != null) {
            bar.setTitle("Rating plot of " + nameOf(order.get(judging)) + " | " + Math.max(0, timeLeft) + " sec");
            bar.setProgress(Math.max(0, Math.min(1, timeLeft / (double) VOTE_TIME)));
        }
        if (timeLeft <= 0) nextPlot();
    }

    private void rate(Player p, int stars) {
        if (phase != Phase.VOTE || judging < 0 || judging >= order.size() || !isPlaying(p.getUniqueId())) return;
        UUID owner = order.get(judging);
        if (owner.equals(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "You cannot rate your own plot.");
            return;
        }
        votes.computeIfAbsent(owner, k -> new HashMap<>()).put(p.getUniqueId(), stars);
        p.sendMessage(ChatColor.GREEN + "You gave " + ChatColor.YELLOW + stars + " stars" + ChatColor.GREEN
                + " to the plot of " + nameOf(owner) + ".");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 0.6f + stars * 0.2f);
        // semua sudah menilai: lanjut cepat
        boolean all = true;
        for (UUID id : plotOf.keySet()) {
            if (!id.equals(owner) && !votes.get(owner).containsKey(id)) all = false;
        }
        if (all && timeLeft > 2) timeLeft = 2;
    }

    private List<Score> ranking() {
        List<Score> list = new ArrayList<>();
        for (UUID id : plotOf.keySet()) {
            Collection<Integer> given = votes.getOrDefault(id, Map.of()).values();
            double sum = 0;
            for (int v : given) sum += v;
            list.add(new Score(id, given.isEmpty() ? 0 : sum / given.size(), given.size()));
        }
        list.sort(Comparator.comparingDouble(Score::average).reversed().thenComparing(Comparator.comparingInt(Score::count).reversed()));
        return list;
    }

    private void showResult() {
        phase = Phase.RESULT;
        timeLeft = RESULT_TIME;
        List<Score> ranking = ranking();
        double top = ranking.isEmpty() ? 0 : ranking.get(0).average();
        List<UUID> winners = new ArrayList<>();
        for (Score s : ranking) {
            if (top > 0 && Math.abs(s.average() - top) < 1e-9) winners.add(s.id());
        }
        StringBuilder text = new StringBuilder(ChatColor.GOLD + "" + ChatColor.BOLD + "=== BUILD CONTEST RESULTS: " + theme + " ===");
        int rank = 0;
        double last = -1;
        for (int i = 0; i < ranking.size(); i++) {
            Score s = ranking.get(i);
            if (Math.abs(s.average() - last) > 1e-9) rank = i + 1;
            last = s.average();
            ChatColor color = rank == 1 ? ChatColor.GOLD : rank == 2 ? ChatColor.WHITE : rank == 3 ? ChatColor.RED : ChatColor.GRAY;
            text.append('\n').append(color).append(rank).append(". ").append(nameOf(s.id()))
                    .append(ChatColor.YELLOW).append("  ").append(String.format(Locale.US, "%.1f", s.average()))
                    .append(" stars").append(ChatColor.DARK_GRAY).append(" (").append(s.count()).append(" votes)");
        }
        String report = text.toString();
        forPlayers(p -> {
            p.closeInventory();
            p.getInventory().clear();
            p.sendMessage(report);
        });
        if (winners.isEmpty()) {
            forPlayers(p -> p.sendMessage(ChatColor.GRAY + "Nobody received any ratings, so there is no winner."));
        } else {
            plugin.won("build", winners);
            StringBuilder names = new StringBuilder();
            for (UUID id : winners) names.append(names.isEmpty() ? "" : ", ").append(nameOf(id));
            Bukkit.broadcastMessage(ChatColor.LIGHT_PURPLE + "[Build Contest] Theme " + theme + ": "
                    + ChatColor.GOLD + names + ChatColor.LIGHT_PURPLE + " won!");
            judging = order.indexOf(winners.get(0));
            Location view = viewOf(plotOf.get(winners.get(0)));
            String title = names.toString();
            forPlayers(p -> {
                p.teleport(view);
                p.setAllowFlight(true);
                p.setFlying(true);
                p.sendTitle(ChatColor.GOLD + "" + ChatColor.BOLD + "WINNER", ChatColor.YELLOW + title, 5, 80, 20);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            });
        }
        if (bar != null) {
            bar.setTitle("Hasil lomba");
            bar.setProgress(1);
        }
    }

    private void abort(String message) {
        forPlayers(p -> p.sendMessage(ChatColor.RED + "[Build Contest] " + message));
        finish();
    }

    private void finish() {
        phase = Phase.IDLE;
        if (bar != null) bar.removeAll();
        bar = null;
        List<UUID> ids = new ArrayList<>(plotOf.keySet());
        plotOf.clear();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            p.closeInventory();
            if (!p.isDead()) inventories.restore(p);
        }
        votes.clear();
        order.clear();
        judging = -1;
        cleanQueue.addAll(used);
        used.clear();
        cleaning = !cleanQueue.isEmpty();
    }

    void stop() {
        queue.clear();
        if (phase != Phase.IDLE) finish();
        while (!cleanQueue.isEmpty()) clearPlot(cleanQueue.poll());
        cleaning = false;
    }

    private void forPlayers(java.util.function.Consumer<Player> action) {
        for (UUID id : new ArrayList<>(plotOf.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) action.accept(p);
        }
    }

    private String nameOf(UUID id) {
        String name = Bukkit.getOfflinePlayer(id).getName();
        return name == null ? "?" : name;
    }

    private String clock(int seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    // ---------- Menu & item ----------

    private ItemStack tagged(Material material, String name, String action, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.stream(lore).map(l -> ChatColor.GRAY + l).toList());
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }

    private void giveItems(Player p) {
        giveItems(p, phase == Phase.BUILD ? Phase.BUILD : Phase.VOTE);
    }

    private void giveItems(Player p, Phase forPhase) {
        if (forPhase == Phase.BUILD) {
            p.getInventory().setItem(6, tagged(Material.OAK_DOOR, ChatColor.RED + "Leave", "leave", "Leave the contest"));
            p.getInventory().setItem(7, tagged(Material.BARRIER, ChatColor.RED + "Reset plot", "reset",
                    "Remove everything you built", "Click twice to confirm"));
            p.getInventory().setItem(8, tagged(Material.PAPER, ChatColor.AQUA + "Info", "info",
                    "Theme, time left, plot number"));
        } else {
            p.getInventory().clear();
            p.getInventory().setItem(4, tagged(Material.NETHER_STAR, ChatColor.YELLOW + "" + ChatColor.BOLD + "Rate plot",
                    "rate", "Right-click to give stars"));
            p.getInventory().setItem(8, tagged(Material.OAK_DOOR, ChatColor.RED + "Leave", "leave", "Leave the contest"));
        }
    }

    private void info(Player p) {
        Integer idx = plotOf.get(p.getUniqueId());
        if (idx == null) return;
        p.sendMessage(ChatColor.LIGHT_PURPLE + "[Build Contest] Theme: " + ChatColor.GOLD + theme + ChatColor.LIGHT_PURPLE
                + " | Plot number " + (idx + 1)
                + (phase == Phase.BUILD ? " | Time left: " + clock(Math.max(0, timeLeft)) : ""));
    }

    private void reset(Player p) {
        Integer idx = plotOf.get(p.getUniqueId());
        if (idx == null || phase != Phase.BUILD) return;
        long now = System.currentTimeMillis();
        Long asked = resetAsk.get(p.getUniqueId());
        if (asked == null || now - asked > 6000) {
            resetAsk.put(p.getUniqueId(), now);
            p.sendMessage(ChatColor.RED + "Really delete everything you built? Click Reset plot again within 5 seconds.");
            return;
        }
        resetAsk.remove(p.getUniqueId());
        clearPlot(idx);
        p.sendMessage(ChatColor.GREEN + "Your plot has been cleared.");
    }

    private void openRate(Player p) {
        if (phase != Phase.VOTE || judging < 0 || judging >= order.size() || !isPlaying(p.getUniqueId())) {
            p.sendMessage(ChatColor.YELLOW + "It is not time to rate yet.");
            return;
        }
        UUID owner = order.get(judging);
        Holder holder = new Holder();
        Inventory menu = Bukkit.createInventory(holder, 27, ChatColor.DARK_PURPLE + "" + ChatColor.BOLD + "Rate This Build");
        holder.inventory = menu;
        ItemStack pane = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta paneMeta = pane.getItemMeta();
        paneMeta.setDisplayName(" ");
        pane.setItemMeta(paneMeta);
        for (int i = 0; i < 27; i++) menu.setItem(i, pane);
        Integer mine = votes.getOrDefault(owner, Map.of()).get(p.getUniqueId());
        boolean self = owner.equals(p.getUniqueId());
        menu.setItem(4, tagged(Material.PAPER, ChatColor.GOLD + "Plot of " + nameOf(owner), "none",
                "Theme: " + theme,
                self ? "This is your plot, it cannot be rated" : mine == null ? "You have not rated it yet" : "Your rating: " + mine + " stars"));
        for (int stars = 1; stars <= 5; stars++) {
            ItemStack star = tagged(Material.NETHER_STAR, ChatColor.YELLOW + "★".repeat(stars) + ChatColor.GRAY + " (" + stars + ")",
                    "star", self ? "You cannot rate your own plot" : "Click to give " + stars + " stars");
            star.setAmount(stars);
            if (mine != null && mine == stars) {
                ItemMeta meta = star.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                star.setItemMeta(meta);
            }
            menu.setItem(10 + stars, star);
        }
        menu.setItem(22, tagged(Material.BARRIER, ChatColor.RED + "Close", "none"));
        p.openInventory(menu);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        if (slot >= 11 && slot <= 15) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                p.closeInventory();
                rate(p, slot - 10);
            });
        } else if (slot == 22) {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
        }
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    // ---------- Arena ----------

    private Location arena() {
        return plugin.getConfig().getLocation("lomba-arena");
    }

    private int minX() {
        return arena().getBlockX() - WIDTH / 2;
    }

    private int minZ() {
        return arena().getBlockZ() - DEPTH / 2;
    }

    private int originX(int idx) {
        return minX() + (idx % COLS) * PITCH;
    }

    private int originZ(int idx) {
        return minZ() + (idx / COLS) * PITCH;
    }

    private Location spawnOf(int idx) {
        return new Location(arena().getWorld(), originX(idx) + PLOT / 2.0, HEIGHT + 1, originZ(idx) + PLOT / 2.0, 0, 0);
    }

    // titik nonton: di depan plot, agak tinggi, menghadap ke plot
    private Location viewOf(int idx) {
        return new Location(arena().getWorld(), originX(idx) + PLOT / 2.0, HEIGHT + 9, originZ(idx) - 7, 0, 25);
    }

    private boolean inArena(Location l) {
        Location c = arena();
        if (c == null || l.getWorld() == null || !l.getWorld().equals(c.getWorld())) return false;
        return l.getX() >= minX() - 3 && l.getX() < minX() + WIDTH + 3
                && l.getZ() >= minZ() - 3 && l.getZ() < minZ() + DEPTH + 3
                && l.getY() >= HEIGHT - 5 && l.getY() <= HEIGHT + MAXH + 15;
    }

    // plot yang area bangunnya memuat x,z ini (-1 kalau bukan)
    private int plotAt(int x, int z) {
        int dx = x - minX(), dz = z - minZ();
        if (dx < 0 || dz < 0) return -1;
        int col = dx / PITCH, row = dz / PITCH;
        if (col >= COLS || row >= ROWS) return -1;
        int ix = dx % PITCH, iz = dz % PITCH;
        if (ix < 1 || ix > PLOT - 2 || iz < 1 || iz > PLOT - 2) return -1;
        return row * COLS + col;
    }

    private boolean canBuild(Player p, Block b) {
        Integer own = plotOf.get(p.getUniqueId());
        if (own == null || phase != Phase.BUILD || arena() == null || !b.getWorld().equals(arena().getWorld())) return false;
        return plotAt(b.getX(), b.getZ()) == own && b.getY() > HEIGHT && b.getY() <= HEIGHT + MAXH;
    }

    private void clearPlot(int idx) {
        Location c = arena();
        if (c == null || c.getWorld() == null) return;
        World w = c.getWorld();
        int ox = originX(idx), oz = originZ(idx);
        for (int x = ox + 1; x <= ox + PLOT - 2; x++) {
            for (int z = oz + 1; z <= oz + PLOT - 2; z++) {
                for (int y = HEIGHT + 1; y <= HEIGHT + MAXH; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (!b.getType().isAir()) b.setType(Material.AIR, false);
                }
            }
        }
        BoundingBox box = new BoundingBox(ox, HEIGHT + 1, oz, ox + PLOT, HEIGHT + MAXH + 2, oz + PLOT);
        for (Entity en : w.getNearbyEntities(box)) {
            if (!(en instanceof Player)) en.remove();
        }
    }

    private void buildArena(Player p) {
        World w = p.getWorld();
        Location old = arena();
        if (w.getEnvironment() != World.Environment.NORMAL || p.getLocation().getY() > 110) {
            p.sendMessage(ChatColor.RED + "Jalankan dari tanah (di bawah Y 110) di overworld.");
            return;
        }
        if (old != null) {
            paint();
            p.sendMessage(ChatColor.GREEN + "Arena diperbaiki di X " + old.getBlockX() + " Z " + old.getBlockZ() + ".");
            return;
        }
        if (plugin.tooCloseToArena(p.getLocation(), WIDTH / 2 + 2)) {
            p.sendMessage(ChatColor.RED + "Terlalu deket sama arena mini game lain. Jalan menjauh dulu.");
            return;
        }
        int x = p.getLocation().getBlockX(), z = p.getLocation().getBlockZ();
        for (int dx = -WIDTH / 2 - 2; dx <= WIDTH / 2 + 2; dx += 2) {
            for (int dz = -DEPTH / 2 - 2; dz <= DEPTH / 2 + 2; dz += 2) {
                for (int dy = -1; dy <= MAXH + 2; dy++) {
                    if (!w.getBlockAt(x + dx, HEIGHT + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "Di langit sini udah ada block. Pindah dulu.");
                        return;
                    }
                }
            }
        }
        plugin.getConfig().set("lomba-arena", new Location(w, x, HEIGHT, z));
        plugin.saveConfig();
        paint();
        p.sendMessage(ChatColor.GREEN + "Arena built in the sky (Y " + HEIGHT + ")! Players can now use /lomba or /minigames.");
    }

    // lantai: jalan batu halus, tiap plot rumput dengan bingkai andesit dan lampu di sudut
    private void paint() {
        World w = arena().getWorld();
        int mx = minX(), mz = minZ();
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < DEPTH; z++) {
                w.getBlockAt(mx + x, HEIGHT, mz + z).setType(Material.SMOOTH_STONE, false);
            }
        }
        for (int idx = 0; idx < COLS * ROWS; idx++) {
            int ox = originX(idx), oz = originZ(idx);
            for (int x = 0; x < PLOT; x++) {
                for (int z = 0; z < PLOT; z++) {
                    boolean edgeX = x == 0 || x == PLOT - 1, edgeZ = z == 0 || z == PLOT - 1;
                    Material m = edgeX && edgeZ ? Material.SEA_LANTERN
                            : edgeX || edgeZ ? Material.POLISHED_ANDESITE : Material.GRASS_BLOCK;
                    w.getBlockAt(ox + x, HEIGHT, oz + z).setType(m, false);
                }
            }
        }
    }

    // ---------- Aturan ----------

    private boolean bannedItem(Material m) {
        String n = m.name();
        return BANNED_ITEMS.contains(n) || BANNED_BLOCKS.contains(n) || n.endsWith("_SPAWN_EGG") || n.endsWith("BOAT")
                || n.endsWith("_RAFT") || n.endsWith("MINECART");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!isPlaying(p.getUniqueId())) return;
        if (!canBuild(p, e.getBlockPlaced()) || BANNED_BLOCKS.contains(e.getBlockPlaced().getType().name())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!isPlaying(p.getUniqueId())) return;
        if (!canBuild(p, e.getBlock())) e.setCancelled(true);
        else e.setDropItems(false);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        if (!isPlaying(p.getUniqueId())) return;
        if (e.getBucket() != Material.WATER_BUCKET || !canBuild(p, e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBucketFill(PlayerBucketFillEvent e) {
        Player p = e.getPlayer();
        if (isPlaying(p.getUniqueId()) && !canBuild(p, e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isPlaying(p.getUniqueId())) return;
        ItemStack item = e.getItem();
        if (item == null) return;
        if (e.getHand() == EquipmentSlot.HAND && item.hasItemMeta()) {
            String action = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
            if (action != null) {
                e.setCancelled(true);
                if (e.getAction().isRightClick()) {
                    switch (action) {
                        case "leave" -> leave(p);
                        case "reset" -> reset(p);
                        case "info" -> info(p);
                        case "rate" -> openRate(p);
                        default -> { }
                    }
                }
                return;
            }
        }
        if (bannedItem(item.getType()) && item.getType() != Material.BEDROCK
                && !item.getType().isBlock()) {
            e.setCancelled(true);
        }
    }

    // air & lava gak mengalir keluar plot
    @EventHandler
    public void onFlow(BlockFromToEvent e) {
        if (inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void onFallingBlock(EntityChangeBlockEvent e) {
        if (e.getEntity() instanceof FallingBlock && inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void onSpawn(CreatureSpawnEvent e) {
        if (inArena(e.getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void onIgnite(BlockIgniteEvent e) {
        if (inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void onBurn(BlockBurnEvent e) {
        if (inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        Integer own = plotOf.get(p.getUniqueId());
        if (own == null || phase == Phase.IDLE || e.getTo() == null) return;
        boolean building = phase == Phase.BUILD;
        int idx = building ? own : judging;
        if (idx < 0 || idx >= COLS * ROWS) return;
        if (!building) {
            if (judging >= order.size()) return;
            Integer judged = plotOf.get(order.get(judging));
            if (judged == null) return;
            idx = judged;
        }
        int margin = building ? 1 : 10;
        if (within(idx, e.getTo(), margin)) return;
        if (within(idx, e.getFrom(), margin)) {
            e.setCancelled(true);
        } else {
            p.teleport(building ? spawnOf(idx) : viewOf(idx));
        }
    }

    private boolean within(int idx, Location l, int margin) {
        int ox = originX(idx), oz = originZ(idx);
        return l.getX() >= ox - margin && l.getX() < ox + PLOT + margin
                && l.getZ() >= oz - margin && l.getZ() < oz + PLOT + margin
                && l.getY() >= HEIGHT - 3 && l.getY() <= HEIGHT + MAXH + 12;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && isPlaying(p.getUniqueId())
                && e.getCause() != EntityDamageEvent.DamageCause.KILL) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && isPlaying(p.getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isPlaying(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        leave(e.getPlayer());
        queue.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onCommandUse(PlayerCommandPreprocessEvent e) {
        if (!isPlaying(e.getPlayer().getUniqueId())) return;
        String cmd = e.getMessage().toLowerCase(Locale.ROOT);
        if (!cmd.equals("/lomba") && !cmd.startsWith("/lomba ")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "You are in a contest. Use /lomba leave to quit.");
        }
    }
}
