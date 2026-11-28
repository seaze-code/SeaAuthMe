package fr.xephi.authme.bungee;

import ch.jalu.configme.SettingsManager;
import fr.xephi.authme.bungee.config.BungeeConfigProperties;
import net.md_5.bungee.api.config.ServerInfo;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

final class BungeeProxyConfiguration {

    private final Set<String> authServers;
    private final boolean allServersAreAuthServers;
    private final boolean commandsRequireAuth;
    private final Set<String> commandWhitelist;
    private final boolean chatRequiresAuth;
    private final boolean serverSwitchRequiresAuth;
    private final String serverSwitchKickMessage;
    private final boolean autoLoginEnabled;
    private final boolean sendOnLogoutEnabled;
    private final String sendOnLogoutTarget;
    private final String loginServer;
    private final String sharedSecret;
    private final boolean keepOfflineUuidCompatibility;

    BungeeProxyConfiguration(Set<String> authServers, boolean allServersAreAuthServers,
                             boolean commandsRequireAuth, Set<String> commandWhitelist,
                             boolean chatRequiresAuth, boolean serverSwitchRequiresAuth,
                             String serverSwitchKickMessage, boolean autoLoginEnabled,
                             boolean sendOnLogoutEnabled, String sendOnLogoutTarget,
                             String loginServer, String sharedSecret,
                             boolean keepOfflineUuidCompatibility) {
        this.authServers = authServers;
        this.allServersAreAuthServers = allServersAreAuthServers;
        this.commandsRequireAuth = commandsRequireAuth;
        this.commandWhitelist = commandWhitelist;
        this.chatRequiresAuth = chatRequiresAuth;
        this.serverSwitchRequiresAuth = serverSwitchRequiresAuth;
        this.serverSwitchKickMessage = serverSwitchKickMessage;
        this.autoLoginEnabled = autoLoginEnabled;
        this.sendOnLogoutEnabled = sendOnLogoutEnabled;
        this.sendOnLogoutTarget = normalizeServerName(sendOnLogoutTarget);
        this.loginServer = normalizeServerName(loginServer);
        this.sharedSecret = sharedSecret;
        this.keepOfflineUuidCompatibility = keepOfflineUuidCompatibility;
    }

    static BungeeProxyConfiguration from(SettingsManager settingsManager) {
        return new BungeeProxyConfiguration(
            normalizeServerNames(settingsManager.getProperty(BungeeConfigProperties.AUTH_SERVERS)),
            settingsManager.getProperty(BungeeConfigProperties.ALL_SERVERS_ARE_AUTH_SERVERS),
            settingsManager.getProperty(BungeeConfigProperties.COMMANDS_REQUIRE_AUTH),
            normalizeCommandAliases(settingsManager.getProperty(BungeeConfigProperties.COMMANDS_WHITELIST)),
            settingsManager.getProperty(BungeeConfigProperties.CHAT_REQUIRES_AUTH),
            settingsManager.getProperty(BungeeConfigProperties.SERVER_SWITCH_REQUIRES_AUTH),
            settingsManager.getProperty(BungeeConfigProperties.SERVER_SWITCH_KICK_MESSAGE),
            settingsManager.getProperty(BungeeConfigProperties.AUTOLOGIN),
            settingsManager.getProperty(BungeeConfigProperties.ENABLE_SEND_ON_LOGOUT),
            settingsManager.getProperty(BungeeConfigProperties.SEND_ON_LOGOUT_TARGET),
            settingsManager.getProperty(BungeeConfigProperties.LOGIN_SERVER),
            settingsManager.getProperty(BungeeConfigProperties.PROXY_SHARED_SECRET),
            settingsManager.getProperty(BungeeConfigProperties.PREMIUM_KEEP_OFFLINE_UUID_COMPATIBILITY));
    }

    Set<String> authServers() {
        return authServers;
    }

    boolean allServersAreAuthServers() {
        return allServersAreAuthServers;
    }

    boolean commandsRequireAuth() {
        return commandsRequireAuth;
    }

    boolean chatRequiresAuth() {
        return chatRequiresAuth;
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

    boolean isAuthServer(ServerInfo serverInfo) {
        return allServersAreAuthServers || authServers.contains(normalizeServerName(serverInfo.getName()));
    }

    boolean shouldRestrictUnauthenticated(ServerInfo serverInfo) {
        return isAuthServer(serverInfo) || (!allServersAreAuthServers && authServers.isEmpty());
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
        int slashIdx = 0;
        while (slashIdx < commandAlias.length() && commandAlias.charAt(slashIdx) == '/') {
            slashIdx++;
        }
        commandAlias = commandAlias.substring(slashIdx);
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

    private static Set<String> normalizeCommandAliases(Collection<String> commands) {
        LinkedHashSet<String> normalizedCommands = new LinkedHashSet<>();
        for (String command : commands) {
            String normalizedCommand = normalizeCommandAlias(command);
            if (!normalizedCommand.isEmpty()) {
                normalizedCommands.add(normalizedCommand);
            }
        }
        return Set.copyOf(normalizedCommands);
    }

    private static String normalizeServerName(String serverName) {
        return serverName.trim().toLowerCase(Locale.ROOT);
    }
}
