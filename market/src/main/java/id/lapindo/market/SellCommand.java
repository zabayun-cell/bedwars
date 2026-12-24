package id.lapindo.market;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class SellCommand implements TabExecutor {
    private final LapindoMarket plugin;

    SellCommand(LapindoMarket plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("This command is for players only.");
            return true;
        }
        Economy eco = plugin.economy();
        if (eco == null) {
            plugin.msg(p, "<red>Economy plugin is not enabled yet.");
            return true;
        }
        SellManager sm = plugin.sell();

        if (cmd.getName().equalsIgnoreCase("worth")) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType().isAir()) {
                plugin.msg(p, "<red>Hold an item first.");
            } else if (sm.holdsContents(hand)) {
                plugin.msg(p, "<red>Empty this item first before selling it.");
            } else if (sm.unitPrice(hand) <= 0) {
                plugin.msg(p, sm.isKitItem(hand) ? "<red>Kit items cannot be sold." : "<red>This item cannot be sold.");
            } else {
                plugin.msg(p, "<gray>Sell price: <green>" + plugin.money(Util.round2(sm.unitPrice(hand)))
                        + " <gray>/ item, this stack: <green>" + plugin.money(sm.stackValue(hand)));
            }
            return true;
        }

        if (args.length == 0) {
            plugin.menus().openSell(p);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "hand" -> sellHand(p, eco, sm);
            case "all" -> sellAll(p, eco, sm);
            default -> plugin.msg(p, "<gray>Usage: <white>/sell<gray> (menu), <white>/sell hand<gray>, <white>/sell all");
        }
        return true;
    }

    private void sellHand(Player p, Economy eco, SellManager sm) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            plugin.msg(p, "<red>Hold the item you want to sell.");
            return;
        }
        if (sm.holdsContents(hand)) {
            plugin.msg(p, "<red>This item has contents. Empty it first so they are not lost.");
            return;
        }
        double total = sm.stackValue(hand);
        if (total <= 0) {
            plugin.msg(p, sm.isKitItem(hand) ? "<red>Kit items cannot be sold." : "<red>This item cannot be sold.");
            return;
        }
        EconomyResponse r = eco.depositPlayer(p, total);
        if (!r.transactionSuccess()) {
            plugin.msg(p, "<red>Failed to deposit money; the item was not sold.");
            return;
        }
        int amount = hand.getAmount();
        Material type = hand.getType();
        p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        plugin.msg(p, "<green>Sold <white>" + amount + "x " + Util.pretty(type)
                + "<green> for <white>" + plugin.money(total) + "<green>.");
    }

    private void sellAll(Player p, Economy eco, SellManager sm) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getStorageContents();
        boolean includeHotbar = plugin.getConfig().getBoolean("sell.all-includes-hotbar", false);
        boolean protect = plugin.getConfig().getBoolean("sell.protect-enchanted-in-sellall", true);

        double total = 0;
        int count = 0;
        int skipped = 0;
        List<Integer> slots = new ArrayList<>();

        for (int i = includeHotbar ? 0 : 9; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType().isAir()) continue;
            if (protect && it.hasItemMeta()) {
                ItemMeta meta = it.getItemMeta();
                if (meta.hasEnchants() || meta.hasDisplayName()) {
                    skipped++;
                    continue;
                }
            }
            double v = sm.stackValue(it);
            if (v <= 0) {
                skipped++;
                continue;
            }
            total += v;
            count += it.getAmount();
            slots.add(i);
        }

        total = Util.round2(total);
        if (slots.isEmpty() || total <= 0) {
            plugin.msg(p, "<red>You have no sellable items.");
            return;
        }
        EconomyResponse r = eco.depositPlayer(p, total);
        if (!r.transactionSuccess()) {
            plugin.msg(p, "<red>Failed to deposit money; the item was not sold.");
            return;
        }
        for (int i : slots) contents[i] = null;
        inv.setStorageContents(contents);

        plugin.msg(p, "<green>Sold <white>" + count + "<green> items for <white>" + plugin.money(total) + "<green>."
                + (skipped > 0 ? " <gray>(" + skipped + " stacks skipped: enchanted/named/has contents. Use /sell hand.)" : ""));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (cmd.getName().equalsIgnoreCase("sell") && args.length == 1) {
            return List.of("hand", "all").stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        return List.of();
    }
}
