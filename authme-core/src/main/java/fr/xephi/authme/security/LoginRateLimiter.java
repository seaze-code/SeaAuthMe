package fr.xephi.authme.security;

import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe, bounded per-IP/user pre-hash brute-force rate limiter.
 * Uses per-key atomic updates via {@link ConcurrentHashMap#compute} and selective
 * oldest-entry eviction (never global clear) so bot floods cannot reset active cooldowns.
 */
public final class LoginRateLimiter {

    private static final int MAX_ENTRIES = 4096;
    private static final int EVICT_BATCH_SIZE = 256;
    private static final long ENTRY_TTL_MS = 10 * 60 * 1000L; // 10 minutes
    private static final int FREE_ATTEMPTS = 3;

    private static final class State {
        int failures;
        long nextAllowedAtMs;
        long lastSeenMs;
    }

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public long getRemainingCooldownMs(String key) {
        State state = states.get(key);
        if (state == null) {
            return 0L;
        }
        long now = System.currentTimeMillis();
        long remaining;
        boolean expired;
        synchronized (state) {
            expired = (now - state.lastSeenMs) > ENTRY_TTL_MS;
            remaining = state.nextAllowedAtMs - now;
        }
        if (expired) {
            states.remove(key, state);
            return 0L;
        }
        return remaining > 0L ? remaining : 0L;
    }

    public void recordFailure(String key) {
        long now = System.currentTimeMillis();
        if (states.size() >= MAX_ENTRIES && !states.containsKey(key)) {
            evictStaleOrOldest(now);
        }
        states.compute(key, (k, existing) -> {
            State state = (existing == null) ? new State() : existing;
            synchronized (state) {
                if (existing != null && (now - state.lastSeenMs) > ENTRY_TTL_MS) {
                    state.failures = 0;
                    state.nextAllowedAtMs = 0L;
                }
                int f = ++state.failures;
                state.lastSeenMs = now;
                if (f >= FREE_ATTEMPTS) {
                    int step = Math.min(4, f - FREE_ATTEMPTS);
                    long cooldownMs = Math.min(15_000L, 1_500L << step);
                    state.nextAllowedAtMs = now + cooldownMs;
                }
            }
            return state;
        });
    }

    public void recordSuccess(String key) {
        states.remove(key);
    }

    /**
     * Evicts expired entries first; if still at capacity, evicts only the oldest inactive
     * (and then oldest overall) batch — NEVER clears the entire map so attackers cannot
     * wipe active brute-force cooldowns by flooding fake keys.
     */
    private void evictStaleOrOldest(long now) {
        states.entrySet().removeIf(e -> {
            State s = e.getValue();
            synchronized (s) {
                return (now - s.lastSeenMs) > ENTRY_TTL_MS;
            }
        });
        if (states.size() < MAX_ENTRIES) {
            return;
        }

        // Prefer evicting entries with no active cooldown first, ordered by oldest lastSeenMs
        states.entrySet().stream()
            .sorted(Comparator.comparingInt((Map.Entry<String, State> e) -> {
                State s = e.getValue();
                synchronized (s) {
                    return s.nextAllowedAtMs > now ? 1 : 0;
                }
            }).thenComparingLong(e -> {
                State s = e.getValue();
                synchronized (s) {
                    return s.lastSeenMs;
                }
            }))
            .limit(EVICT_BATCH_SIZE)
            .forEach(e -> states.remove(e.getKey(), e.getValue()));
    }
}
