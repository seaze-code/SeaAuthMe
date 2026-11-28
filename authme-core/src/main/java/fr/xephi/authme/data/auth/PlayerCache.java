package fr.xephi.authme.data.auth;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Used to manage player's Authenticated status.
 * Optimized with zero-allocation ASCII lowercasing on the hot path.
 */
public class PlayerCache {

    private final Map<String, PlayerAuth> cache = new ConcurrentHashMap<>();

    PlayerCache() {
    }

    public void updatePlayer(PlayerAuth auth) {
        cache.put(fastLower(auth.getNickname()), auth);
    }

    public void updatePlayerIfPresent(PlayerAuth auth) {
        cache.computeIfPresent(fastLower(auth.getNickname()), (name, cachedAuth) -> auth);
    }

    public void removePlayer(String user) {
        cache.remove(fastLower(user));
    }

    public boolean isAuthenticated(String user) {
        return user != null && cache.containsKey(fastLower(user));
    }

    public PlayerAuth getAuth(String user) {
        return user == null ? null : cache.get(fastLower(user));
    }

    public int getLogged() {
        return cache.size();
    }

    public Map<String, PlayerAuth> getCache() {
        return this.cache;
    }

    /**
     * Fast ASCII lowercase that returns the original String with zero heap allocation
     * whenever the username is already lowercase (eliminates GC pressure on Move/Packet hot paths).
     */
    private static String fastLower(String s) {
        int len = s.length();
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                return s.toLowerCase(Locale.ROOT);
            }
            if (c > 0x7F) {
                return s.toLowerCase(Locale.ROOT);
            }
        }
        return s;
    }
}
