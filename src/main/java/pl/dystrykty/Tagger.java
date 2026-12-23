package pl.dystrykty;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Tagger {

    public static final Map<String, NamedTextColor> COLORS = new HashMap<>();

    static {
        COLORS.put("bialy", NamedTextColor.WHITE);
        COLORS.put("szary", NamedTextColor.GRAY);
        COLORS.put("czarny", NamedTextColor.BLACK);
        COLORS.put("czerwony", NamedTextColor.RED);
        COLORS.put("ciemnoczerwony", NamedTextColor.DARK_RED);
        COLORS.put("pomaranczowy", NamedTextColor.GOLD);
        COLORS.put("zolty", NamedTextColor.YELLOW);
        COLORS.put("zielony", NamedTextColor.GREEN);
        COLORS.put("ciemnozielony", NamedTextColor.DARK_GREEN);
        COLORS.put("morski", NamedTextColor.AQUA);
        COLORS.put("turkusowy", NamedTextColor.DARK_AQUA);
        COLORS.put("niebieski", NamedTextColor.BLUE);
        COLORS.put("granatowy", NamedTextColor.DARK_BLUE);
        COLORS.put("rozowy", NamedTextColor.LIGHT_PURPLE);
        COLORS.put("fioletowy", NamedTextColor.DARK_PURPLE);
    }

    private final DystryktyPlugin plugin;
    private final DistrictManager manager;
    private final Set<UUID> tabSet = new HashSet<>();

    public Tagger(DystryktyPlugin plugin, DistrictManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    public static NamedTextColor colorOf(District d) {
        NamedTextColor c = COLORS.get(d.color);
        return c == null ? NamedTextColor.WHITE : c;
    }

    /** Znacznik doklejany po nicku, np. " [Smoki]". */
    public static Component tag(District d) {
        return Component.text(" [", NamedTextColor.GRAY)
                .append(Component.text(d.name, colorOf(d)))
                .append(Component.text("]", NamedTextColor.GRAY));
    }

    public void refresh(Player p) {
        if (!plugin.getConfig().getBoolean("tab", true)) {
            if (tabSet.remove(p.getUniqueId())) {
                p.playerListName(null);
            }
            return;
        }
        District d = manager.of(p.getUniqueId());
        if (d == null) {
            if (tabSet.remove(p.getUniqueId())) {
                p.playerListName(null);
            }
            return;
        }
        p.playerListName(Component.text(p.getName()).append(tag(d)));
        tabSet.add(p.getUniqueId());
    }

    public void refreshDistrict(District d) {
        for (UUID u : d.members) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) refresh(p);
        }
    }

    public void forget(UUID u) {
        tabSet.remove(u);
    }

    public void clearAll() {
        for (UUID u : new HashSet<>(tabSet)) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.playerListName(null);
        }
        tabSet.clear();
    }
}
