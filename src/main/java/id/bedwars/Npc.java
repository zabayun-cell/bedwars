package id.bedwars;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

import java.util.Arrays;

/** NPC yang kalau diklik menjalankan sebuah command sebagai player yang mengklik. */
class Npc implements Listener {

    private final BedWars plugin;
    private final NamespacedKey key;

    Npc(BedWars plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "npc-command");
    }

    void command(Player p, String[] args) {
        if (!p.hasPermission("bedwars.admin")) {
            p.sendMessage(ChatColor.RED + "Admins only.");
            return;
        }
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        if ((sub.equals("buat") || sub.equals("create")) && args.length >= 2) {
            // tanda + jadi spasi, misalnya lb+bw -> /lb bw
            String run = (args[1].startsWith("/") ? args[1].substring(1) : args[1]).replace('+', ' ');
            String name = args.length > 2 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : "&a" + run;
            Villager v = p.getWorld().spawn(p.getLocation(), Villager.class);
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setCollidable(false);
            v.setRemoveWhenFarAway(false);
            v.setCustomName(ChatColor.translateAlternateColorCodes('&', name));
            v.setCustomNameVisible(true);
            v.getPersistentDataContainer().set(key, PersistentDataType.STRING, run);
            p.sendMessage(ChatColor.GREEN + "NPC created. Right-click = /" + run);
        } else if (sub.equals("hapus") || sub.equals("delete") || sub.equals("remove") || sub.equals("delete") || sub.equals("remove")) {
            Entity nearest = null;
            for (Entity e : p.getNearbyEntities(3, 3, 3)) {
                if (commandOf(e) == null) continue;
                if (nearest == null || e.getLocation().distanceSquared(p.getLocation())
                        < nearest.getLocation().distanceSquared(p.getLocation())) {
                    nearest = e;
                }
            }
            if (nearest == null) {
                p.sendMessage(ChatColor.RED + "There is no NPC near you.");
                return;
            }
            nearest.remove();
            p.sendMessage(ChatColor.GREEN + "NPC removed.");
        } else {
            p.sendMessage(ChatColor.YELLOW + "/npc create <command> [name] | /npc delete");
        }
    }

    private String commandOf(Entity e) {
        return e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(PlayerInteractEntityEvent e) {
        String run = commandOf(e.getRightClicked());
        if (run == null) return;
        e.setCancelled(true); // biar menu dagang villager gak kebuka
        Player p = e.getPlayer();
        if (e.getHand() != EquipmentSlot.HAND || plugin.isBusy(p.getUniqueId())) return;
        Bukkit.getScheduler().runTask(plugin, () -> p.chat("/" + run)); // sama seperti player mengetik sendiri
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (commandOf(e.getEntity()) != null && e.getCause() != EntityDamageEvent.DamageCause.KILL) {
            e.setCancelled(true);
        }
    }
}
