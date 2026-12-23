package pl.dystrykty;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DistrictManager {

    private final DystryktyPlugin plugin;
    private final File file;
    private final Map<String, District> byId = new ConcurrentHashMap<>();
    private final Map<UUID, District> byPlayer = new ConcurrentHashMap<>();

    public DistrictManager(DystryktyPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "districts.yml");
    }

    public Collection<District> all() {
        return new ArrayList<>(byId.values());
    }

    public District get(String name) {
        return byId.get(name.toLowerCase());
    }

    public District of(UUID player) {
        return byPlayer.get(player);
    }

    public int maxOf(District d) {
        if (d.maxOverride > 0) return d.maxOverride;
        return Math.max(1, plugin.getConfig().getInt("max-graczy", 5));
    }

    public boolean isFull(District d) {
        return d.members.size() >= maxOf(d);
    }

    public void create(District d) {
        byId.put(d.id, d);
        for (UUID u : d.members) byPlayer.put(u, d);
        save();
    }

    public void addMember(District d, UUID u) {
        d.members.add(u);
        byPlayer.put(u, d);
        save();
    }

    public void removeMember(District d, UUID u) {
        d.members.remove(u);
        byPlayer.remove(u);
        save();
    }

    public void disband(District d) {
        for (UUID u : new ArrayList<>(d.members)) byPlayer.remove(u);
        byId.remove(d.id);
        save();
    }

    public void load() {
        byId.clear();
        byPlayer.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yml.getConfigurationSection("districts");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection c = root.getConfigurationSection(id);
            if (c == null) continue;
            try {
                UUID leader = UUID.fromString(c.getString("leader", ""));
                District d = new District(c.getString("name", id), leader);
                d.members.clear();
                for (String m : c.getStringList("members")) {
                    d.members.add(UUID.fromString(m));
                }
                d.members.add(leader);
                d.color = c.getString("color", "bialy");
                d.open = c.getBoolean("open", true);
                d.maxOverride = c.getInt("max", 0);
                byId.put(d.id, d);
                for (UUID u : d.members) byPlayer.put(u, d);
            } catch (Exception e) {
                plugin.getLogger().warning("Nie udalo sie wczytac dystryktu '" + id + "': " + e.getMessage());
            }
        }
    }

    public synchronized void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (District d : byId.values()) {
            String p = "districts." + d.id + ".";
            yml.set(p + "name", d.name);
            yml.set(p + "leader", d.leader.toString());
            List<String> ms = new ArrayList<>();
            for (UUID u : d.members) ms.add(u.toString());
            yml.set(p + "members", ms);
            yml.set(p + "color", d.color);
            yml.set(p + "open", d.open);
            yml.set(p + "max", d.maxOverride);
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Nie udalo sie zapisac districts.yml: " + e.getMessage());
        }
    }
}
