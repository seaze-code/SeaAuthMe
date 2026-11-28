package fr.xephi.authme.platform;

import fr.xephi.authme.AuthMe;
import fr.xephi.authme.command.CommandDescription;
import fr.xephi.authme.command.CommandHandler;
import fr.xephi.authme.process.register.RegisterSecondaryArgument;
import fr.xephi.authme.process.register.RegistrationType;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared platform adapter behavior for Paper-derived servers.
 */
public abstract class AbstractPaperPlatformAdapter extends AbstractSpigotPlatformAdapter {

    private static final boolean DIALOG_AVAILABLE = hasDialogApi();

    private final Map<UUID, CompletableFuture<Boolean>> pendingTeleports = new ConcurrentHashMap<>();

    private static final int MAX_TELEPORT_RETRIES = 5;

    @Override
    public void teleportPlayer(Player player, Location location) {
        UUID playerId = player.getUniqueId();
        CompletableFuture<Boolean> previous = pendingTeleports.get(playerId);
        CompletableFuture<Boolean> teleport = new CompletableFuture<>();
        if (previous == null) {
            attemptTeleportAsync(player, location, teleport, MAX_TELEPORT_RETRIES);
        } else {
            previous.whenComplete((ignoredResult, ignoredError) -> {
                ScheduledTask task = player.getScheduler().run(JavaPlugin.getPlugin(AuthMe.class),
                    ignored -> attemptTeleportAsync(player, location, teleport, MAX_TELEPORT_RETRIES),
                    () -> teleport.complete(false));
                if (task == null) {
                    teleport.complete(false);
                }
            });
        }
        pendingTeleports.put(playerId, teleport);
        teleport.whenComplete((ignoredResult, ignoredError) -> pendingTeleports.remove(playerId, teleport));
    }

    /**
     * Safely invokes {@code player.teleportAsync(location)} with retry backoff on Folia/Canvas
     * when another region handoff is still in progress (#3206).
     */
    private static void attemptTeleportAsync(Player player, Location location,
                                             CompletableFuture<Boolean> target, int retriesLeft) {
        if (retriesLeft < MAX_TELEPORT_RETRIES && !player.isOnline()) {
            target.complete(false);
            return;
        }
        try {
            completeWith(target, player.teleportAsync(location));
        } catch (IllegalStateException ex) {
            if (retriesLeft <= 0) {
                target.complete(false);
                return;
            }
            ScheduledTask retry = player.getScheduler().runDelayed(JavaPlugin.getPlugin(AuthMe.class),
                ignored -> attemptTeleportAsync(player, location, target, retriesLeft - 1),
                () -> target.complete(false),
                2L);
            if (retry == null) {
                target.complete(false);
            }
        }
    }

    /**
     * Enforces SeaAuthMe's strict Minecraft 1.21.11 - 26.3 version window on Paper & Folia.
     * Returns null when no live Bukkit server instance is initialized (e.g. unit-test classpath).
     */
    protected static String getMinecraftVersionCompatibilityError() {
        if (org.bukkit.Bukkit.getServer() == null) {
            return null;
        }
        String ver = extractMinecraftVersion();
        if (!isSupportedMinecraftVersion(ver)) {
            return "SeaAuthMe (Paper/Folia) strictly requires Minecraft 1.21.11 - 26.3! Detected: " + ver;
        }
        return null;
    }

    private static String extractMinecraftVersion() {
        try {
            String full = org.bukkit.Bukkit.getVersion();
            if (full != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("MC: ([0-9]+(?:\\.[0-9]+)+)").matcher(full);
                if (m.find()) {
                    return m.group(1);
                }
            }
            String bukkitVer = org.bukkit.Bukkit.getBukkitVersion();
            if (bukkitVer != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([0-9]+(?:\\.[0-9]+)+)").matcher(bukkitVer);
                if (m.find()) {
                    return m.group(1);
                }
            }
        } catch (Throwable ignored) {
        }
        return "unknown";
    }

    static boolean isSupportedMinecraftVersion(String version) {
        if (version == null) {
            return false;
        }
        String[] parts = version.split("\\.");
        if (parts.length < 2) {
            return false;
        }
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = Integer.parseInt(parts[1]);
            int patch = parts.length >= 3 ? Integer.parseInt(parts[2]) : 0;
            if (major == 1) {
                return (minor == 21 && patch >= 11) || minor > 21;
            }
            if (major == 26) {
                return minor >= 1 && minor <= 3;
            }
            return false;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static void completeWith(CompletableFuture<Boolean> target, CompletableFuture<Boolean> source) {
        source.whenComplete((result, error) -> {
            if (error == null) {
                target.complete(result);
            } else {
                target.completeExceptionally(error);
            }
        });
    }

    @Override
    public Location getPlayerRespawnLocation(Player player) {
        return player.getRespawnLocation();
    }

    @Override
    public String getKickReason(PlayerKickEvent event) {
        return PlainTextComponentSerializer.plainText().serialize(event.reason());
    }

    @Override
    public boolean isDialogSupported() {
        return DIALOG_AVAILABLE;
    }

    @Override
    public void showLoginDialog(Player player, DialogWindowSpec dialog) {
        PaperDialogHelper.showLoginDialog(player, dialog);
    }

    @Override
    public void showTotpDialog(Player player, DialogWindowSpec dialog) {
        PaperDialogHelper.showTotpDialog(player, dialog);
    }

    @Override
    public void showRegisterDialog(Player player, RegistrationType type,
                                   RegisterSecondaryArgument secondArg, DialogWindowSpec dialog) {
        PaperDialogHelper.showRegisterDialog(player, type, secondArg, dialog);
    }

    @Override
    public void closeDialog(Player player) {
        if (DIALOG_AVAILABLE) {
            PaperDialogHelper.closeDialog(player);
        }
    }

    @Override
    public void registerCommands(AuthMe plugin, CommandHandler commandHandler, Collection<CommandDescription> commands) {
        new PaperBrigadierCommandRegistrar(commandHandler::processCommand).registerCommands(plugin, commands);
    }

    @Override
    public List<Class<? extends Listener>> getListeners() {
        return EventRegistrationAdapter.getCommonListeners();
    }

    @Override
    public boolean isProxyForwardingEnabled() {
        if (super.isProxyForwardingEnabled()) {
            return true;
        }
        return isPaperVelocityForwardingEnabled();
    }

    private static boolean hasDialogApi() {
        try {
            Class.forName("io.papermc.paper.dialog.Dialog", false, AbstractPaperPlatformAdapter.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    private static boolean isPaperVelocityForwardingEnabled() {
        try {
            // io.papermc.paper.configuration.GlobalConfiguration is Paper 1.18+
            Class<?> cfg = Class.forName(
                "io.papermc.paper.configuration.GlobalConfiguration",
                false, AbstractPaperPlatformAdapter.class.getClassLoader());
            Object instance = cfg.getMethod("get").invoke(null);
            Object proxies = cfg.getField("proxies").get(instance);
            Object velocity = proxies.getClass().getField("velocity").get(proxies);
            Object enabled = velocity.getClass().getField("enabled").get(velocity);
            return Boolean.TRUE.equals(enabled);
        } catch (Exception ignored) {
            return false;
        }
    }
}
