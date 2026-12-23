package pl.dystrykty;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class DystryktyPlugin extends JavaPlugin {

    private DistrictManager manager;
    private Tagger tagger;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new DistrictManager(this);
        manager.load();
        tagger = new Tagger(this, manager);

        getServer().getPluginManager().registerEvents(new DistrictListener(this, manager, tagger), this);

        DistrictCommand cmd = new DistrictCommand(this, manager, tagger);
        var pc = getCommand("dystrykt");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            tagger.refresh(p);
        }
        getLogger().info("Dystrykty wlaczone. Dystryktow: " + manager.all().size());
    }

    @Override
    public void onDisable() {
        if (tagger != null) {
            tagger.clearAll();
        }
        if (manager != null) {
            manager.save();
        }
    }
}
