package id.bedwars;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/** Lawan Raja Lumpur. Husk tak terlihat sebagai badan, BlockDisplay sebagai modelnya. */
class Boss implements Listener {

    private static final int RADIUS = 18, HEIGHT = 100, MAX = 5, WAIT = 15, TIME_LIMIT = 360;
    private static final float UNIT = 0.22f; // ukuran 1 kotak model

    /** Bagian model. normal/rage = block saat normal dan ngamuk. */
    private record Part(float x0, float x1, float y0, float y1, float z0, float z1,
                        Material normal, Material rage, boolean glow) {}

    private static final List<Part> MODEL = new ArrayList<>();

    private static void part(float x0, float x1, float y0, float y1, float z0, float z1, Material m) {
        MODEL.add(new Part(x0, x1, y0, y1, z0, z1, m, m, false));
    }

    static {
        Material dark = Material.BROWN_TERRACOTTA, mud = Material.MUDDY_MANGROVE_ROOTS, packed = Material.PACKED_MUD;
        for (int s : new int[]{-1, 1}) {
            part(Math.min(s, s * 5), Math.max(s, s * 5), 0, 2, -2, 4, dark);                    // kaki
            part(Math.min(s, s * 4), Math.max(s, s * 4), 2, 5, -2, 2, mud);
            part(Math.min(s * 6, s * 10), Math.max(s * 6, s * 10), 9, 17, -2, 2, mud);          // lengan
            part(Math.min(s * 5, s * 11), Math.max(s * 5, s * 11), 14, 19, -3, 3, packed);      // bahu
            part(Math.min(s * 6, s * 12), Math.max(s * 6, s * 12), 4, 10, -2, 4, dark);         // tinju
        }
        part(-5, 5, 5, 9, -3, 3, dark);
        part(-6, 6, 9, 17, -3, 4, mud);
        part(-4, 4, 17, 23, -3, 4, packed);
        part(-4, 4, 17, 18, 3.2f, 5, dark);
        for (int x : new int[]{-3, 1}) {
            MODEL.add(new Part(x, x + 2, 20, 21, 3.1f, 4.1f, Material.SHROOMLIGHT, Material.REDSTONE_BLOCK, true));
        }
        for (int x : new int[]{-2, 0, 2}) part(x, x + 1, 18, 19, 4.2f, 5.2f, Material.BONE_BLOCK);
        part(-4, 4, 23, 24, -3, 4, Material.GOLD_BLOCK);
        for (int x : new int[]{-4, -1, 0, 3}) part(x, x + 1, 24, 26, 3, 4, Material.GOLD_BLOCK);
        for (int x : new int[]{-4, 3}) part(x, x + 1, 24, 26, -3, -2, Material.GOLD_BLOCK);
        part(-1, 1, 23, 24, 3.3f, 4.3f, Material.DIAMOND_BLOCK);
        part(-10, -8, 19, 20, -1, 2, Material.MOSS_BLOCK);
        part(7, 9, 19, 20, 0, 2, Material.MOSS_BLOCK);
        part(9, 10, 19, 21, -1, 0, Material.BONE_BLOCK);
        part(8, 11, 21, 22, -2, 1, Material.RED_MUSHROOM_BLOCK);
        int[][] cracks = {{-1, 13}, {0, 13}, {0, 12}, {-1, 14}, {1, 11}, {-2, 15}, {1, 12}, {2, 10}, {-3, 15}, {2, 14}, {3, 15}};
        for (int[] c : cracks) {
            MODEL.add(new Part(c[0], c[0] + 1, c[1], c[1] + 1, 3.1f, 4.1f, Material.PACKED_MUD, Material.MAGMA_BLOCK, false));
        }
    }

    private final BedWars plugin;
    private final CrystalPvP inventories;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Set<UUID> down = new HashSet<>(); // sudah mati, jadi penonton
    private final List<BlockDisplay> displays = new ArrayList<>();
    private final List<Husk> minions = new ArrayList<>();
    private final Random random = new Random();
    private final NamespacedKey key;
    private Husk boss;
    private BossBar bar;
    private boolean running, rage;
    private int countdown = -1, seconds, round;

    Boss(BedWars plugin, CrystalPvP inventories) {
        this.plugin = plugin;
        this.inventories = inventories;
        this.key = new NamespacedKey(plugin, "boss-entity");
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::follow, 1L, 1L);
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
                    p.sendMessage(ChatColor.RED + "Khusus admin.");
                } else if (sub.equals("stop")) {
                    queue.clear();
                    countdown = -1;
                    stop();
                    p.sendMessage("Game dan antrean dihentikan.");
                } else if (running) {
                    p.sendMessage(ChatColor.RED + "Game lagi jalan.");
                } else {
                    buildArena(p);
                }
            }
            default -> p.sendMessage(ChatColor.YELLOW + "/boss | /boss leave | /boss stop | /boss buildarena");
        }
    }

    void join(Player p) {
        UUID id = p.getUniqueId();
        if (plugin.isBusy(id)) return;
        if (arena() == null) {
            p.sendMessage(ChatColor.RED + "Arena belum ada. Admin ketik /boss buildarena dulu.");
            return;
        }
        plugin.dequeueAll(id);
        if (queue.add(id)) countdown = queue.size() >= MAX ? 3 : WAIT;
        Bukkit.broadcastMessage(ChatColor.GOLD + "[Raja Lumpur] " + p.getName() + " mau lawan bos ("
                + queue.size() + "/" + MAX + "). Ketik /boss buat ikut!");
    }

    private void leave(Player p) {
        UUID id = p.getUniqueId();
        boolean queued = queue.remove(id);
        if (!players.remove(id)) {
            if (queued && p.isOnline()) p.sendMessage("Kamu keluar dari antrean.");
            return;
        }
        down.remove(id);
        if (bar != null) bar.removePlayer(p);
        if (!p.isDead()) inventories.restore(p);
        if (running && down.size() >= players.size()) lose();
    }

    // ---------- Jalannya game ----------

    private void second() {
        if (!running) {
            tickQueue();
            return;
        }
        if (boss == null || !boss.isValid()) {
            if (boss != null && boss.isDead()) return; // sudah ditangani onDeath
            say(ChatColor.RED + "Bosnya hilang (mungkin kehapus plugin lain). Game batal.");
            stop();
            return;
        }
        seconds++;
        if (seconds >= TIME_LIMIT) {
            say(ChatColor.RED + "Waktu habis!");
            lose();
            return;
        }
        if (!inArena(boss.getLocation())) boss.teleport(arena().clone().add(0.5, 1, 0.5));
        List<Player> alive = alive();
        if (alive.isEmpty()) return;
        if (!(boss.getTarget() instanceof Player t) || !alive.contains(t) || seconds % 5 == 0) {
            boss.setTarget(alive.get(random.nextInt(alive.size())));
        }
        if (seconds % (rage ? 4 : 6) == 0) skill(alive);
    }

    private void tickQueue() {
        if (arena() == null || queue.isEmpty()) {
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
                if (p != null) p.sendMessage(ChatColor.YELLOW + "Raja Lumpur muncul dalam " + countdown + "...");
            }
        }
        countdown--;
    }

    private void start() {
        Location c = arena();
        if (c.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
            Bukkit.broadcastMessage(ChatColor.RED + "[Raja Lumpur] Difficulty server Peaceful, bos gak bisa muncul.");
            queue.clear();
            return;
        }
        List<Player> list = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead() && !plugin.isBusy(id) && list.size() < MAX) list.add(p);
        }
        if (list.isEmpty()) return;
        clearEntities();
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
            p.teleport(c.clone().add(-4 + 2 * i++ + 0.5, 1, -13.5));
            kit(p);
        }
        if (players.isEmpty()) return;
        running = true;
        rage = false;
        seconds = 0;
        round++;
        if (!spawnBoss(200 + 150 * players.size())) {
            say(ChatColor.RED + "Bos gagal muncul (mungkin dicegah plugin lain).");
            stop();
            return;
        }
        bar = Bukkit.createBossBar("RAJA LUMPUR", BarColor.PURPLE, BarStyle.SEGMENTED_10);
        for (Player p : alive()) {
            bar.addPlayer(p);
            p.sendTitle(ChatColor.GOLD + "RAJA LUMPUR", "bangkit dari lumpur...", 10, 40, 10);
            p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_EMERGE, 1f, 1f);
        }
    }

    private void kit(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.setHelmet(enchanted(Material.IRON_HELMET, Enchantment.PROTECTION, 2));
        inv.setChestplate(enchanted(Material.IRON_CHESTPLATE, Enchantment.PROTECTION, 2));
        inv.setLeggings(enchanted(Material.IRON_LEGGINGS, Enchantment.PROTECTION, 2));
        inv.setBoots(enchanted(Material.IRON_BOOTS, Enchantment.PROTECTION, 2));
        inv.setItem(0, enchanted(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 3));
        ItemStack bow = enchanted(Material.BOW, Enchantment.POWER, 2);
        bow.addUnsafeEnchantment(Enchantment.INFINITY, 1);
        inv.setItem(1, bow);
        inv.setItem(2, new ItemStack(Material.GOLDEN_APPLE, 8));
        inv.setItem(3, new ItemStack(Material.COOKED_BEEF, 16));
        inv.setItem(9, new ItemStack(Material.ARROW));
        inv.setItemInOffHand(new ItemStack(Material.SHIELD));
    }

    private ItemStack enchanted(Material material, Enchantment enchantment, int level) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.addEnchant(enchantment, level, true);
        meta.setUnbreakable(true);
        item.setItemMeta(meta);
        return item;
    }

    private boolean spawnBoss(double health) {
        Location at = arena().clone().add(0.5, 1, 6.5);
        at.setYaw(180f);
        boss = at.getWorld().spawn(at, Husk.class, h -> {
            h.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
            h.setPersistent(false);
            h.setRemoveWhenFarAway(false);
            h.setAdult();
            h.setInvisible(true);
            h.setCanPickupItems(false);
            h.getEquipment().clear();
        });
        if (!boss.isValid()) return false;
        attribute(boss, Attribute.MAX_HEALTH, health);
        attribute(boss, Attribute.SCALE, 3);
        attribute(boss, Attribute.ATTACK_DAMAGE, 8);
        attribute(boss, Attribute.MOVEMENT_SPEED, 0.23);
        attribute(boss, Attribute.KNOCKBACK_RESISTANCE, 1);
        attribute(boss, Attribute.FOLLOW_RANGE, 48);
        boss.setHealth(health);
        for (Part part : MODEL) {
            Location l = boss.getLocation();
            l.setPitch(0);
            displays.add(l.getWorld().spawn(l, BlockDisplay.class, d -> {
                d.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
                d.setPersistent(false);
                d.setTeleportDuration(2);
                d.setBlock(part.normal().createBlockData());
                if (part.glow()) d.setBrightness(new Display.Brightness(15, 15));
                d.setTransformation(new Transformation(
                        new Vector3f(part.x0() * UNIT, part.y0() * UNIT, part.z0() * UNIT), new Quaternionf(),
                        new Vector3f((part.x1() - part.x0()) * UNIT, (part.y1() - part.y0()) * UNIT,
                                (part.z1() - part.z0()) * UNIT), new Quaternionf()));
            }));
        }
        return true;
    }

    private void attribute(LivingEntity entity, Attribute attribute, double value) {
        var instance = entity.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    // model mengikuti badan bos tiap tick
    private void follow() {
        if (boss == null || !boss.isValid()) return;
        Location l = boss.getLocation();
        l.setYaw(boss.getBodyYaw());
        l.setPitch(0);
        for (BlockDisplay d : displays) d.teleport(l);
        if (bar != null) {
            double max = boss.getAttribute(Attribute.MAX_HEALTH).getValue();
            double fraction = Math.max(0, Math.min(1, boss.getHealth() / max));
            bar.setProgress(fraction);
            if (!rage && fraction <= 0.5) enrage();
        }
    }

    private void enrage() {
        rage = true;
        for (int i = 0; i < displays.size(); i++) {
            displays.get(i).setBlock(MODEL.get(i).rage().createBlockData());
            if (MODEL.get(i).rage() == Material.MAGMA_BLOCK) displays.get(i).setBrightness(new Display.Brightness(15, 15));
        }
        bar.setColor(BarColor.RED);
        bar.setTitle("RAJA LUMPUR - NGAMUK!");
        attribute(boss, Attribute.MOVEMENT_SPEED, 0.3);
        warn("NGAMUK!", Sound.ENTITY_WARDEN_ROAR);
    }

    // ---------- Jurus ----------

    private void skill(List<Player> alive) {
        int forRound = round;
        switch (random.nextInt(4)) {
            case 0 -> { // semburan lumpur di posisi player
                warn("Semburan Lumpur! Minggir!", Sound.BLOCK_MUD_BREAK);
                List<Location> spots = alive.stream().map(Player::getLocation).toList();
                for (int delay = 0; delay < 30; delay += 5) {
                    later(forRound, delay, () -> spots.forEach(s -> ring(s, 2, Particle.FLAME)));
                }
                later(forRound, 30, () -> spots.forEach(s -> {
                    s.getWorld().spawnParticle(Particle.BLOCK, s.clone().add(0, 1, 0), 120, 0.8, 1.5, 0.8,
                            Material.MUD.createBlockData());
                    for (Player p : alive()) {
                        if (p.getLocation().distanceSquared(s) > 4) continue;
                        p.damage(rage ? 10 : 7, boss);
                        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
                    }
                }));
            }
            case 1 -> { // hentakan
                warn("Hentakan! LOMPAT!", Sound.ENTITY_RAVAGER_ROAR);
                for (int delay = 0; delay < 25; delay += 5) {
                    later(forRound, delay, () -> ring(boss.getLocation(), 7, Particle.CRIT));
                }
                later(forRound, 25, () -> {
                    boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.7f);
                    for (Player p : alive()) {
                        if (p.getLocation().getY() > arena().getY() + 1.4) continue; // lagi lompat = aman
                        if (p.getLocation().distanceSquared(boss.getLocation()) > 49) continue;
                        p.damage(rage ? 9 : 6, boss);
                        Vector away = p.getLocation().toVector().subtract(boss.getLocation().toVector()).setY(0);
                        if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
                        p.setVelocity(away.normalize().multiply(1.2).setY(0.6));
                    }
                });
            }
            case 2 -> { // anak lumpur
                minions.removeIf(m -> !m.isValid());
                if (minions.size() >= 6) return;
                warn("Anak Lumpur datang!", Sound.ENTITY_HUSK_AMBIENT);
                for (int i = 0; i < (rage ? 3 : 2); i++) {
                    Location at = boss.getLocation().add(random.nextInt(5) - 2, 0.5, random.nextInt(5) - 2);
                    if (!inArena(at)) at = arena().clone().add(0.5, 1, 0.5);
                    Husk minion = at.getWorld().spawn(at, Husk.class, h -> {
                        h.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
                        h.setPersistent(false);
                        h.setBaby();
                        h.getEquipment().clear();
                        h.getEquipment().setHelmet(new ItemStack(Material.MUD));
                        h.setCustomName("Anak Lumpur");
                    });
                    minions.add(minion);
                }
            }
            default -> { // lompat ke yang paling jauh
                Player far = Collections.max(alive,
                        Comparator.comparingDouble(p -> p.getLocation().distanceSquared(boss.getLocation())));
                warn("Raja Lumpur melompat!", Sound.ENTITY_RAVAGER_STEP);
                Vector to = far.getLocation().toVector().subtract(boss.getLocation().toVector()).setY(0);
                boss.setVelocity(to.multiply(0.11).setY(0.9));
                boss.setTarget(far);
            }
        }
    }

    private void later(int forRound, long ticks, Runnable action) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (running && forRound == round && boss != null && boss.isValid()) action.run();
        }, ticks);
    }

    private void ring(Location center, double radius, Particle particle) {
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16;
            center.getWorld().spawnParticle(particle,
                    center.clone().add(Math.cos(a) * radius, 0.2, Math.sin(a) * radius), 1, 0, 0, 0, 0);
        }
    }

    private void warn(String message, Sound sound) {
        forPlayers(p -> {
            p.sendTitle("", ChatColor.RED + message, 0, 25, 5);
            p.playSound(p.getLocation(), sound, 1f, 1f);
        });
    }

    // ---------- Selesai ----------

    private void win() {
        plugin.won("boss", players);
        String names = String.join(", ", players.stream().map(Bukkit::getPlayer)
                .filter(Objects::nonNull).map(Player::getName).toList());
        Bukkit.broadcastMessage(ChatColor.GREEN + "[Raja Lumpur] BOS KALAH! Pahlawan: " + names);
        stop();
    }

    private void lose() {
        Bukkit.broadcastMessage(ChatColor.RED + "[Raja Lumpur] Raja Lumpur menang!");
        stop();
    }

    void stop() {
        running = false;
        round++;
        if (bar != null) bar.removeAll();
        bar = null;
        clearEntities();
        List<UUID> ids = new ArrayList<>(players);
        players.clear();
        down.clear();
        for (UUID id : ids) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !p.isDead()) inventories.restore(p);
        }
    }

    private void clearEntities() {
        displays.forEach(Entity::remove);
        displays.clear();
        minions.forEach(Entity::remove);
        minions.clear();
        if (boss != null) boss.remove();
        boss = null;
        Location c = arena();
        if (c == null) return;
        for (Entity e : c.getWorld().getNearbyEntities(c, RADIUS + 3, 20, RADIUS + 3)) {
            if (e instanceof Projectile || e instanceof Item) e.remove();
        }
    }

    private List<Player> alive() {
        List<Player> list = new ArrayList<>();
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !down.contains(id)) list.add(p);
        }
        return list;
    }

    private void forPlayers(java.util.function.Consumer<Player> action) {
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) action.accept(p);
        }
    }

    private void say(String message) {
        forPlayers(p -> p.sendMessage(message));
    }

    private void knockOut(Player p) {
        down.add(p.getUniqueId());
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        p.setHealth(20);
        p.teleport(arena().clone().add(0.5, 9, 0.5));
        say(ChatColor.RED + p.getName() + " tumbang!");
        if (down.size() >= players.size()) lose();
    }

    // ---------- Event ----------

    private boolean ours(Entity e) {
        return e.getPersistentDataContainer().has(key, org.bukkit.persistence.PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        Entity source = null;
        if (e instanceof EntityDamageByEntityEvent hit) {
            source = hit.getDamager();
            if (source instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) source = shooter;
        }
        if (ours(e.getEntity())) {
            // bos dan anaknya cuma bisa dilukai peserta
            if (e.getCause() != EntityDamageEvent.DamageCause.KILL
                    && !(source instanceof Player a && players.contains(a.getUniqueId()))) e.setCancelled(true);
            return;
        }
        if (!(e.getEntity() instanceof Player p) || !players.contains(p.getUniqueId())) return;
        if (down.contains(p.getUniqueId()) || source instanceof Player) {
            e.setCancelled(true);
            return;
        }
        if (e.getFinalDamage() >= p.getHealth()) {
            e.setCancelled(true);
            knockOut(p);
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (!ours(e.getEntity())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        if (e.getEntity().equals(boss) && running) win();
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        if (!players.contains(e.getEntity().getUniqueId())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setKeepLevel(true);
        Player p = e.getEntity();
        Bukkit.getScheduler().runTask(plugin, () -> leave(p));
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent e) {
        if (!ours(e.getEntity()) || e.getTarget() == null) return;
        UUID id = e.getTarget().getUniqueId();
        if (!players.contains(id) || down.contains(id)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onNaturalSpawn(CreatureSpawnEvent e) {
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL && inArena(e.getLocation())) e.setCancelled(true);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (players.contains(p.getUniqueId()) && e.getTo() != null && !inArena(e.getTo())) {
            e.setTo(arena().clone().add(0.5, down.contains(p.getUniqueId()) ? 9 : 1, 0.5));
        }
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
        if (!cmd.equals("/boss") && !cmd.startsWith("/boss ")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "Lagi lawan bos. /boss leave buat keluar.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (inArena(e.getBlock().getLocation()) && !e.getPlayer().isOp()) e.setCancelled(true);
    }

    // ---------- Arena ----------

    private Location arena() {
        return plugin.getConfig().getLocation("boss-arena");
    }

    private boolean inArena(Location l) {
        Location c = arena();
        if (c == null || !l.getWorld().equals(c.getWorld())) return false;
        double dx = l.getX() - c.getX() - 0.5, dz = l.getZ() - c.getZ() - 0.5;
        return dx * dx + dz * dz <= (RADIUS + 1.0) * (RADIUS + 1.0)
                && l.getY() >= c.getY() && l.getY() <= c.getY() + 14;
    }

    private void buildArena(Player p) {
        World w = p.getWorld();
        Location old = arena();
        if (w.getEnvironment() != World.Environment.NORMAL || p.getLocation().getY() > 90) {
            p.sendMessage(ChatColor.RED + "Jalankan dari tanah (di bawah Y 90) di overworld.");
            return;
        }
        if (old != null) {
            fill(old);
            p.sendMessage(ChatColor.GREEN + "Arena diperbaiki di X " + old.getBlockX() + " Z " + old.getBlockZ() + ".");
            return;
        }
        if (plugin.tooCloseToArena(p.getLocation(), RADIUS + 2)) {
            p.sendMessage(ChatColor.RED + "Terlalu deket sama arena mini game lain. Jalan menjauh dulu.");
            return;
        }
        int x = p.getLocation().getBlockX(), z = p.getLocation().getBlockZ();
        for (int dx = -RADIUS - 2; dx <= RADIUS + 2; dx++) {
            for (int dz = -RADIUS - 2; dz <= RADIUS + 2; dz++) {
                for (int dy = 0; dy <= 14; dy++) {
                    if (!w.getBlockAt(x + dx, HEIGHT + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "Di atas sini udah ada block. Pindah dulu.");
                        return;
                    }
                }
            }
        }
        Location c = new Location(w, x, HEIGHT, z);
        plugin.getConfig().set("boss-arena", c);
        plugin.saveConfig();
        fill(c);
        p.sendMessage(ChatColor.GREEN + "Arena jadi! Player tinggal ketik /boss atau /minigames.");
    }

    private void fill(Location c) {
        for (int dx = -RADIUS - 2; dx <= RADIUS + 2; dx++) {
            for (int dz = -RADIUS - 2; dz <= RADIUS + 2; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                boolean post = d > RADIUS && d <= RADIUS + 1.5 && (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz));
                for (int dy = 0; dy <= 14; dy++) {
                    Material m = Material.AIR;
                    if (d <= RADIUS) {
                        if (dy == 0) m = d < 4 ? Material.MUD : (int) d % 5 == 0 ? Material.MUD_BRICKS : Material.PACKED_MUD;
                    } else if (d <= RADIUS + 1.5) {
                        if (post && dy <= 6) m = dy == 6 ? Material.SHROOMLIGHT : Material.STRIPPED_MANGROVE_LOG;
                        else if (dy <= 4) m = Material.MUD_BRICKS;
                        else m = Material.BARRIER;
                    }
                    Block b = c.getWorld().getBlockAt(c.getBlockX() + dx, c.getBlockY() + dy, c.getBlockZ() + dz);
                    if (b.getType() != m) b.setType(m, false);
                }
            }
        }
    }
}
