package id.lapindo.market;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;

public final class AuctionManager {
    public record Listing(UUID id, UUID seller, String sellerName, ItemStack item,
                          double price, long createdAt, long expiresAt) {}

    private final LapindoMarket plugin;
    private final File file;
    private final Map<UUID, Listing> listings = new LinkedHashMap<>();
    private final Map<UUID, List<ItemStack>> claims = new HashMap<>();

    AuctionManager(LapindoMarket plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "auction.yml");
    }

    // ---------- penyimpanan ----------

    public void load() {
        listings.clear();
        claims.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);

        ConfigurationSection ls = y.getConfigurationSection("listings");
        if (ls != null) {
            for (String key : ls.getKeys(false)) {
                ConfigurationSection s = ls.getConfigurationSection(key);
                if (s == null) continue;
                ItemStack item = s.getItemStack("item");
                String seller = s.getString("seller");
                if (item == null || seller == null) continue;
                try {
                    UUID id = UUID.fromString(key);
                    listings.put(id, new Listing(id, UUID.fromString(seller), s.getString("seller-name", "?"),
                            item, s.getDouble("price"), s.getLong("created"), s.getLong("expires")));
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("auction.yml: listing rusak dilewati: " + key);
                }
            }
        }

        ConfigurationSection cs = y.getConfigurationSection("claims");
        if (cs != null) {
            for (String key : cs.getKeys(false)) {
                List<?> raw = cs.getList(key);
                if (raw == null) continue;
                List<ItemStack> items = new ArrayList<>();
                for (Object o : raw) if (o instanceof ItemStack it) items.add(it);
                try {
                    if (!items.isEmpty()) claims.put(UUID.fromString(key), items);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        plugin.getLogger().info("Auction: " + listings.size() + " listing dimuat.");
    }

    /** Disimpan langsung setiap ada transaksi supaya tidak ada duplikasi item kalau server crash. */
    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Listing l : listings.values()) {
            String p = "listings." + l.id();
            y.set(p + ".seller", l.seller().toString());
            y.set(p + ".seller-name", l.sellerName());
            y.set(p + ".price", l.price());
            y.set(p + ".created", l.createdAt());
            y.set(p + ".expires", l.expiresAt());
            y.set(p + ".item", l.item());
        }
        for (Map.Entry<UUID, List<ItemStack>> e : claims.entrySet()) {
            if (!e.getValue().isEmpty()) y.set("claims." + e.getKey(), e.getValue());
        }
        try {
            plugin.getDataFolder().mkdirs();
            File tmp = new File(plugin.getDataFolder(), "auction.yml.tmp");
            y.save(tmp);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            plugin.getLogger().severe("Gagal menyimpan auction.yml: " + ex.getMessage());
        }
    }

    // ---------- query ----------

    public List<Listing> active() {
        List<Listing> l = new ArrayList<>(listings.values());
        l.sort(Comparator.comparingLong(Listing::createdAt).reversed());
        return l;
    }

    public List<Listing> of(UUID seller) {
        return active().stream().filter(x -> x.seller().equals(seller)).toList();
    }

    public int claimCount(UUID player) {
        return claims.getOrDefault(player, List.of()).size();
    }

    // ---------- aksi ----------

    /** @return pesan error, atau null kalau sukses */
    public String create(Player p, ItemStack hand, double price) {
        Economy eco = plugin.economy();
        if (eco == null) return "Plugin ekonomi belum aktif.";
        if (hand == null || hand.getType().isAir()) return "Pegang item yang mau dijual dulu.";
        if (!Double.isFinite(price)) return "Harga tidak valid.";

        FileConfiguration c = plugin.getConfig();
        double min = c.getDouble("auction.min-price", 1);
        double max = c.getDouble("auction.max-price", 1_000_000_000);
        if (price < min || price > max) {
            return "Harga harus antara " + plugin.money(min) + " dan " + plugin.money(max) + ".";
        }
        int limit = Math.min(45, c.getInt("auction.max-listings-per-player", 10));
        if (of(p.getUniqueId()).size() >= limit) return "Listing lo sudah penuh (max " + limit + ").";

        double fee = Util.round2(price * c.getDouble("auction.listing-fee-percent", 0) / 100.0);
        if (fee > 0) {
            if (!eco.has(p, fee)) return "Duit lo kurang buat biaya listing (" + plugin.money(fee) + ").";
            EconomyResponse r = eco.withdrawPlayer(p, fee);
            if (!r.transactionSuccess()) return "Gagal bayar biaya listing.";
        }

        ItemStack copy = hand.clone();
        p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));

        long now = System.currentTimeMillis();
        long dur = (long) (c.getDouble("auction.duration-hours", 48) * 3_600_000.0);
        Listing l = new Listing(UUID.randomUUID(), p.getUniqueId(), p.getName(), copy, price, now, now + dur);
        listings.put(l.id(), l);
        save();
        return null;
    }

    /** @return pesan error, atau null kalau sukses */
    public String buy(Player buyer, UUID id) {
        Economy eco = plugin.economy();
        if (eco == null) return "Plugin ekonomi belum aktif.";

        Listing l = listings.get(id);
        if (l == null) return "Barang itu sudah terjual atau dibatalkan.";
        if (l.seller().equals(buyer.getUniqueId())) return "Itu barang lo sendiri. Pakai /ah mine buat batalin.";
        if (l.expiresAt() <= System.currentTimeMillis()) {
            expire();
            return "Listing itu sudah kadaluarsa.";
        }
        if (!eco.has(buyer, l.price())) return "Duit lo kurang.";

        EconomyResponse w = eco.withdrawPlayer(buyer, l.price());
        if (!w.transactionSuccess()) return "Pembayaran gagal.";

        double tax = Util.round2(l.price() * plugin.getConfig().getDouble("auction.sales-tax-percent", 5) / 100.0);
        double payout = Util.round2(l.price() - tax);
        EconomyResponse d = eco.depositPlayer(Bukkit.getOfflinePlayer(l.seller()), payout);
        if (!d.transactionSuccess()) {
            eco.depositPlayer(buyer, l.price());
            return "Gagal membayar penjual, transaksi dibatalkan.";
        }

        listings.remove(id);
        giveOrClaim(buyer, l.item().clone());
        save();

        Player seller = Bukkit.getPlayer(l.seller());
        if (seller != null) {
            plugin.msg(seller, "<green>" + buyer.getName() + " beli <white>" + l.item().getAmount() + "x "
                    + Util.pretty(l.item().getType()) + "<green> lo. Dapat <white>" + plugin.money(payout)
                    + "<green> (pajak " + plugin.money(tax) + ").");
        }
        return null;
    }

    /** @return pesan error, atau null kalau sukses */
    public String cancel(Player p, UUID id) {
        Listing l = listings.get(id);
        if (l == null) return "Listing itu sudah tidak ada.";
        if (!l.seller().equals(p.getUniqueId())) return "Itu bukan listing lo.";
        listings.remove(id);
        giveOrClaim(p, l.item().clone());
        save();
        return null;
    }

    /** Ambil semua item di tempat klaim. @return jumlah stack yang berhasil diambil */
    public int claimAll(Player p) {
        List<ItemStack> list = claims.get(p.getUniqueId());
        if (list == null || list.isEmpty()) return 0;

        List<ItemStack> remain = new ArrayList<>();
        int got = 0;
        for (ItemStack it : list) {
            Map<Integer, ItemStack> left = p.getInventory().addItem(it);
            if (left.isEmpty()) got++;
            else remain.addAll(left.values());
        }
        if (remain.isEmpty()) claims.remove(p.getUniqueId());
        else claims.put(p.getUniqueId(), remain);
        save();
        return got;
    }

    private void giveOrClaim(Player p, ItemStack item) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(item);
        if (!left.isEmpty()) {
            for (ItemStack x : left.values()) addClaim(p.getUniqueId(), x);
            plugin.msg(p, "<yellow>Inventory penuh. Sisa item disimpan, ambil pakai <white>/ah claim<yellow>.");
        }
    }

    private void addClaim(UUID player, ItemStack item) {
        claims.computeIfAbsent(player, k -> new ArrayList<>()).add(item);
    }

    // ---------- kadaluarsa ----------

    public void startExpiryTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::expire, 20L * 30, 20L * 60);
    }

    private void expire() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        Iterator<Listing> it = listings.values().iterator();
        while (it.hasNext()) {
            Listing l = it.next();
            if (l.expiresAt() > now) continue;
            it.remove();
            addClaim(l.seller(), l.item());
            changed = true;
            Player seller = Bukkit.getPlayer(l.seller());
            if (seller != null) {
                plugin.msg(seller, "<yellow>Listing <white>" + Util.pretty(l.item().getType())
                        + "<yellow> lo kadaluarsa. Ambil pakai <white>/ah claim<yellow>.");
            }
        }
        if (changed) save();
    }
}
