package pl.awguilds;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.Silverfish;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.List;

public final class ProtectionListener implements Listener {
    private final AWGuilds plugin;
    private final Protection protection;

    public ProtectionListener(AWGuilds plugin) {
        this.plugin = plugin;
        this.protection = plugin.protection();
    }

    private GuildManager gm() {
        return plugin.guilds();
    }

    private Player playerFrom(Entity e) {
        if (e instanceof Player p) return p;
        if (e instanceof Projectile pr && pr.getShooter() instanceof Player shooter) return shooter;
        return null;
    }

    // ---------- spawn ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onAnyDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p
                && e.getCause() != EntityDamageEvent.DamageCause.VOID
                && protection.isSpawn(p.getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobSpawn(CreatureSpawnEvent e) {
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL
                && e.getEntity() instanceof Monster
                && protection.isSpawn(e.getLocation())) {
            e.setCancelled(true);
        }
    }

    // ---------- walka ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        Player attacker = playerFrom(e.getDamager());
        if (attacker == null) return;
        Entity victim = e.getEntity();
        if (victim instanceof EnderCrystal) return; // serca obsługuje HeartListener

        if (victim instanceof Player vp) {
            if (vp.equals(attacker)) return;
            Guild ga = gm().byPlayer(attacker.getUniqueId());
            Guild gv = gm().byPlayer(vp.getUniqueId());
            if (ga != null && ga == gv) {
                e.setCancelled(true);
                Msg.send(attacker, "&cNie możesz atakować członka swojej gildii.");
                return;
            }
            if (!plugin.getConfig().getBoolean("pvp.outside-war", true)) {
                if (ga == null || gv == null || !plugin.wars().atWar(ga, gv)) {
                    e.setCancelled(true);
                    Msg.send(attacker, "&cPvP między gildiami jest możliwe tylko podczas wojny.");
                }
            }
            return;
        }

        if (victim instanceof Hanging || victim instanceof ArmorStand || victim instanceof Vehicle
                || victim instanceof Animals || victim instanceof AbstractVillager) {
            if (!protection.canModify(attacker, victim.getLocation(), true)) {
                e.setCancelled(true);
            }
        }
    }

    // ---------- bloki ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!protection.canModify(e.getPlayer(), e.getBlock().getLocation(), true)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!protection.canModify(e.getPlayer(), e.getBlock().getLocation(), true)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        Block clicked = e.getBlockClicked();
        Location target = clicked.getRelative(e.getBlockFace()).getLocation();
        if (!protection.canModify(e.getPlayer(), clicked.getLocation(), false)
                || !protection.canModify(e.getPlayer(), target, true)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (!protection.canModify(e.getPlayer(), e.getBlockClicked().getLocation(), true)) e.setCancelled(true);
    }

    /** Skrzynie, drzwi, przyciski, dźwignie, płytki naciskowe, uprawy itd. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_BLOCK && a != Action.PHYSICAL) return;
        Block b = e.getClickedBlock();
        if (b == null) return;
        if (!protection.canModify(e.getPlayer(), b.getLocation(), a == Action.RIGHT_CLICK_BLOCK)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (t instanceof EnderCrystal || t instanceof Player) return;
        if (!protection.canModify(e.getPlayer(), t.getLocation(), true)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (e.getPlayer() == null) return;
        if (!protection.canModify(e.getPlayer(), e.getEntity().getLocation(), true)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent e) {
        if (e.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION) {
            if (!protection.explosionAllowed(e.getEntity().getLocation())) e.setCancelled(true);
            return;
        }
        if (e instanceof HangingBreakByEntityEvent be) {
            Player p = playerFrom(be.getRemover());
            if (p != null && !protection.canModify(p, e.getEntity().getLocation(), true)) {
                e.setCancelled(true);
            }
        }
    }

    // ---------- wybuchy, ogień, płyny, tłoki ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> !protection.explosionAllowed(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> !protection.explosionAllowed(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (e.getPlayer() != null) {
            if (!protection.canModify(e.getPlayer(), e.getBlock().getLocation(), true)) e.setCancelled(true);
            return;
        }
        Guild owner = gm().guildAt(e.getBlock());
        if (owner != null && plugin.wars().activeWar(owner) == null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        Guild owner = gm().guildAt(e.getBlock());
        if (owner != null && plugin.wars().activeWar(owner) == null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        Guild to = gm().guildAt(e.getToBlock());
        if (to == null) return;
        Guild from = gm().guildAt(e.getBlock());
        if (from != to && plugin.wars().activeWar(to) == null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        Entity en = e.getEntity();
        if (en instanceof Enderman || en instanceof Silverfish || en instanceof Ravager) {
            Guild owner = gm().guildAt(e.getBlock());
            if (owner != null && plugin.wars().activeWar(owner) == null) e.setCancelled(true);
        }
    }

    private boolean crossesClaim(Block piston, List<Block> moved, BlockFace dir) {
        Guild own = gm().guildAt(piston);
        Guild front = gm().guildAt(piston.getRelative(dir));
        if (front != null && front != own) return true;
        for (Block b : moved) {
            Block[] cells = {b, b.getRelative(dir), b.getRelative(dir.getOppositeFace())};
            for (Block cell : cells) {
                Guild o = gm().guildAt(cell);
                if (o != null && o != own) return true;
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (crossesClaim(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (crossesClaim(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }
}
