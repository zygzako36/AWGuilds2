package pl.awguilds;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;

public final class PlayerListener implements Listener {
    private final AWGuilds plugin;

    public PlayerListener(AWGuilds plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.guilds().refreshName(e.getPlayer().getUniqueId(), e.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onChat(AsyncPlayerChatEvent e) {
        if (!plugin.getConfig().getBoolean("chat.tag-prefix", true)) return;
        Guild g = plugin.guilds().byPlayer(e.getPlayer().getUniqueId());
        if (g == null) return;
        e.setFormat(Msg.c("&7[&6" + g.getTag() + "&7] &r") + e.getFormat());
    }
}
