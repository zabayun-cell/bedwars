package id.bedwars;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

/** Random SMP events: 15 minutes each, 1 hour cooldown, shuffled order. No rewards. */
class ServerEvents implements Listener {

    private static final int DURATION = 15 * 60, COOLDOWN = 60 * 60, WARNING = 30, MAX_ZOMBIES = 30;

    private enum Type {
        ASAM("acid", "Acid Rain", "Find a roof! The rain can kill you", BarColor.GREEN),
        METEOR("meteor", "Meteor Shower", "Stay away from the fire circles!", BarColor.RED),
        ZOMBIE("zombie", "Zombie Invasion", "Survive!", BarColor.GREEN),
        DARAH("blood", "Blood Moon", "Monsters are stronger", BarColor.RED),
        GRAVITASI("gravity", "Low Gravity", "Jump high!", BarColor.BLUE),
        UKURAN("size", "Tiny / Giant", "Your body size is randomized", BarColor.PINK);

        final String alias, title, hint;
        final BarColor color;

        Type(String alias, String title, String hint, BarColor color) {
            this.alias = alias;
            this.title = title;
            this.hint = hint;
            this.color = color;
        }
    }

    private final BedWars plugin;
    private final NamespacedKey mobKey, sizeKey, gravityKey;
    private final Random random = new Random();
    private final Deque<Type> bag = new ArrayDeque<>(); // semua kebagian dulu baru diacak ulang
    private final List<Entity> zombies = new ArrayList<>();
    private final Set<UUID> acidDeaths = new HashSet<>();
    private Type current, last;
    private boolean warning;
    private int timer = COOLDOWN, elapsed, run;
    private BossBar bar;

    ServerEvents(BedWars plugin) {
        this.plugin = plugin;
        this.mobKey = new NamespacedKey(plugin, "event-mob");
        this.sizeKey = new NamespacedKey(plugin, "event-size");
        this.gravityKey = new NamespacedKey(plugin, "event-gravity");
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20L, 20L);
    }

    // ---------- Command ----------

    void command(CommandSender sender, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (sub.isEmpty()) {
            sender.sendMessage(ChatColor.GOLD + status());
            return;
        }
        if (!sender.hasPermission("bedwars.admin")) {
            sender.sendMessage(ChatColor.RED + "Admins only.");
            return;
        }
        switch (sub) {
            case "on", "off" -> {
                plugin.getConfig().set("event-enabled", sub.equals("on"));
                plugin.saveConfig();
                timer = COOLDOWN;
                sender.sendMessage("Automatic event schedule: " + sub.toUpperCase(Locale.ROOT));
            }
            case "stop" -> {
                if (current == null) sender.sendMessage("No event is running.");
                else end();
            }
            case "mulai", "start" -> {
                Type type = null;
                for (Type t : Type.values()) {
                    if (args.length > 1 && (t.name().equalsIgnoreCase(args[1]) || t.alias.equalsIgnoreCase(args[1]))) type = t;
                }
                if (type == null) {
                    sender.sendMessage(ChatColor.YELLOW + "/event start <acid|meteor|zombie|blood|gravity|size>");
                } else if (current != null) {
                    sender.sendMessage(ChatColor.RED + "An event is already running. Use /event stop first.");
                } else {
                    announce(type);
                }
            }
            default -> sender.sendMessage(ChatColor.YELLOW + "/event | /event on | off | stop | start <name>");
        }
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("event-enabled", true);
    }

    private String status() {
        if (current != null) return "Event: " + current.title + " (" + clock(timer) + " left" + (warning ? " until start)" : ")");
        if (!enabled()) return "The event schedule is turned off.";
        return "Next event in " + clock(timer);
    }

    private String clock(int seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    // ---------- Jadwal ----------

    private void second() {
        timer--;
        if (current == null) {
            if (!enabled() || timer > 0) return;
            if (Bukkit.getOnlinePlayers().isEmpty()) {
                timer = 60;
                return;
            }
            announce(nextType());
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) bar.addPlayer(p);
        if (warning) {
            bar.setTitle(current.title + " starts in " + Math.max(0, timer) + " seconds");
            bar.setProgress(Math.max(0, Math.min(1, timer / (double) WARNING)));
            if (timer <= 0) begin();
            return;
        }
        if (timer <= 0) {
            end();
            return;
        }
        elapsed++;
        bar.setTitle(current.title + " | " + clock(timer));
        bar.setProgress(Math.max(0, Math.min(1, timer / (double) DURATION)));
        tickEvent();
    }

    private Type nextType() {
        if (bag.isEmpty()) {
            List<Type> all = new ArrayList<>(List.of(Type.values()));
            do {
                Collections.shuffle(all);
            } while (all.get(0) == last);
            bag.addAll(all);
        }
        return bag.poll();
    }

    private void announce(Type type) {
        current = type;
        last = type;
        warning = true;
        timer = WARNING;
        run++;
        bar = Bukkit.createBossBar(type.title, type.color, BarStyle.SOLID);
        Bukkit.broadcastMessage(ChatColor.GOLD + "[Event] " + type.title + " starts in 30 seconds! " + type.hint);
        for (Player p : Bukkit.getOnlinePlayers()) {
            bar.addPlayer(p);
            p.sendTitle(ChatColor.GOLD + type.title, type.hint, 10, 60, 10);
            p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.7f);
        }
    }

    private void begin() {
        warning = false;
        timer = DURATION;
        elapsed = 0;
        for (World w : overworlds()) {
            if (current == Type.ASAM) w.setStorm(true);
            if (current == Type.DARAH) w.setTime(18000);
        }
        Bukkit.broadcastMessage(ChatColor.RED + "[Event] " + current.title + " HAS STARTED!");
    }

    private void end() {
        Type ended = current;
        boolean started = !warning;
        current = null;
        warning = false;
        timer = COOLDOWN;
        run++;
        if (bar != null) bar.removeAll();
        bar = null;
        zombies.forEach(Entity::remove);
        zombies.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            resetSize(p);
            resetGravity(p);
        }
        if (started) {
            for (World w : overworlds()) {
                if (ended == Type.ASAM) w.setStorm(false);
                if (ended == Type.DARAH) w.setTime(0);
            }
        }
        Bukkit.broadcastMessage(ChatColor.GREEN + "[Event] " + ended.title + " has ended.");
    }

    // dipanggil waktu plugin mati
    void stop() {
        if (current != null) end();
    }

    private List<World> overworlds() {
        return Bukkit.getWorlds().stream().filter(w -> w.getEnvironment() == World.Environment.NORMAL).toList();
    }

    // yang lagi main mini game, creative, dan penonton gak ikut
    private boolean affected(Player p) {
        return !p.isDead() && !plugin.isBusy(p.getUniqueId())
                && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE);
    }

    private boolean outdoors(Player p) {
        return p.getWorld().getEnvironment() == World.Environment.NORMAL
                && p.getWorld().getHighestBlockYAt(p.getLocation()) < p.getEyeLocation().getBlockY();
    }

    // ---------- Isi event ----------

    private void tickEvent() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!affected(p)) {
                resetSize(p);
                resetGravity(p);
                continue;
            }
            switch (current) {
                case ASAM -> acid(p);
                case METEOR -> {
                    if (elapsed % 10 == 0 && p.getWorld().getEnvironment() == World.Environment.NORMAL) meteor(p);
                }
                case ZOMBIE -> {
                    if (elapsed % 60 == 1) invade(p);
                }
                case GRAVITASI -> lowGravity(p);
                case UKURAN -> {
                    if (elapsed % 180 == 1 || sizeModifier(p) == null) resize(p);
                }
                case DARAH -> {
                }
            }
        }
        if (current == Type.DARAH && elapsed % 5 == 0) overworlds().forEach(w -> w.setTime(18000));
    }

    private void acid(Player p) {
        if (!outdoors(p)) return;
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 2, 0), 12, 0.8, 0.5, 0.8, 0);
        if (elapsed % 2 != 0) return;
        p.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.5f, 1.4f);
        p.sendTitle("", ChatColor.GREEN + "Caught in the acid rain! Find a roof!", 0, 30, 5);
        if (p.getHealth() > 2) {
            p.setHealth(p.getHealth() - 2);
        } else {
            acidDeaths.add(p.getUniqueId());
            p.setHealth(0);
        }
    }

    private void meteor(Player p) {
        Location near = p.getLocation().add(random.nextInt(17) - 8, 0, random.nextInt(17) - 8);
        Block ground = p.getWorld().getHighestBlockAt(near);
        Location target = ground.getLocation().add(0.5, 1, 0.5);
        int forRun = run;
        for (int delay = 0; delay < 60; delay += 10) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (forRun != run) return;
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12;
                    target.getWorld().spawnParticle(Particle.FLAME,
                            target.clone().add(Math.cos(a) * 3, 0.2, Math.sin(a) * 3), 1, 0, 0, 0, 0);
                }
                target.getWorld().spawnParticle(Particle.LAVA, target.clone().add(0, 12, 0), 6, 0.3, 2, 0.3, 0);
            }, delay);
        }
        // cuma efek dan damage, bangunan gak rusak
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (forRun != run) return;
            target.getWorld().spawnParticle(Particle.EXPLOSION, target, 8, 1.2, 0.8, 1.2, 0);
            target.getWorld().playSound(target, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.8f);
            for (Player other : target.getWorld().getPlayers()) {
                if (affected(other) && other.getLocation().distanceSquared(target) <= 9) other.damage(8);
            }
        }, 60L);
    }

    private void invade(Player p) {
        World w = p.getWorld();
        zombies.removeIf(z -> !z.isValid());
        if (w.getEnvironment() != World.Environment.NORMAL || w.getDifficulty() == Difficulty.PEACEFUL) return;
        for (int i = 0; i < 3 && zombies.size() < MAX_ZOMBIES; i++) {
            double angle = random.nextDouble() * 2 * Math.PI, distance = 10 + random.nextInt(7);
            Location at = p.getLocation().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
            Block ground = w.getHighestBlockAt(at);
            if (Math.abs(ground.getY() - p.getLocation().getBlockY()) > 8 || ground.isLiquid()) continue;
            Husk husk = w.spawn(ground.getLocation().add(0.5, 1, 0.5), Husk.class, h -> {
                h.getPersistentDataContainer().set(mobKey, PersistentDataType.BYTE, (byte) 1);
                h.setPersistent(false);
                h.setCanPickupItems(false);
                h.setCanBreakDoors(false);
            });
            if (!husk.isValid()) continue;
            husk.setTarget(p);
            zombies.add(husk);
        }
    }

    // ---------- Gravitasi ----------

    private void lowGravity(Player p) {
        modify(p, Attribute.GRAVITY, -0.75);               // gravitasi tinggal 25%
        modify(p, Attribute.FALL_DAMAGE_MULTIPLIER, -1);   // jatuh gak sakit
        if (elapsed % 30 == 1) p.sendTitle("", ChatColor.AQUA + "Low gravity! Try jumping", 5, 40, 10);
    }

    private void modify(Player p, Attribute attribute, double amount) {
        AttributeInstance instance = p.getAttribute(attribute);
        if (instance == null || instance.getModifiers().stream().anyMatch(m -> m.getKey().equals(gravityKey))) return;
        instance.addTransientModifier(new AttributeModifier(gravityKey, amount,
                AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
    }

    private void resetGravity(Player p) {
        boolean had = false;
        for (Attribute attribute : new Attribute[]{Attribute.GRAVITY, Attribute.FALL_DAMAGE_MULTIPLIER}) {
            AttributeInstance instance = p.getAttribute(attribute);
            if (instance == null) continue;
            for (AttributeModifier modifier : new ArrayList<>(instance.getModifiers())) {
                if (!modifier.getKey().equals(gravityKey)) continue;
                instance.removeModifier(modifier);
                had = true;
            }
        }
        // yang lagi melayang waktu event selesai turunnya pelan
        if (had && !plugin.isBusy(p.getUniqueId())) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 200, 0, false, false));
        }
    }

    // ---------- Ukuran ----------

    private AttributeModifier sizeModifier(Player p) {
        AttributeInstance scale = p.getAttribute(Attribute.SCALE);
        if (scale == null) return null;
        return scale.getModifiers().stream().filter(m -> m.getKey().equals(sizeKey)).findFirst().orElse(null);
    }

    private void resetSize(Player p) {
        AttributeModifier modifier = sizeModifier(p);
        if (modifier != null) p.getAttribute(Attribute.SCALE).removeModifier(modifier);
    }

    private void resize(Player p) {
        resetSize(p);
        boolean small = random.nextBoolean();
        double size = small ? 0.4 + random.nextDouble() * 0.3 : 1.25 + random.nextDouble() * 0.25;
        // transient: gak ikut tersimpan di data player
        p.getAttribute(Attribute.SCALE).addTransientModifier(new AttributeModifier(sizeKey, size - 1,
                AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
        p.sendTitle(small ? ChatColor.AQUA + "YOU SHRANK!" : ChatColor.GOLD + "YOU ARE A GIANT!", "", 5, 30, 5);
    }

    // ---------- Aturan ----------

    private boolean eventMob(Entity e) {
        return e.getPersistentDataContainer().has(mobKey, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (!acidDeaths.remove(p.getUniqueId())) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setDeathMessage(p.getName() + " melted in the acid rain");
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        // raksasa gak boleh mati kejepit gara-gara event
        if (e.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION && e.getEntity() instanceof Player p
                && sizeModifier(p) != null) {
            e.setCancelled(true);
        }
    }

    // zombie event cuma ngincer player, villager dan hewan aman
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent e) {
        if (eventMob(e.getEntity()) && e.getTarget() != null
                && !(e.getTarget() instanceof Player p && affected(p))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMobAttack(EntityDamageByEntityEvent e) {
        if (eventMob(e.getDamager()) && !(e.getEntity() instanceof Player)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMobBlock(EntityChangeBlockEvent e) {
        if (eventMob(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        if (!eventMob(e.getEntity())) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (current != Type.DARAH || warning || e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL
                || !(e.getEntity() instanceof Monster monster)) return;
        AttributeInstance health = monster.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(health.getBaseValue() * 1.5);
            monster.setHealth(health.getValue());
        }
        monster.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, DURATION * 20, 0));
        monster.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, DURATION * 20, 0));
    }

    @EventHandler(ignoreCancelled = true)
    public void onSleep(PlayerBedEnterEvent e) {
        if (current == Type.DARAH && !warning) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "You cannot sleep during the Blood Moon.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        resetSize(e.getPlayer());
        resetGravity(e.getPlayer());
        acidDeaths.remove(e.getPlayer().getUniqueId());
    }
}
