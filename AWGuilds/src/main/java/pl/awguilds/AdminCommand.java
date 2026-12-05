package pl.awguilds;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class AdminCommand implements CommandExecutor {
    private final AWGuilds plugin;

    public AdminCommand(AWGuilds plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            Msg.send(sender, "Użycie: /awg reload | /awg bypass");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.applyBorder();
                Msg.send(sender, "&aPrzeładowano config.yml.");
            }
            case "bypass" -> {
                if (!(sender instanceof Player p)) {
                    Msg.send(sender, "&cTylko dla graczy.");
                    return true;
                }
                boolean on = plugin.toggleBypass(p);
                Msg.send(p, on ? "&aObejście ochron włączone." : "&eObejście ochron wyłączone.");
            }
            default -> Msg.send(sender, "Użycie: /awg reload | /awg bypass");
        }
        return true;
    }
}
