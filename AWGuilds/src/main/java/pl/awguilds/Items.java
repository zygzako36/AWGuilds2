package pl.awguilds;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Items {
    private final AWGuilds plugin;

    public Items(AWGuilds plugin) {
        this.plugin = plugin;
    }

    public Map<Material, Integer> cost(String path) {
        return scaled(path, 1);
    }

    public Map<Material, Integer> scaled(String path, int multiplier) {
        Map<Material, Integer> out = new LinkedHashMap<>();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection(path);
        if (s == null) return out;
        for (String key : s.getKeys(false)) {
            Material m = Material.matchMaterial(key);
            if (m == null) {
                plugin.getLogger().warning("Nieznany materiał w config.yml (" + path + "): " + key);
                continue;
            }
            int amount = s.getInt(key) * multiplier;
            if (amount > 0) out.put(m, amount);
        }
        return out;
    }

    public int count(Player p, Material m) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (it != null && it.getType() == m) n += it.getAmount();
        }
        return n;
    }

    public boolean has(Player p, Map<Material, Integer> cost) {
        for (Map.Entry<Material, Integer> e : cost.entrySet()) {
            if (count(p, e.getKey()) < e.getValue()) return false;
        }
        return true;
    }

    public void take(Player p, Map<Material, Integer> cost) {
        for (Map.Entry<Material, Integer> e : cost.entrySet()) {
            p.getInventory().removeItem(new ItemStack(e.getKey(), e.getValue()));
        }
    }

    public String format(Map<Material, Integer> cost) {
        if (cost.isEmpty()) return "brak kosztu";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Material, Integer> e : cost.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getValue()).append("x ").append(e.getKey().name().toLowerCase().replace('_', ' '));
        }
        return sb.toString();
    }
}
