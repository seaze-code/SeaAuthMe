package fr.xephi.authme.task;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Message shown to a player in a regular interval as long as he is not logged in.
 */
public class MessageTask extends BukkitRunnable {

    private final Player player;
    private final String[] message;
    private final boolean actionBar;
    private boolean isMuted;

    public MessageTask(Player player, String[] lines) {
        this(player, lines, false);
    }

    public MessageTask(Player player, String[] lines, boolean actionBar) {
        this.player = player;
        this.message = lines;
        this.actionBar = actionBar;
        this.isMuted = false;
    }

    public void setMuted(boolean isMuted) {
        this.isMuted = isMuted;
    }

    @Override
    public void run() {
        if (!isMuted) {
            player.sendMessage(message);
            if (actionBar && message.length > 0 && message[0] != null && !message[0].isEmpty()) {
                try {
                    player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(message[0]));
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
