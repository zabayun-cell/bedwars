package id.lapindo.market;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

public final class LapindoMarket extends JavaPlugin {
    private Economy economy;
    private SellManager sell;
    private ShopManager shop;
    private AuctionManager auction;
    private Menus menus;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        ensureFile("config.yml", "config-version", 2);
        reloadConfig();
        ensureFile("shop.yml", "version", 4);

        ensurePrices();
        sell = new SellManager(this);
        sell.load();
        shop = new ShopManager(this);
        shop.load();
        auction = new AuctionManager(this);
        auction.load();
        menus = new Menus(this);

        getServer().getPluginManager().registerEvents(new MenuListener(this), this);
        auction.startExpiryTask();

        SellCommand sellCmd = new SellCommand(this);
        register("sell", sellCmd);
        register("worth", sellCmd);
        register("setprice", new SetPriceCommand(this));
        register("shop", new ShopCommand(this));
        register("ah", new AhCommand(this));

        getLogger().info("LapindoMarket enabled.");
    }

    @Override
    public void onDisable() {
        // tutup menu jual supaya item pemain dikembalikan
        for (org.bukkit.entity.Player pl : getServer().getOnlinePlayers()) {
            if (pl.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuHolder h
                    && h.type == MenuHolder.Type.SELL) {
                pl.closeInventory();
            }
        }
        if (auction != null) auction.save();
    }

    /**
     * Pastikan file config ada dan versinya terbaru. Kalau masih versi lama,
     * file lama dipindah ke <nama>.old lalu diganti file bawaan yang baru.
     */
    private void ensureFile(String name, String versionKey, int version) {
        File f = new File(getDataFolder(), name);
        if (f.exists()) {
            int have = YamlConfiguration.loadConfiguration(f).getInt(versionKey, 1);
            if (have >= version) return;
            try {
                Files.move(f.toPath(), new File(getDataFolder(), name + ".old").toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
                getLogger().warning(name + " is an old version; moved to " + name + ".old and using the new default.");
            } catch (IOException e) {
                getLogger().warning("Failed to update " + name + ": " + e.getMessage());
                return;
            }
        }
        saveResource(name, false);
    }

    /** Buat prices.yml (harga semua item) kalau belum ada atau versinya lama. */
    private void ensurePrices() {
        File f = new File(getDataFolder(), "prices.yml");
        if (f.exists()) {
            if (YamlConfiguration.loadConfiguration(f).getInt("version", 1) >= PriceGenerator.VERSION) return;
            try {
                Files.move(f.toPath(), new File(getDataFolder(), "prices.yml.old").toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                getLogger().warning("Failed to move old prices.yml: " + e.getMessage());
                return;
            }
        }
        try {
            java.util.List<String> guessed = PriceGenerator.write(f);
            Files.write(new File(getDataFolder(), "prices-estimated.txt").toPath(), guessed);
            getLogger().info("prices.yml generated (prices for all items). " + guessed.size()
                    + " items use estimated prices; see prices-estimated.txt.");
        } catch (IOException e) {
            getLogger().severe("Failed to create prices.yml: " + e.getMessage());
        }
    }

    private void register(String name, CommandExecutor executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) return;
        cmd.setExecutor(executor);
        if (executor instanceof org.bukkit.command.TabCompleter tc) cmd.setTabCompleter(tc);
    }

    /** Ambil provider ekonomi Vault. Null kalau belum ada plugin ekonomi. */
    public Economy economy() {
        if (economy == null) {
            RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
            if (rsp != null) economy = rsp.getProvider();
        }
        return economy;
    }

    public String money(double v) {
        Economy e = economy();
        return e != null ? e.format(v) : String.format(Locale.US, "%.2f", v);
    }

    public void msg(CommandSender to, String miniMessage) {
        to.sendMessage(Util.mm(getConfig().getString("prefix", "") + miniMessage));
    }

    public void reloadAll() {
        reloadConfig();
        sell.load();
        shop.load();
    }

    public SellManager sell() { return sell; }
    public ShopManager shop() { return shop; }
    public AuctionManager auction() { return auction; }
    public Menus menus() { return menus; }
}
