package fr.xephi.authme.velocity;

import ch.jalu.configme.SettingsManager;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import fr.xephi.authme.velocity.config.VelocityConfigProperties;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

final class VelocityProxyConfiguration {

    private final Set<String> authServers;
    private final boolean allServersAreAuthServers;
    private final boolean serverSwitchRequiresAuth;
    private final String serverSwitchKickMessage;
    private final boolean autoLoginEnabled;
    private final boolean sendOnLogoutEnabled;
    private final String sendOnLogoutTarget;
    private final boolean commandsRequireAuth;
    private final Set<String> commandWhitelist;
    private final boolean chatRequiresAuth;
    private final String loginServer;
    private final String sharedSecret;
    private final boolean keepOfflineUuidCompatibility;

    VelocityProxyConfiguration(Set<String> authServers, boolean allServersAreAuthServers,
                               boolean serverSwitchRequiresAuth, String serverSwitchKickMessage,
                               boolean autoLoginEnabled, boolean sendOnLogoutEnabled,
                               String sendOnLogoutTarget, boolean commandsRequireAuth,
                               Set<String> commandWhitelist, boolean chatRequiresAuth,
                               String loginServer, String sharedSecret,
                               boolean keepOfflineUuidCompatibility) {
        this.authServers = authServers;
        this.allServersAreAuthServers = allServersAreAuthServers;
        this.serverSwitchRequiresAuth = serverSwitchRequiresAuth;
        this.serverSwitchKickMessage = serverSwitchKickMessage;
        this.autoLoginEnabled = autoLoginEnabled;
        this.sendOnLogoutEnabled = sendOnLogoutEnabled;
        this.sendOnLogoutTarget = normalizeServerName(sendOnLogoutTarget);
        this.commandsRequireAuth = commandsRequireAuth;
        this.commandWhitelist = commandWhitelist;
        this.chatRequiresAuth = chatRequiresAuth;
        this.loginServer = normalizeServerName(loginServer);
        this.sharedSecret = sharedSecret;
        this.keepOfflineUuidCompatibility = keepOfflineUuidCompatibility;
    }

    static VelocityProxyConfiguration from(SettingsManager settingsManager) {
        return new VelocityProxyConfiguration(
            normalizeServerNames(settingsManager.getProperty(VelocityConfigProperties.AUTH_SERVERS)),
            settingsManager.getProperty(VelocityConfigProperties.ALL_SERVERS_ARE_AUTH_SERVERS),
            settingsManager.getProperty(VelocityConfigProperties.SERVER_SWITCH_REQUIRES_AUTH),
            settingsManager.getProperty(VelocityConfigProperties.SERVER_SWITCH_KICK_MESSAGE),
            settingsManager.getProperty(VelocityConfigProperties.AUTOLOGIN),
            settingsManager.getProperty(VelocityConfigProperties.ENABLE_SEND_ON_LOGOUT),
            settingsManager.getProperty(VelocityConfigProperties.SEND_ON_LOGOUT_TARGET),
            settingsManager.getProperty(VelocityConfigProperties.COMMANDS_REQUIRE_AUTH),
            normalizeCommandAliases(settingsManager.getProperty(VelocityConfigProperties.COMMANDS_WHITELIST)),
            settingsManager.getProperty(VelocityConfigProperties.CHAT_REQUIRES_AUTH),
            settingsManager.getProperty(VelocityConfigProperties.LOGIN_SERVER),
            settingsManager.getProperty(VelocityConfigProperties.PROXY_SHARED_SECRET),
            settingsManager.getProperty(VelocityConfigProperties.PREMIUM_KEEP_OFFLINE_UUID_COMPATIBILITY));
    }

    Set<String> authServers() {
        return authServers;
    }

    boolean allServersAreAuthServers() {
        return allServersAreAuthServers;
    }

    boolean serverSwitchRequiresAuth() {
        return serverSwitchRequiresAuth;
    }

    String serverSwitchKickMessage() {
        return serverSwitchKickMessage;
    }

    boolean autoLoginEnabled() {
        return autoLoginEnabled;
    }

    boolean sendOnLogoutEnabled() {
        return sendOnLogoutEnabled;
    }

    String sendOnLogoutTarget() {
        return sendOnLogoutTarget;
    }

    boolean commandsRequireAuth() {
        return commandsRequireAuth;
    }

    boolean chatRequiresAuth() {
        return chatRequiresAuth;
    }

    String loginServer() {
        return loginServer;
    }

    String sharedSecret() {
        return sharedSecret;
    }

    boolean keepOfflineUuidCompatibility() {
        return keepOfflineUuidCompatibility;
    }

    private static final Set<String> DANGEROUS_PROXY_COMMANDS = Set.of(
        "/server", "/send", "/glist", "/btp", "/bungee", "/velocity",
        "/alert", "/find", "/end", "/greload", "/perms", "/vserver", "/lobby", "/hub"
    );

    boolean isAuthServer(RegisteredServer server) {
        return allServersAreAuthServers || authServers.contains(normalizeServerName(server.getServerInfo().getName()));
    }

    /** Fail-closed: if no authServers are configured at all, treat unauthenticated players as restricted. */
    boolean shouldRestrictUnauthenticated(RegisteredServer server) {
        return isAuthServer(server) || (!allServersAreAuthServers && authServers.isEmpty());
    }

    boolean isDangerousProxyCommand(String command) {
        return DANGEROUS_PROXY_COMMANDS.contains(normalizeCommandAlias(command));
    }

    boolean isWhitelistedCommand(String command) {
        String normalized = normalizeCommandAlias(command);
        if (DANGEROUS_PROXY_COMMANDS.contains(normalized)) {
            return false;
        }
        return commandWhitelist.contains(normalized);
    }

    static String normalizeCommandAlias(String command) {
        if (command == null) {
            return "";
        }
        String trimmedCommand = command.trim();
        if (trimmedCommand.isEmpty()) {
            return "";
        }
        int firstWhitespace = -1;
        for (int i = 0; i < trimmedCommand.length(); i++) {
            if (Character.isWhitespace(trimmedCommand.charAt(i))) {
                firstWhitespace = i;
                break;
            }
        }
        String commandAlias = firstWhitespace >= 0 ? trimmedCommand.substring(0, firstWhitespace) : trimmedCommand;
        // Strip multiple leading slashes (e.g. //server -> server)
        int slashIdx = 0;
        while (slashIdx < commandAlias.length() && commandAlias.charAt(slashIdx) == '/') {
            slashIdx++;
        }
        commandAlias = commandAlias.substring(slashIdx);
        // Strip namespace prefix (e.g. velocity:server -> server)
        int colonIdx = commandAlias.lastIndexOf(':');
        if (colonIdx >= 0 && colonIdx + 1 < commandAlias.length()) {
            commandAlias = commandAlias.substring(colonIdx + 1);
        }
        if (commandAlias.isEmpty()) {
            return "";
        }
        return "/" + commandAlias.toLowerCase(Locale.ROOT);
    }

    private static Set<String> normalizeServerNames(Collection<String> serverNames) {
        LinkedHashSet<String> normalizedServers = new LinkedHashSet<>();
        for (String serverName : serverNames) {
            String normalizedServerName = normalizeServerName(serverName);
            if (!normalizedServerName.isEmpty()) {
                normalizedServers.add(normalizedServerName);
            }
        }
        return Set.copyOf(normalizedServers);
    }

    private static String normalizeServerName(String serverName) {
        return serverName.trim().toLowerCase(Locale.ROOT);
    }

    private static Set<String> normalizeCommandAliases(List<String> aliases) {
        return aliases.stream()
            .map(VelocityProxyConfiguration::normalizeCommandAlias)
            .filter(s -> !s.isEmpty())
            .collect(Collectors.toUnmodifiableSet());
    }
}
