package id.lapindo.market;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Locale;

public final class LapindoMarket extends JavaPlugin {
    private Economy economy;
    private SellManager sell;
    private ShopManager shop;
    private AuctionManager auction;
    private Menus menus;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "shop.yml").exists()) {
            saveResource("shop.yml", false);
        }

        sell = new SellManager(this);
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
        register("shop", new ShopCommand(this));
        register("ah", new AhCommand(this));

        getLogger().info("LapindoMarket aktif.");
    }

    @Override
    public void onDisable() {
        if (auction != null) auction.save();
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
        shop.load();
    }

    public SellManager sell() { return sell; }
    public ShopManager shop() { return shop; }
    public AuctionManager auction() { return auction; }
    public Menus menus() { return menus; }
}
