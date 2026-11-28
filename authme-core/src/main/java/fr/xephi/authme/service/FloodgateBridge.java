package fr.xephi.authme.service;

import fr.xephi.authme.ConsoleLogger;
import fr.xephi.authme.output.ConsoleLoggerFactory;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiPredicate;

/**
 * Reflection-based bridge to Floodgate's runtime API ({@code org.geysermc.floodgate.api.FloodgateApi}).
 * <p>
 * Always fails closed ({@code false}) when Floodgate is not installed, not initialized, or when
 * the player's UUID and username do not match an active Floodgate-authenticated Bedrock session.
 * This prevents Java clients (including modified clients adding the Bedrock prefix or spoofing
 * zero-MSB UUIDs behind a misconfigured proxy) from impersonating Bedrock players.
 */
public final class FloodgateBridge {

    private static final ConsoleLogger LOGGER = ConsoleLoggerFactory.get(FloodgateBridge.class);
    private static final String FLOODGATE_API_CLASS = "org.geysermc.floodgate.api.FloodgateApi";

    private static final AtomicBoolean MISSING_WARNING_LOGGED = new AtomicBoolean(false);
    private static volatile ReflectionHandles cachedHandles;
    private static volatile boolean reflectionResolved;
    private static volatile BiPredicate<UUID, String> testVerifier;

    private FloodgateBridge() {
    }

    /**
     * Returns {@code true} only if Floodgate is installed and confirms that the given {@code uuid}
     * belongs to an active Floodgate Bedrock session whose Java username matches {@code playerName}.
     *
     * @param uuid       the player's UUID
     * @param playerName the player's username on the Java server
     * @return {@code true} if cryptographically verified by Floodgate, {@code false} otherwise
     */
    public static boolean isVerifiedFloodgatePlayer(UUID uuid, String playerName) {
        if (uuid == null || playerName == null || playerName.isEmpty()) {
            return false;
        }
        BiPredicate<UUID, String> override = testVerifier;
        if (override != null) {
            return override.test(uuid, playerName);
        }

        ReflectionHandles handles = getHandles();
        if (handles == null) {
            if (MISSING_WARNING_LOGGED.compareAndSet(false, true)) {
                LOGGER.warning("Bedrock auto-login / prefix verification is enabled, but Floodgate is not installed "
                    + "on this server. Failing closed (Bedrock auto-login disabled until Floodgate is present).");
            }
            return false;
        }

        try {
            Object api = handles.getInstance.invoke(null);
            if (api == null) {
                return false;
            }
            Object isFgResult = handles.isFloodgatePlayer.invoke(api, uuid);
            if (!Boolean.TRUE.equals(isFgResult)) {
                return false;
            }
            Object fgPlayer = handles.getPlayer.invoke(api, uuid);
            if (fgPlayer == null) {
                return false;
            }
            if (handles.getCorrectUniqueId != null) {
                Object correctUuid = handles.getCorrectUniqueId.invoke(fgPlayer);
                if (correctUuid instanceof UUID && !uuid.equals(correctUuid)) {
                    return false;
                }
            }
            if (handles.getJavaUsername != null) {
                Object javaName = handles.getJavaUsername.invoke(fgPlayer);
                if (javaName instanceof String && !playerName.equalsIgnoreCase((String) javaName)) {
                    return false;
                }
            }
            return true;
        } catch (Exception ex) {
            LOGGER.logException("Failed to verify Floodgate player status (failing closed):", ex);
            return false;
        }
    }

    /**
     * Checks whether the Floodgate API class is currently available on the classpath.
     *
     * @return {@code true} if Floodgate API is loaded
     */
    public static boolean isFloodgateAvailable() {
        return testVerifier != null || getHandles() != null;
    }

    /**
     * Installs a custom verifier for unit tests. Pass {@code null} to restore normal reflection lookup.
     */
    public static void setTestVerifier(BiPredicate<UUID, String> verifier) {
        testVerifier = verifier;
    }

    private static ReflectionHandles getHandles() {
        if (reflectionResolved) {
            return cachedHandles;
        }
        synchronized (FloodgateBridge.class) {
            if (reflectionResolved) {
                return cachedHandles;
            }
            try {
                Class<?> apiClass = Class.forName(FLOODGATE_API_CLASS);
                Method getInstance = apiClass.getMethod("getInstance");
                Method isFloodgatePlayer = apiClass.getMethod("isFloodgatePlayer", UUID.class);
                Method getPlayer = apiClass.getMethod("getPlayer", UUID.class);

                Class<?> playerClass = getPlayer.getReturnType();
                Method getJavaUsername = findOptionalMethod(playerClass, "getJavaUsername");
                Method getCorrectUniqueId = findOptionalMethod(playerClass, "getCorrectUniqueId");

                cachedHandles = new ReflectionHandles(
                    getInstance, isFloodgatePlayer, getPlayer, getJavaUsername, getCorrectUniqueId);
            } catch (ClassNotFoundException | NoSuchMethodException ex) {
                cachedHandles = null;
            }
            reflectionResolved = true;
            return cachedHandles;
        }
    }

    private static Method findOptionalMethod(Class<?> type, String name) {
        try {
            return type.getMethod(name);
        } catch (NoSuchMethodException ex) {
            return null;
        }
    }

    private static final class ReflectionHandles {
        private final Method getInstance;
        private final Method isFloodgatePlayer;
        private final Method getPlayer;
        private final Method getJavaUsername;
        private final Method getCorrectUniqueId;

        private ReflectionHandles(Method getInstance, Method isFloodgatePlayer, Method getPlayer,
                                  Method getJavaUsername, Method getCorrectUniqueId) {
            this.getInstance = getInstance;
            this.isFloodgatePlayer = isFloodgatePlayer;
            this.getPlayer = getPlayer;
            this.getJavaUsername = getJavaUsername;
            this.getCorrectUniqueId = getCorrectUniqueId;
        }
    }
}
