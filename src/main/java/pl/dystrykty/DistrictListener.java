package pl.dystrykty;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class DistrictListener implements Listener {

    private final DystryktyPlugin plugin;
    private final DistrictManager manager;
    private final Tagger tagger;

    public DistrictListener(DystryktyPlugin plugin, DistrictManager manager, Tagger tagger) {
        this.plugin = plugin;
        this.manager = manager;
        this.tagger = tagger;
    }

    /**
     * Owija istniejacy renderer (np. z LuckPerms/pluginu czatu) i tylko dokleja tag
     * po nicku, wiec prefiksy i sufiksy z innych pluginow zostaja bez zmian.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!plugin.getConfig().getBoolean("czat", true)) return;
        District d = manager.of(e.getPlayer().getUniqueId());
        if (d == null) return;
        final Component tag = Tagger.tag(d);
        final ChatRenderer old = e.renderer();
        e.renderer((source, name, message, viewer) -> old.render(source, name.append(tag), message, viewer));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (e.getPlayer().isOnline()) tagger.refresh(e.getPlayer());
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        tagger.forget(e.getPlayer().getUniqueId());
    }
}
