package fr.xephi.authme.command.executable.history;

import fr.xephi.authme.command.PlayerCommand;
import fr.xephi.authme.data.auth.PlayerCache;
import fr.xephi.authme.service.LoginHistoryService;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import javax.inject.Inject;
import java.util.List;

/**
 * Lets authenticated players inspect or clear their own recent login history (/loginhistory, /lh).
 */
public class LoginHistoryCommand extends PlayerCommand {

    @Inject
    private PlayerCache playerCache;

    @Inject
    private LoginHistoryService loginHistoryService;

    @Override
    public void runCommand(Player player, List<String> arguments) {
        if (!playerCache.isAuthenticated(player.getName())) {
            player.sendMessage(ChatColor.RED + "You must be logged in to view your login history.");
            return;
        }

        if (!arguments.isEmpty() && "clear".equalsIgnoreCase(arguments.get(0))) {
            loginHistoryService.clearHistory(player.getName());
            player.sendMessage(ChatColor.GREEN + "Cleared your login history.");
            return;
        }

        loginHistoryService.getHistoryAsync(player, entries -> {
            if (entries.isEmpty()) {
                player.sendMessage(ChatColor.GRAY + "No login history recorded yet.");
                return;
            }

            player.sendMessage(ChatColor.AQUA + "Recent logins (" + entries.size() + "):");
            for (LoginHistoryService.Entry entry : entries) {
                String status = entry.success()
                    ? ChatColor.GREEN + "OK"
                    : ChatColor.RED + "FAILED";
                player.sendMessage(ChatColor.DARK_GRAY + "- "
                    + ChatColor.WHITE + entry.formattedTime()
                    + ChatColor.DARK_GRAY + " | "
                    + ChatColor.GRAY + entry.maskedIp()
                    + ChatColor.DARK_GRAY + " | "
                    + status);
            }
            player.sendMessage(ChatColor.DARK_GRAY + "Use /lh clear to wipe your history.");
        });
    }
}
