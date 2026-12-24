package id.bedwars;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Banner;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Three custom items: TNT Bow, Undo Sword, Redo Shield. */
class Items implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final int HISTORY = 13; // 13 sampel x 5 tick = 3 detik

    private final BedWars plugin;
    private final NamespacedKey idKey, expireKey, tntKey;
    private final Map<UUID, ArrayDeque<Location>> history = new HashMap<>();
    private final Map<UUID, Long> bowCooldown = new HashMap<>();

    Items(BedWars plugin) {
        this.plugin = plugin;
        idKey = new NamespacedKey(plugin, "item");
        expireKey = new NamespacedKey(plugin, "expire");
        tntKey = new NamespacedKey(plugin, "tnt");
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::sample, 5L, 5L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::scanAll, 100L, 100L);
    }

    // ---------- Pembuatan item ----------

    private static Component text(String legacy) {
        return LEGACY.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }

    private static List<Component> lore(String... lines) {
        return java.util.Arrays.stream(lines).map(Items::text).toList();
    }

    ItemStack busur() {
        ItemStack item = new ItemStack(Material.BOW);
        ItemMeta m = item.getItemMeta();
        m.displayName(text("&c&lTNT Bow"));
        m.lore(lore("&7Arrows explode with the power of TNT!", "&7Breaks blocks and knocks enemies back.", "", "&eCooldown: 3 seconds", "&8Cannot be used in mini games"));
        m.addEnchant(Enchantment.INFINITY, 1, true);
        m.setItemModel(new NamespacedKey("lapindo", "tnt_bow"));
        m.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, "tnt_bow");
        item.setItemMeta(m);
        return item;
    }

    ItemStack pedang(long expire) {
        ItemStack item = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta m = item.getItemMeta();
        m.displayName(text("&d&lUndo Sword"));
        m.lore(undoLore(expire));
        m.addEnchant(Enchantment.SHARPNESS, 3, true);
        m.setUnbreakable(true);
        m.setItemModel(new NamespacedKey("lapindo", "undo_sword"));
        PersistentDataContainer pdc = m.getPersistentDataContainer();
        pdc.set(idKey, PersistentDataType.STRING, "undo_sword");
        pdc.set(expireKey, PersistentDataType.LONG, expire);
        item.setItemMeta(m);
        return item;
    }

    ItemStack pedangBaru() {
        long days = plugin.getConfig().getLong("pedang-undo-hari", 3);
        return pedang(System.currentTimeMillis() + days * 86_400_000L);
    }

    private List<Component> undoLore(long expire) {
        return lore("&7Enemies you hit can be &dpulled back", "&7to where they were 3 seconds ago.", "&d20% &7chance on each hit.", "",
                "&7Breaks in: &c" + remaining(expire), "&8Cannot be dropped");
    }

    ItemStack shield() {
        ItemStack item = new ItemStack(Material.SHIELD);
        BlockStateMeta m = (BlockStateMeta) item.getItemMeta();
        Banner banner = (Banner) m.getBlockState();
        banner.setBaseColor(DyeColor.BLUE);
        banner.addPattern(new Pattern(DyeColor.WHITE, PatternType.BORDER));
        m.setBlockState(banner);
        m.displayName(text("&9&lShield Redo"));
        m.lore(lore("&7While held in your off hand,", "&7the &dUndo Sword &7effect on you is blocked.", "", "&8Cannot be repaired"));
        m.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, "redo_shield");
        item.setItemMeta(m);
        return item;
    }

    private static String remaining(long expire) {
        long s = Math.max(0, (expire - System.currentTimeMillis()) / 1000);
        long d = s / 86400, h = s % 86400 / 3600, mnt = s % 3600 / 60;
        if (d > 0) return d + " days " + h + " hours";
        if (h > 0) return h + " hours " + mnt + " minutes";
        return Math.max(1, mnt) + " minutes";
    }

    // ---------- Baca item ----------

    String id(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }

    private boolean is(ItemStack item, String id) {
        return id.equals(id(item));
    }

    private boolean expired(ItemStack item) {
        if (!is(item, "undo_sword")) return false;
        Long e = item.getItemMeta().getPersistentDataContainer().get(expireKey, PersistentDataType.LONG);
        return e != null && System.currentTimeMillis() >= e;
    }

    // ---------- Busur TNT ----------

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p) || !is(e.getBow(), "tnt_bow")) return;
        if (plugin.isBusy(p.getUniqueId())) {
            e.setCancelled(true);
            p.sendMessage("§cThe TNT Bow cannot be used in mini games.");
            return;
        }
        long now = System.currentTimeMillis();
        long until = bowCooldown.getOrDefault(p.getUniqueId(), 0L);
        if (now < until) {
            e.setCancelled(true);
            p.sendActionBar(text("&cCooldown " + String.format("%.1f", (until - now) / 1000.0) + " seconds"));
            return;
        }
        bowCooldown.put(p.getUniqueId(), now + 3000);
        e.getProjectile().getPersistentDataContainer().set(tntKey, PersistentDataType.BYTE, (byte) 1);
    }

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        Projectile proj = e.getEntity();
        if (!proj.getPersistentDataContainer().has(tntKey, PersistentDataType.BYTE)) return;
        Location at = e.getHitEntity() != null ? e.getHitEntity().getLocation() : proj.getLocation();
        Entity source = proj.getShooter() instanceof Entity en ? en : null;
        proj.remove();
        float power = (float) plugin.getConfig().getDouble("busur-tnt-kekuatan", 4.0);
        at.getWorld().createExplosion(at, power, false, true, source);
    }

    // ---------- Pedang Undo ----------

    private void sample() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            ArrayDeque<Location> dq = history.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
            dq.addLast(p.getLocation());
            while (dq.size() > HISTORY) dq.removeFirst();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        history.remove(e.getPlayer().getUniqueId());
        bowCooldown.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUndoHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player attacker) || !(e.getEntity() instanceof Player victim)) return;
        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        if (!is(weapon, "undo_sword") || expired(weapon)) return;
        if (plugin.isBusy(attacker.getUniqueId()) || plugin.isBusy(victim.getUniqueId())) return;
        if (ThreadLocalRandom.current().nextDouble() >= plugin.getConfig().getDouble("pedang-undo-peluang", 0.20)) return;
        if (is(victim.getInventory().getItemInOffHand(), "redo_shield")) {
            attacker.sendMessage("§9The Undo attack was blocked by the Redo Shield!");
            victim.sendMessage("§9Your Redo Shield blocked an Undo attack!");
            victim.getWorld().playSound(victim.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1.5f);
            victim.getWorld().spawnParticle(Particle.ENCHANT, victim.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.5);
            return;
        }
        ArrayDeque<Location> dq = history.get(victim.getUniqueId());
        if (dq == null || dq.size() < HISTORY) return;
        Location past = dq.peekFirst().clone();
        if (past.getWorld() != victim.getWorld() || past.distanceSquared(victim.getLocation()) < 1) return;
        Location now = victim.getLocation();
        Bukkit.getScheduler().runTask(plugin, () -> {
            victim.teleport(past);
            victim.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
        });
        now.getWorld().spawnParticle(Particle.REVERSE_PORTAL, now.add(0, 1, 0), 50, 0.4, 0.8, 0.4, 0.2);
        past.getWorld().playSound(past, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.6f);
        victim.sendMessage("§dYou were rewound by the Undo Sword!");
        attacker.sendMessage("§dUndo! " + victim.getName() + " was pulled back to their position from 3 seconds ago.");
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (is(e.getItemDrop().getItemStack(), "undo_sword")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage("§cThe Undo Sword cannot be dropped.");
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        ItemStack cur = e.getCurrentItem();
        if (expired(cur)) {
            e.setCurrentItem(null);
            e.setCancelled(true);
            e.getWhoClicked().sendMessage("§cYour Undo Sword has broken.");
            return;
        }
        boolean dropClick = e.getClick() == ClickType.DROP || e.getClick() == ClickType.CONTROL_DROP;
        boolean outside = e.getSlotType() == org.bukkit.event.inventory.InventoryType.SlotType.OUTSIDE;
        if ((dropClick && is(cur, "undo_sword")) || (outside && is(e.getCursor(), "undo_sword"))) {
            e.setCancelled(true);
            e.getWhoClicked().sendMessage("§cThe Undo Sword cannot be dropped.");
        }
    }

    @EventHandler
    public void onSpawn(ItemSpawnEvent e) {
        Item entity = e.getEntity();
        if (is(entity.getItemStack(), "undo_sword")) {
            entity.setUnlimitedLifetime(true);
            entity.setInvulnerable(true);
        }
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (expired(e.getItem().getItemStack())) {
            e.setCancelled(true);
            e.getItem().remove();
        }
    }

    private void scanAll() {
        for (Player p : Bukkit.getOnlinePlayers()) scan(p);
    }

    private void scan(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (!is(item, "undo_sword")) continue;
            Long exp = item.getItemMeta().getPersistentDataContainer().get(expireKey, PersistentDataType.LONG);
            if (exp == null) continue;
            if (System.currentTimeMillis() >= exp) {
                inv.setItem(i, null);
                p.sendMessage("§cYour Undo Sword broke!");
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
                continue;
            }
            ItemMeta m = item.getItemMeta();
            List<Component> fresh = undoLore(exp);
            if (!fresh.equals(m.lore())) {
                m.lore(fresh);
                item.setItemMeta(m);
            }
        }
    }

    // ---------- Redo Shield: cannot be repaired ----------

    @EventHandler
    public void onAnvil(PrepareAnvilEvent e) {
        if (is(e.getInventory().getFirstItem(), "redo_shield") || is(e.getInventory().getSecondItem(), "redo_shield")) {
            e.setResult(null);
        }
    }

    @EventHandler
    public void onGrindstone(PrepareGrindstoneEvent e) {
        if (is(e.getInventory().getUpperItem(), "redo_shield") || is(e.getInventory().getLowerItem(), "redo_shield")) {
            e.setResult(null);
        }
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (is(it, "redo_shield")) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onMend(PlayerItemMendEvent e) {
        if (is(e.getItem(), "redo_shield")) e.setCancelled(true);
    }
}
