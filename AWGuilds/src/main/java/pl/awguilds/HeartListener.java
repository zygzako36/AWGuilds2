package pl.awguilds;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class HeartListener implements Listener {
    private final AWGuilds plugin;

    public HeartListener(AWGuilds plugin) {
        this.plugin = plugin;
    }

    /** Każde obrażenie serca jest anulowane (kryształ nie wybucha); HP odejmujemy sami. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        Integer gid = plugin.hearts().guildIdOf(e.getEntity());
        if (gid == null) return;
        e.setCancelled(true);

        Guild g = plugin.guilds().byId(gid);
        if (g == null) {
            e.getEntity().remove();
            return;
        }
        WarManager.War war = plugin.wars().activeWar(g);
        if (war == null) return; // poza wojną serce jest nietykalne
        Guild opponent = plugin.wars().opponent(war, g);
        if (opponent == null) return;
        if (!(e instanceof EntityDamageByEntityEvent ev)) return;

        Entity damager = ev.getDamager();
        double dmg;
        Entity source = damager;
        if (damager instanceof Player) {
            dmg = plugin.getConfig().getDouble("heart.damage-player", 5);
        } else if (damager instanceof Projectile pr) {
            dmg = plugin.getConfig().getDouble("heart.damage-projectile", 5);
            if (pr.getShooter() instanceof Entity shooter) source = shooter;
        } else if (damager instanceof TNTPrimed tnt) {
            dmg = plugin.getConfig().getDouble("heart.damage-tnt", 40);
            if (tnt.getSource() != null) source = tnt.getSource();
        } else {
            return;
        }

        if (source instanceof Player sp) {
            Guild sg = plugin.guilds().byPlayer(sp.getUniqueId());
            if (sg == g) {
                Msg.send(sp, "&cNie możesz atakować własnego serca.");
                return;
            }
            if (sg == null || sg != opponent) {
                Msg.send(sp, "&cTwoja gildia nie bierze udziału w tej wojnie.");
                return;
            }
        }
        plugin.hearts().damage(g, dmg);
    }

    /** Prawy klik w serce: info albo leczenie złocistym melonem. */
    @EventHandler
    public void onInteract(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Integer gid = plugin.hearts().guildIdOf(e.getRightClicked());
        if (gid == null) return;
        e.setCancelled(true);

        Guild g = plugin.guilds().byId(gid);
        if (g == null) return;
        Player p = e.getPlayer();
        Guild mine = plugin.guilds().byPlayer(p.getUniqueId());
        ItemStack hand = p.getInventory().getItemInMainHand();
        Material healItem = Material.matchMaterial(plugin.getConfig().getString("heart.heal-item", "GLISTERING_MELON_SLICE"));

        if (healItem == null || hand.getType() != healItem) {
            Msg.send(p, "Serce gildii &6[" + g.getTag() + "] &7- HP: &f" + (int) Math.ceil(g.getHp()) + "&7/&f" + (int) plugin.hearts().maxHp());
            return;
        }
        if (mine != g) {
            Msg.send(p, "&cMożesz leczyć tylko serce własnej gildii.");
            return;
        }
        if (g.getHp() >= plugin.hearts().maxHp()) {
            Msg.send(p, "&eSerce ma już pełne HP.");
            return;
        }
        int left = hand.getAmount() - 1;
        if (left <= 0) {
            p.getInventory().setItemInMainHand(null);
        } else {
            hand.setAmount(left);
            p.getInventory().setItemInMainHand(hand);
        }
        double amount = plugin.getConfig().getDouble("heart.heal-amount", 5);
        plugin.hearts().heal(g, amount);
        Msg.send(p, "&aWyleczono serce o " + (int) amount + " HP &7(" + (int) Math.ceil(g.getHp()) + "/" + (int) plugin.hearts().maxHp() + ")");
    }

    /** Po załadowaniu encji: usuń osierocone kryształy i dopilnuj, by serce istniało. */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        final int cx = e.getChunk().getX();
        final int cz = e.getChunk().getZ();
        final String worldName = e.getWorld().getName();
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Entity ent : e.getEntities()) {
                Integer gid = plugin.hearts().guildIdOf(ent);
                if (gid == null || !(ent instanceof EnderCrystal c) || !c.isValid()) continue;
                Guild g = plugin.guilds().byId(gid);
                if (g == null || !plugin.hearts().isAt(c, g)) {
                    c.remove();
                }
            }
            for (Guild g : plugin.guilds().all()) {
                if (g.getWorld().equals(worldName) && (g.getHx() >> 4) == cx && (g.getHz() >> 4) == cz) {
                    plugin.hearts().ensure(g);
                }
            }
        });
    }
}
