package id.bedwars;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapPalette;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.persistence.PersistentDataType;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * TV Block (admin only): a 4x3 screen made of maps in item frames. The idle screen shows a logo,
 * and short videos are played from zip files of image frames (plugins/BedWarsSimple/tv/videos).
 */
class Tv implements Listener {

    static class Holder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final int COLS = 4, ROWS = 3, PX = 128, W = COLS * PX, H = ROWS * PX;

    private static class Video {
        String name;
        int fps;
        final List<byte[]> frames = new ArrayList<>();
    }

    private static class Screen {
        World world;
        int ax, ay, az;
        BlockFace face;
        final int[] mapIds = new int[COLS * ROWS];
        final MapView[] views = new MapView[COLS * ROWS];
        byte[] current;
        int version = 1;
        final Map<UUID, Integer> sent = new HashMap<>();

        Location center() {
            return new Location(world, ax + 0.5, ay + 1, az + 0.5);
        }
    }

    // menggambar potongan 128x128 dari layar ke satu map, hanya kalau isinya berubah
    private static class Tile extends MapRenderer {
        private final Screen screen;
        private final int col, row;
        private final Map<UUID, Integer> drawn = new HashMap<>();

        Tile(Screen screen, int col, int row) {
            super(true);
            this.screen = screen;
            this.col = col;
            this.row = row;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void render(MapView map, MapCanvas canvas, Player player) {
            byte[] data = screen.current;
            if (data == null) return;
            Integer last = drawn.get(player.getUniqueId());
            if (last != null && last == screen.version) return;
            for (int y = 0; y < PX; y++) {
                int base = (row * PX + y) * W + col * PX;
                for (int x = 0; x < PX; x++) canvas.setPixel(x, y, data[base + x]);
            }
            drawn.put(player.getUniqueId(), screen.version);
        }
    }

    private final BedWars plugin;
    private final NamespacedKey key;
    private final File dir, videosDir, screensFile;
    private final List<Screen> screens = new ArrayList<>();
    private final Set<Integer> tvMaps = new HashSet<>();
    private byte[] idle;
    private Video playing;
    private int frameIndex, tickCount;
    private boolean loop, loading;

    Tv(BedWars plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "tv");
        this.dir = new File(plugin.getDataFolder(), "tv");
        this.videosDir = new File(dir, "videos");
        this.screensFile = new File(dir, "screens.yml");
    }

    // ---------- Hidup & mati ----------

    @SuppressWarnings("deprecation")
    void enable() {
        videosDir.mkdirs();
        loop = plugin.getConfig().getBoolean("tv.loop", true);
        try (InputStream in = plugin.getResource("tv/idle.png")) {
            if (in != null) idle = MapPalette.imageToBytes(fit(ImageIO.read(in)));
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to read the TV idle screen: " + e.getMessage());
        }
        YamlConfiguration data = YamlConfiguration.loadConfiguration(screensFile);
        ConfigurationSection root = data.getConfigurationSection("screens");
        if (root != null) {
            for (String id : root.getKeys(false)) {
                ConfigurationSection c = root.getConfigurationSection(id);
                World world = c == null ? null : Bukkit.getWorld(c.getString("world", ""));
                if (world == null) continue;
                Screen s = new Screen();
                s.world = world;
                s.ax = c.getInt("x");
                s.ay = c.getInt("y");
                s.az = c.getInt("z");
                s.face = BlockFace.valueOf(c.getString("face", "NORTH"));
                List<Integer> ids = c.getIntegerList("maps");
                boolean ok = ids.size() == COLS * ROWS;
                for (int i = 0; ok && i < ids.size(); i++) {
                    MapView view = Bukkit.getMap(ids.get(i));
                    if (view == null) {
                        ok = false;
                        break;
                    }
                    s.mapIds[i] = ids.get(i);
                    s.views[i] = view;
                }
                if (!ok) {
                    plugin.getLogger().warning("TV " + id + " skipped: its maps are missing.");
                    continue;
                }
                attach(s);
                screens.add(s);
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 1L);
    }

    void disable() {
        playing = null;
    }

    private void save() {
        YamlConfiguration data = new YamlConfiguration();
        for (int i = 0; i < screens.size(); i++) {
            Screen s = screens.get(i);
            String p = "screens." + i + ".";
            data.set(p + "world", s.world.getName());
            data.set(p + "x", s.ax);
            data.set(p + "y", s.ay);
            data.set(p + "z", s.az);
            data.set(p + "face", s.face.name());
            List<Integer> ids = new ArrayList<>();
            for (int id : s.mapIds) ids.add(id);
            data.set(p + "maps", ids);
        }
        try {
            data.save(screensFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save TV: " + e.getMessage());
        }
    }

    private void attach(Screen s) {
        s.current = idle;
        for (int i = 0; i < s.views.length; i++) {
            MapView v = s.views[i];
            for (MapRenderer r : new ArrayList<>(v.getRenderers())) v.removeRenderer(r);
            v.addRenderer(new Tile(s, i % COLS, i / COLS));
            tvMaps.add(s.mapIds[i]);
        }
    }

    // ---------- Gambar & video ----------

    private BufferedImage fit(BufferedImage src) {
        if (src.getWidth() == W && src.getHeight() == H && src.getType() == BufferedImage.TYPE_INT_RGB) return src;
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, W, H, null);
        g.dispose();
        return out;
    }

    private byte[] deflate(byte[] raw) {
        Deflater d = new Deflater(6);
        d.setInput(raw);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length / 4);
        byte[] buf = new byte[8192];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        d.end();
        return out.toByteArray();
    }

    private byte[] inflate(byte[] packed) {
        byte[] out = new byte[W * H];
        Inflater inf = new Inflater();
        inf.setInput(packed);
        try {
            int n = 0;
            while (n < out.length && !inf.finished()) {
                int got = inf.inflate(out, n, out.length - n);
                if (got == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                n += got;
            }
        } catch (DataFormatException e) {
            plugin.getLogger().warning("Corrupt TV frame: " + e.getMessage());
        } finally {
            inf.end();
        }
        return out;
    }

    private File videoFile(String name) {
        if (!name.matches("[A-Za-z0-9_\\-]{1,40}")) return null;
        File f = new File(videosDir, name + ".zip");
        return f.isFile() ? f : null;
    }

    private List<String> videoNames() {
        List<String> names = new ArrayList<>();
        File[] files = videosDir.listFiles((d, n) -> n.endsWith(".zip"));
        if (files != null) {
            for (File f : files) names.add(f.getName().substring(0, f.getName().length() - 4));
        }
        Collections.sort(names);
        return names;
    }

    @SuppressWarnings("deprecation")
    private Video readVideo(File file, String name) throws IOException {
        Video v = new Video();
        v.name = name;
        v.fps = Math.max(1, Math.min(10, plugin.getConfig().getInt("tv.fps", 5)));
        int max = Math.max(10, plugin.getConfig().getInt("tv.max-frames", 600));
        try (ZipFile zip = new ZipFile(file)) {
            List<ZipEntry> entries = new ArrayList<>();
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String n = e.getName().toLowerCase(Locale.ROOT);
                if (e.isDirectory()) continue;
                if (n.endsWith("fps.txt")) {
                    try (InputStream in = zip.getInputStream(e)) {
                        v.fps = Math.max(1, Math.min(10, Integer.parseInt(new String(in.readAllBytes()).trim())));
                    } catch (NumberFormatException ignored) {
                        // pakai fps bawaan
                    }
                } else if (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")) {
                    entries.add(e);
                }
            }
            entries.sort(Comparator.comparing(ZipEntry::getName));
            if (entries.size() > max) throw new IOException("Too long: " + entries.size() + " frames (max " + max + ")");
            for (ZipEntry e : entries) {
                try (InputStream in = zip.getInputStream(e)) {
                    BufferedImage img = ImageIO.read(in);
                    if (img == null) continue;
                    v.frames.add(deflate(MapPalette.imageToBytes(fit(img))));
                }
            }
        }
        if (v.frames.isEmpty()) throw new IOException("Empty zip, no .jpg/.png frames found");
        return v;
    }

    private void play(CommandSender who, String name) {
        File file = videoFile(name);
        if (file == null) {
            who.sendMessage(ChatColor.RED + "Video '" + name + "' not found. Check /tv list.");
            return;
        }
        if (screens.isEmpty()) {
            who.sendMessage(ChatColor.RED + "No TV yet. Place one first using the TV Block item.");
            return;
        }
        if (loading) {
            who.sendMessage(ChatColor.YELLOW + "Another video is still loading, please wait.");
            return;
        }
        loading = true;
        who.sendMessage(ChatColor.YELLOW + "Loading video " + name + "...");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Video video = null;
            String error = null;
            try {
                video = readVideo(file, name);
            } catch (IOException | RuntimeException e) {
                error = e.getMessage();
            }
            Video done = video;
            String err = error;
            Bukkit.getScheduler().runTask(plugin, () -> {
                loading = false;
                if (done == null) {
                    who.sendMessage(ChatColor.RED + "Failed to load video: " + err);
                    return;
                }
                playing = done;
                frameIndex = -1;
                who.sendMessage(ChatColor.GREEN + "Now playing video " + name + " (" + done.frames.size() + " frames, "
                        + done.fps + " fps).");
            });
        });
    }

    private void stopVideo() {
        playing = null;
        for (Screen s : screens) {
            s.current = idle;
            s.version++;
        }
    }

    // ---------- Loop utama ----------

    private void tick() {
        tickCount++;
        if (screens.isEmpty()) return;
        Video v = playing;
        if (v != null) {
            int every = Math.max(1, Math.round(20f / v.fps));
            if (tickCount % every != 0) return;
            frameIndex++;
            if (frameIndex >= v.frames.size()) {
                if (loop) {
                    frameIndex = 0;
                } else {
                    stopVideo();
                    push();
                    return;
                }
            }
            byte[] data = inflate(v.frames.get(frameIndex));
            for (Screen s : screens) {
                s.current = data;
                s.version++;
            }
            push();
        } else if (tickCount % 20 == 0) {
            push();
        }
    }

    // kirim map ke pemain yang dekat dan belum punya versi terbaru
    private void push() {
        double range = plugin.getConfig().getDouble("tv.jarak", 48);
        for (Screen s : screens) {
            Set<UUID> near = new HashSet<>();
            for (Player p : s.world.getPlayers()) {
                if (p.getLocation().distanceSquared(s.center()) > range * range) continue;
                near.add(p.getUniqueId());
                Integer last = s.sent.get(p.getUniqueId());
                if (last != null && last == s.version) continue;
                for (MapView view : s.views) p.sendMap(view);
                s.sent.put(p.getUniqueId(), s.version);
            }
            s.sent.keySet().retainAll(near);
        }
    }

    // ---------- Item & pemasangan ----------

    private ItemStack tvItem() {
        ItemStack item = new ItemStack(Material.BLACK_CONCRETE);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.AQUA + "" + ChatColor.BOLD + "TV Block");
        meta.setLore(List.of(ChatColor.GRAY + "Right-click a flat wall to place a 4x3 TV",
                ChatColor.GRAY + "Admins only"));
        meta.setItemModel(new NamespacedKey("lapindo", "tv_block"));
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, "block");
        item.setItemMeta(meta);
        return item;
    }

    private boolean isTvItem(ItemStack item) {
        return item != null && item.hasItemMeta()
                && "block".equals(item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING));
    }

    private ItemFrame frameAt(Block air) {
        for (Entity e : air.getWorld().getNearbyEntities(air.getLocation().add(0.5, 0.5, 0.5), 0.45, 0.45, 0.45)) {
            if (e instanceof ItemFrame f) return f;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlaceItem(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isTvItem(e.getItem())) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!p.hasPermission("bedwars.admin")) {
            p.sendMessage(ChatColor.RED + "Khusus admin.");
            return;
        }
        place(p, e.getClickedBlock(), e.getBlockFace());
    }

    @SuppressWarnings("deprecation")
    private void place(Player p, Block clicked, BlockFace face) {
        if (face != BlockFace.NORTH && face != BlockFace.SOUTH && face != BlockFace.EAST && face != BlockFace.WEST) {
            p.sendMessage(ChatColor.RED + "Click the side of a wall (not the top or bottom).");
            return;
        }
        int nx = face.getModX(), nz = face.getModZ();
        int rx = nz, rz = -nx; // arah kanan dari sudut pandang orang yang menghadap tembok
        Block base = clicked.getRelative(face);
        Block[] cells = new Block[COLS * ROWS];
        for (int col = 0; col < COLS; col++) {
            for (int k = 0; k < ROWS; k++) {
                Block air = base.getRelative(rx * (col - 1), k, rz * (col - 1));
                Block wall = air.getRelative(-nx, 0, -nz);
                if (!wall.getType().isSolid() || !air.getType().isAir() || frameAt(air) != null) {
                    p.sendMessage(ChatColor.RED + "The wall does not fit. You need a flat, empty wall 4 wide x 3 tall."
                            + " Click the block at the bottom center of the TV.");
                    return;
                }
                cells[(ROWS - 1 - k) * COLS + col] = air;
            }
        }
        Screen s = new Screen();
        s.world = base.getWorld();
        s.ax = base.getX();
        s.ay = base.getY();
        s.az = base.getZ();
        s.face = face;
        for (int i = 0; i < cells.length; i++) {
            MapView view = Bukkit.createMap(s.world);
            s.views[i] = view;
            s.mapIds[i] = view.getId();
        }
        attach(s);
        for (int i = 0; i < cells.length; i++) {
            ItemStack map = new ItemStack(Material.FILLED_MAP);
            MapMeta mm = (MapMeta) map.getItemMeta();
            mm.setMapView(s.views[i]);
            map.setItemMeta(mm);
            s.world.spawn(cells[i].getLocation(), ItemFrame.class, f -> {
                f.setFacingDirection(face, true);
                f.setVisible(false);
                f.setFixed(true);
                f.setInvulnerable(true);
                f.setItemDropChance(0f);
                f.setItem(map, false);
            });
        }
        screens.add(s);
        save();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (p.getGameMode() != GameMode.CREATIVE) hand.setAmount(hand.getAmount() - 1);
        p.sendMessage(ChatColor.GREEN + "TV placed! Hit the TV while sneaking to remove it, right-click for the menu.");
    }

    private Screen screenOf(Entity entity) {
        if (!(entity instanceof ItemFrame f) || !(f.getItem().getItemMeta() instanceof MapMeta mm) || !mm.hasMapView()) return null;
        int id = mm.getMapView().getId();
        if (!tvMaps.contains(id)) return null;
        for (Screen s : screens) {
            for (int mapId : s.mapIds) if (mapId == id) return s;
        }
        return null;
    }

    private void remove(Screen s) {
        for (int col = 0; col < COLS; col++) {
            for (int k = 0; k < ROWS; k++) {
                int rx = s.face.getModZ(), rz = -s.face.getModX();
                Block air = s.world.getBlockAt(s.ax + rx * (col - 1), s.ay + k, s.az + rz * (col - 1));
                for (Entity e : s.world.getNearbyEntities(air.getLocation().add(0.5, 0.5, 0.5), 0.45, 0.45, 0.45)) {
                    if (e instanceof ItemFrame && screenOf(e) == s) e.remove();
                }
            }
        }
        for (int id : s.mapIds) tvMaps.remove(id);
        screens.remove(s);
        save();
    }

    // ---------- Aturan pemain ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onClickFrame(PlayerInteractEntityEvent e) {
        if (screenOf(e.getRightClicked()) == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (e.getHand() == EquipmentSlot.HAND && p.hasPermission("bedwars.admin")) openMenu(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onHitFrame(EntityDamageByEntityEvent e) {
        Screen s = screenOf(e.getEntity());
        if (s == null) return;
        e.setCancelled(true);
        if (!(e.getDamager() instanceof Player p) || !p.hasPermission("bedwars.admin")) return;
        if (!p.isSneaking()) {
            p.sendMessage(ChatColor.YELLOW + "Sneak (shift) and hit the TV to remove it.");
            return;
        }
        remove(s);
        p.getInventory().addItem(tvItem());
        p.sendMessage(ChatColor.GREEN + "TV removed, the TV Block item is back in your inventory.");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFrameDamage(EntityDamageEvent e) {
        if (screenOf(e.getEntity()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFrameBreak(HangingBreakEvent e) {
        if (screenOf(e.getEntity()) != null) e.setCancelled(true);
    }

    // ---------- Menu admin ----------

    private void openMenu(Player p) {
        Holder holder = new Holder();
        Inventory menu = Bukkit.createInventory(holder, 27, ChatColor.DARK_AQUA + "" + ChatColor.BOLD + "TV Control");
        holder.inventory = menu;
        List<String> names = videoNames();
        for (int i = 0; i < Math.min(18, names.size()); i++) {
            boolean now = playing != null && playing.name.equals(names.get(i));
            menu.setItem(i, button(now ? Material.LIME_DYE : Material.PAPER,
                    ChatColor.AQUA + names.get(i), now ? "Now playing" : "Click to play"));
        }
        if (names.isEmpty()) {
            menu.setItem(4, button(Material.BARRIER, ChatColor.RED + "No videos yet",
                    "Put .zip files in plugins/BedWarsSimple/tv/videos"));
        }
        menu.setItem(22, button(Material.RED_CONCRETE, ChatColor.RED + "Stop", "Stop the video and show the logo"));
        menu.setItem(23, button(loop ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE,
                ChatColor.YELLOW + "Loop: " + (loop ? "ON" : "OFF"), "Click to toggle"));
        menu.setItem(26, button(Material.OAK_DOOR, ChatColor.GRAY + "Close"));
        p.openInventory(menu);
    }

    private ItemStack button(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.stream(lore).map(l -> ChatColor.GRAY + l).toList());
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !p.hasPermission("bedwars.admin")) return;
        int slot = e.getRawSlot();
        List<String> names = videoNames();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (slot >= 0 && slot < 18 && slot < names.size()) {
                p.closeInventory();
                play(p, names.get(slot));
            } else if (slot == 22) {
                stopVideo();
                p.closeInventory();
                p.sendMessage(ChatColor.YELLOW + "TV dimatikan.");
            } else if (slot == 23) {
                loop = !loop;
                openMenu(p);
            } else if (slot == 26) {
                p.closeInventory();
            }
        });
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    // ---------- Command ----------

    void command(CommandSender sender, String[] args) {
        if (!sender.hasPermission("bedwars.admin")) {
            sender.sendMessage(ChatColor.RED + "Khusus admin.");
            return;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "beri", "give" -> {
                Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : sender instanceof Player p ? p : null;
                if (target == null) {
                    sender.sendMessage(ChatColor.RED + "Player not found. /tv give <name>");
                    return;
                }
                target.getInventory().addItem(tvItem());
                sender.sendMessage(ChatColor.GREEN + "TV Block given to " + target.getName() + ".");
            }
            case "play" -> {
                if (args.length < 2) sender.sendMessage(ChatColor.YELLOW + "/tv play <video name>");
                else play(sender, args[1]);
            }
            case "stop" -> {
                stopVideo();
                sender.sendMessage(ChatColor.YELLOW + "TV dimatikan.");
            }
            case "loop" -> {
                loop = args.length > 1 ? args[1].equalsIgnoreCase("on") : !loop;
                sender.sendMessage(ChatColor.YELLOW + "Loop: " + (loop ? "ON" : "OFF"));
            }
            case "list" -> {
                List<String> names = videoNames();
                sender.sendMessage(ChatColor.AQUA + "Video: " + (names.isEmpty() ? "(none yet)" : String.join(", ", names)));
            }
            case "hapus", "remove" -> {
                if (!(sender instanceof Player p)) return;
                Screen near = null;
                double best = 15 * 15;
                for (Screen s : screens) {
                    if (!s.world.equals(p.getWorld())) continue;
                    double d = s.center().distanceSquared(p.getLocation());
                    if (d < best) {
                        best = d;
                        near = s;
                    }
                }
                if (near == null) {
                    p.sendMessage(ChatColor.RED + "No TV within 15 blocks.");
                    return;
                }
                remove(near);
                p.getInventory().addItem(tvItem());
                p.sendMessage(ChatColor.GREEN + "TV removed, the TV Block item is back in your inventory.");
            }
            default -> sender.sendMessage(ChatColor.YELLOW
                    + "/tv give [name] | /tv play <video> | /tv stop | /tv loop on/off | /tv list | /tv remove");
        }
    }
}
