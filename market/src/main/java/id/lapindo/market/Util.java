package id.lapindo.market;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Util {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Util() {}

    static Component mm(String s) {
        return MM.deserialize(s);
    }

    static String pretty(Material m) {
        String[] parts = m.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    static String duration(long ms) {
        long minutes = Math.max(0, ms / 60_000L);
        long days = minutes / (60 * 24);
        long hours = (minutes / 60) % 24;
        long mins = minutes % 60;
        if (days > 0) return days + "h " + hours + "j";
        if (hours > 0) return hours + "j " + mins + "m";
        return mins + "m";
    }

    static ItemStack icon(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(mm("<!italic>" + name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(mm("<!italic>" + s));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }
}
