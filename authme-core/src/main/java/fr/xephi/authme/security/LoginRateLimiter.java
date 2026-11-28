package fr.xephi.authme.security;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Lock-free, bounded per-IP/user pre-hash brute-force rate limiter.
 * Applies progressive cooldowns (1.5s -> 3s -> 6s -> 15s) after repeated failed logins
 * so credential-stuffing bots are rejected in O(1) before burning CPU on BCrypt/Argon2.
 */
public final class LoginRateLimiter {

    private static final int MAX_ENTRIES = 4096;
    private static final long ENTRY_TTL_MS = 10 * 60 * 1000L; // 10 minutes
    private static final int FREE_ATTEMPTS = 3;

    private static final class State {
        volatile int failures;
        volatile long nextAllowedAtMs;
        volatile long lastSeenMs;
    }

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public long getRemainingCooldownMs(String key) {
        State state = states.get(key);
        if (state == null) {
            return 0L;
        }
        long now = System.currentTimeMillis();
        if (now - state.lastSeenMs > ENTRY_TTL_MS) {
            states.remove(key, state);
            return 0L;
        }
        long remaining = state.nextAllowedAtMs - now;
        return remaining > 0L ? remaining : 0L;
    }

    public void recordFailure(String key) {
        long now = System.currentTimeMillis();
        if (states.size() >= MAX_ENTRIES) {
            evictExpired(now);
        }
        State state = states.computeIfAbsent(key, k -> new State());
        int f = ++state.failures;
        state.lastSeenMs = now;
        if (f >= FREE_ATTEMPTS) {
            int step = Math.min(4, f - FREE_ATTEMPTS);
            long cooldownMs = Math.min(15_000L, 1_500L << step);
            state.nextAllowedAtMs = now + cooldownMs;
        }
    }

    public void recordSuccess(String key) {
        states.remove(key);
    }

    private void evictExpired(long now) {
        states.entrySet().removeIf(e -> now - e.getValue().lastSeenMs > ENTRY_TTL_MS);
        if (states.size() >= MAX_ENTRIES) {
            states.clear();
        }
    }
}
