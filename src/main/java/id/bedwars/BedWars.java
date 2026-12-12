package id.bedwars;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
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
        shopKey = new NamespacedKey(this, "shop");
        getServer().getPluginManager().registerEvents(this, this);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickGenerators();
            }
        }.runTaskTimer(this, 20L, 20L);
    }

    @Override
    public void onDisable() {
        endGame(null);
    }

    // ---------- Command ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Command ini cuma buat player.");
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "join" -> join(p);
            case "leave" -> leave(p);
            case "setlobby", "setspawn", "setbed", "addgen", "addshop", "buildarena", "start", "stop" -> {
                if (!p.hasPermission("bedwars.admin")) {
                    p.sendMessage(ChatColor.RED + "Khusus admin.");
                } else {
                    admin(p, sub, args);
                }
            }
            default -> p.sendMessage(ChatColor.YELLOW
                    + "/bw join | leave | start | stop | buildarena | setlobby | setspawn <tim> | setbed <tim> | addgen <iron|gold|diamond> | addshop");
        }
        return true;
    }

    private void admin(Player p, String sub, String[] args) {
        if (sub.equals("stop")) {
            endGame(null);
            p.sendMessage("Game dihentikan.");
            return;
        }
        if (running) {
            p.sendMessage(ChatColor.RED + "Game lagi jalan.");
            return;
        }
        if (sub.equals("start")) {
            start(p);
            return;
        }
        if (sub.equals("buildarena")) {
            buildArena(p);
            return;
        }
        if (sub.equals("setlobby")) {
            getConfig().set("lobby", p.getLocation());
        } else if (sub.equals("addshop")) {
            spawnShop(p.getLocation());
        } else if (sub.equals("addgen")) {
            String type = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
            if (!List.of("iron", "gold", "diamond").contains(type)) {
                p.sendMessage("Pilih: iron, gold, diamond");
                return;
            }
            getConfig().set("generators." + type + "." + System.currentTimeMillis(), p.getLocation());
        } else {
            Team team = parseTeam(args);
            if (team == null) {
                p.sendMessage("Pilih tim: red, blue, green, yellow");
                return;
            }
            if (sub.equals("setspawn")) {
                getConfig().set("teams." + team.name() + ".spawn", p.getLocation());
            } else {
                Block target = p.getTargetBlockExact(5);
                if (target == null || !Tag.BEDS.isTagged(target.getType())) {
                    p.sendMessage(ChatColor.RED + "Lihat ke bed-nya dulu.");
                    return;
                }
                getConfig().set("teams." + team.name() + ".bed", target.getLocation());
            }
        }
        saveConfig();
        p.sendMessage(ChatColor.GREEN + "Tersimpan.");
    }

    private Team parseTeam(String[] args) {
        if (args.length < 2) return null;
        for (Team t : Team.values()) {
            if (t.name().equalsIgnoreCase(args[1])) return t;
        }
        return null;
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

    private void buildArena(Player p) {
        World w = p.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) {
            p.sendMessage(ChatColor.RED + "Jalankan di overworld.");
            return;
        }
        int x = p.getLocation().getBlockX();
        int z = p.getLocation().getBlockZ();
        int y = 180;
        // jangan sampai nimpa bangunan orang
        for (int dx = -36; dx <= 36; dx++) {
            for (int dy = -2; dy <= 22; dy++) {
                for (int dz = -7; dz <= 7; dz++) {
                    if (!w.getBlockAt(x + dx, y + dy, z + dz).isEmpty()) {
                        p.sendMessage(ChatColor.RED + "Di atas sini udah ada block. Pindah dulu yang jauh.");
                        return;
                    }
                }
            }
        }

        platform(w, x, y, z, 3, Material.SMOOTH_STONE);
        platform(w, x, y + 15, z, 4, Material.GLASS);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (Math.abs(dx) != 4 && Math.abs(dz) != 4) continue;
                for (int dy = 16; dy <= 18; dy++) {
                    w.getBlockAt(x + dx, y + dy, z + dz).setType(Material.GLASS);
                }
            }
        }
        getConfig().set("lobby", new Location(w, x + 0.5, y + 16, z + 0.5));
        getConfig().set("teams", null);
        getConfig().set("generators", null);
        getConfig().set("generators.diamond.mid", new Location(w, x + 0.5, y + 1, z + 0.5));

        island(w, x - 30, y, z, Team.RED, BlockFace.EAST);
        island(w, x + 30, y, z, Team.BLUE, BlockFace.WEST);
        saveConfig();
        p.sendMessage(ChatColor.GREEN + "Arena jadi di atas kamu! Ketik /bw join, lalu /bw start (min. 2 player).");
    }

    private void platform(World w, int x, int y, int z, int radius, Material material) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                w.getBlockAt(x + dx, y, z + dz).setType(material);
            }
        }
    }

    // toMid: arah dari pulau ke tengah
    private void island(World w, int x, int y, int z, Team team, BlockFace toMid) {
        platform(w, x, y, z, 5, Material.SANDSTONE);
        int f = toMid.getModX();
        String path = "teams." + team.name();
        float yaw = f > 0 ? -90f : 90f;
        getConfig().set(path + ".spawn", new Location(w, x - f * 2 + 0.5, y + 1, z + 0.5, yaw, 0f));

        Block foot = w.getBlockAt(x + f * 2, y + 1, z);
        Material bedType = Material.valueOf(team.name() + "_BED");
        for (Bed.Part part : Bed.Part.values()) {
            Bed data = (Bed) bedType.createBlockData();
            data.setPart(part);
            data.setFacing(toMid);
            Block block = part == Bed.Part.FOOT ? foot : foot.getRelative(toMid);
            block.setBlockData(data, false);
        }
        getConfig().set(path + ".bed", foot.getLocation());

        Location gen = new Location(w, x - f * 4 + 0.5, y + 1, z + 0.5);
        getConfig().set("generators.iron." + team.name(), gen);
        getConfig().set("generators.gold." + team.name(), gen);
        spawnShop(new Location(w, x + 0.5, y + 1, z - 3.5, 0f, 0f));
    }

    // ---------- Alur game ----------

    private void join(Player p) {
        Location lobby = getConfig().getLocation("lobby");
        if (running || lobby == null || players.containsKey(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "Gak bisa join (game jalan, lobby belum diset, atau udah join).");
            return;
        }
        saved.put(p.getUniqueId(), new Saved(p.getInventory().getContents().clone(), p.getLocation(), p.getGameMode()));
        players.put(p.getUniqueId(), null);
        reset(p, GameMode.ADVENTURE);
        p.teleport(lobby);
        broadcast(p.getName() + " join (" + players.size() + " player)");
    }

    private void leave(Player p) {
        UUID id = p.getUniqueId();
        if (!players.containsKey(id)) return;
        players.remove(id);
        eliminated.remove(id);
        respawning.remove(id);
        restore(p);
        broadcast(p.getName() + " keluar.");
        checkWin();
    }

    private void start(Player admin) {
        List<Team> ready = new ArrayList<>();
        for (Team t : Team.values()) {
            if (spawnOf(t) != null && bedOf(t) != null && Tag.BEDS.isTagged(bedOf(t).getBlock().getType())) {
                ready.add(t);
            }
        }
        if (ready.size() < 2 || players.size() < 2) {
            admin.sendMessage(ChatColor.RED + "Butuh minimal 2 tim (spawn + bed) dan 2 player yang udah /bw join.");
            return;
        }
        running = true;
        seconds = 0;
        aliveBeds.clear();
        bedBackup.clear();
        List<UUID> ids = new ArrayList<>(players.keySet());
        Collections.shuffle(ids);
        for (int i = 0; i < ids.size(); i++) {
            Team team = ready.get(i % ready.size());
            players.put(ids.get(i), team);
            aliveBeds.add(team);
            Player p = Bukkit.getPlayer(ids.get(i));
            if (p == null) continue;
            spawnPlayer(p);
            p.sendMessage("Kamu tim " + team.chat + team.name());
        }
        for (Team t : aliveBeds) {
            for (Block b : bedBlocks(bedOf(t).getBlock())) {
                bedBackup.put(b.getLocation(), b.getBlockData().clone());
            }
        }
        broadcast(ChatColor.GREEN + "Game mulai!");
    }

    private void endGame(Team winner) {
        if (winner != null) {
            Bukkit.broadcastMessage(winner.chat + "Tim " + winner.name() + " menang Bed Wars!");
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
            broadcast(team.chat + p.getName() + " tereliminasi!");
            checkWin();
            return;
        }
        respawning.add(id);
        p.sendMessage("Respawn dalam 5 detik...");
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
            meta.setLore(List.of(ChatColor.GRAY + "Harga: " + o.price() + " " + o.currency().name()));
            icon.setItemMeta(meta);
            holder.inventory.setItem(i, icon);
        }
        p.openInventory(holder.inventory);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !players.containsKey(p.getUniqueId())) return;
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
            p.sendMessage(ChatColor.RED + "Resource kurang.");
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
        if (e.getInventory().getHolder() instanceof ShopHolder) e.setCancelled(true);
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
                p.sendMessage(ChatColor.RED + "Itu bed tim kamu!");
                return;
            }
            aliveBeds.remove(t);
            parts.forEach(b -> b.setType(Material.AIR, false));
            broadcast(t.chat + "Bed tim " + t.name() + " dihancurin " + p.getName() + "!");
        }
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        if (running) e.blockList().removeIf(b -> !placed.contains(b.getLocation()));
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
