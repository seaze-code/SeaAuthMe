package fr.xephi.authme.listener;

import fr.xephi.authme.data.auth.PlayerCache;
import fr.xephi.authme.events.LoginEvent;
import fr.xephi.authme.service.BukkitService;
import fr.xephi.authme.settings.Settings;
import fr.xephi.authme.settings.properties.RestrictionSettings;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;

import javax.inject.Inject;
import java.util.Locale;
import java.util.Set;

/**
 * Strips all non-whitelisted commands (including /server, /plugins, admin commands) from the
 * client Brigadier command tree while a player is unauthenticated, and restores them on login.
 */
public class PaperCommandLockdownListener implements Listener {

    @Inject
    private PlayerCache playerCache;

    @Inject
    private Settings settings;

    @Inject
    private BukkitService bukkitService;

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandSend(PlayerCommandSendEvent event) {
        Player player = event.getPlayer();
        if (playerCache.isAuthenticated(player.getName())) {
            return;
        }
        Set<String> allowed = settings.getProperty(RestrictionSettings.ALLOW_COMMANDS);
        event.getCommands().removeIf(cmd -> {
            String normalized = "/" + cmd.toLowerCase(Locale.ROOT);
            return !allowed.contains(normalized);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLogin(LoginEvent event) {
        Player player = event.getPlayer();
        if (player != null && player.isOnline()) {
            bukkitService.scheduleSyncTaskFromOptionallyAsyncTask(player, () -> {
                if (player.isOnline()) {
                    player.updateCommands();
                }
            });
        }
    }
}
