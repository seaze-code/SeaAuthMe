package fr.xephi.authme.service;

import fr.xephi.authme.initialization.DataFolder;
import fr.xephi.authme.util.PlayerUtils;
import org.bukkit.entity.Player;

import javax.inject.Inject;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Tracks recent successful and failed logins per player (last 10 entries) with
 * bounded in-memory caching and non-blocking async file persistence.
 */
public class LoginHistoryService {

    private static final int MAX_ENTRIES = 10;
    private static final int MAX_CACHE_PLAYERS = 2048;
    private static final int EVICT_BATCH = 256;
    private static final DateTimeFormatter TIME_FMT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    public record Entry(long timestampMs, String maskedIp, boolean success) {
        public String formattedTime() {
            return TIME_FMT.format(Instant.ofEpochMilli(timestampMs));
        }
    }

    private static final class CachedHistory {
        final Deque<Entry> entries;
        volatile long lastAccessedMs;

        CachedHistory(Deque<Entry> entries) {
            this.entries = entries;
            this.lastAccessedMs = System.currentTimeMillis();
        }
    }

    private final Path historyDir;
    private final BukkitService bukkitService;
    private final Map<String, CachedHistory> cache = new ConcurrentHashMap<>();

    @Inject
    LoginHistoryService(@DataFolder File dataFolder, BukkitService bukkitService) {
        this.historyDir = dataFolder.toPath().resolve("login-history").toAbsolutePath().normalize();
        this.bukkitService = bukkitService;
    }

    public String recordSuccess(Player player) {
        String key = normalize(player.getName());
        String masked = maskIp(PlayerUtils.getPlayerIp(player));
        CachedHistory cached = getOrLoad(key);

        String previousIp = null;
        synchronized (cached.entries) {
            for (Entry e : cached.entries) {
                if (e.success()) {
                    previousIp = e.maskedIp();
                    break;
                }
            }
            addBounded(cached.entries, new Entry(System.currentTimeMillis(), masked, true));
        }
        saveAsync(key, cached.entries);

        if (previousIp != null && !previousIp.equals(masked)) {
            return previousIp;
        }
        return null;
    }

    public void recordFailure(String playerName, String rawIp) {
        String key = normalize(playerName);
        String masked = maskIp(rawIp);
        CachedHistory cached = getOrLoad(key);
        synchronized (cached.entries) {
            addBounded(cached.entries, new Entry(System.currentTimeMillis(), masked, false));
        }
        saveAsync(key, cached.entries);
    }

    /** Loads history off-thread and delivers the snapshot back on the player's owning thread. */
    public void getHistoryAsync(Player player, Consumer<List<Entry>> callback) {
        String key = normalize(player.getName());
        CachedHistory existing = cache.get(key);
        if (existing != null) {
            existing.lastAccessedMs = System.currentTimeMillis();
            List<Entry> snapshot;
            synchronized (existing.entries) {
                snapshot = new ArrayList<>(existing.entries);
            }
            callback.accept(snapshot);
            return;
        }
        bukkitService.runTaskAsynchronously(() -> {
            CachedHistory loaded = getOrLoad(key);
            List<Entry> snapshot;
            synchronized (loaded.entries) {
                snapshot = new ArrayList<>(loaded.entries);
            }
            bukkitService.scheduleSyncTaskFromOptionallyAsyncTask(player, () -> {
                if (player.isOnline()) {
                    callback.accept(snapshot);
                }
            });
        });
    }

    public void clearHistory(String playerName) {
        String key = normalize(playerName);
        cache.remove(key);
        bukkitService.runTaskAsynchronously(() -> {
            try {
                Path target = fileFor(key);
                if (target != null) {
                    Files.deleteIfExists(target);
                }
            } catch (IOException ignored) {
            }
        });
    }

    public static String maskIp(String ip) {
        if (ip == null || ip.isEmpty()) {
            return "unknown";
        }
        int lastDot = ip.lastIndexOf('.');
        if (lastDot > 0) {
            return ip.substring(0, lastDot + 1) + "*";
        }
        int lastColon = ip.lastIndexOf(':');
        if (lastColon > 0) {
            return ip.substring(0, lastColon + 1) + "*";
        }
        return ip;
    }

    private CachedHistory getOrLoad(String key) {
        if (cache.size() >= MAX_CACHE_PLAYERS && !cache.containsKey(key)) {
            evictOldest();
        }
        CachedHistory cached = cache.computeIfAbsent(key, k -> new CachedHistory(loadFromDisk(k)));
        cached.lastAccessedMs = System.currentTimeMillis();
        return cached;
    }

    private void evictOldest() {
        cache.entrySet().stream()
            .sorted(Comparator.comparingLong(e -> e.getValue().lastAccessedMs))
            .limit(EVICT_BATCH)
            .forEach(e -> cache.remove(e.getKey(), e.getValue()));
    }

    private Deque<Entry> loadFromDisk(String key) {
        Deque<Entry> deque = new ArrayDeque<>(MAX_ENTRIES);
        Path file = fileFor(key);
        if (file == null || !Files.exists(file)) {
            return deque;
        }
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null && deque.size() < MAX_ENTRIES) {
                String[] parts = line.split("\\|", 3);
                if (parts.length == 3) {
                    long ts = Long.parseLong(parts[0]);
                    boolean ok = "1".equals(parts[1]);
                    deque.addLast(new Entry(ts, parts[2], ok));
                }
            }
        } catch (Exception ignored) {
        }
        return deque;
    }

    private void saveAsync(String key, Deque<Entry> deque) {
        List<Entry> snapshot;
        synchronized (deque) {
            snapshot = new ArrayList<>(deque);
        }
        bukkitService.runTaskAsynchronously(() -> {
            Path file = fileFor(key);
            if (file == null) {
                return;
            }
            try {
                Files.createDirectories(historyDir);
                try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                    for (Entry e : snapshot) {
                        writer.write(e.timestampMs() + "|" + (e.success() ? "1" : "0") + "|" + e.maskedIp());
                        writer.newLine();
                    }
                }
            } catch (IOException ignored) {
            }
        });
    }

    private static void addBounded(Deque<Entry> deque, Entry entry) {
        deque.addFirst(entry);
        while (deque.size() > MAX_ENTRIES) {
            deque.removeLast();
        }
    }

    private Path fileFor(String key) {
        String safe = key.replaceAll("[^a-z0-9_]", "_");
        if (safe.isEmpty()) {
            return null;
        }
        Path resolved = historyDir.resolve(safe + ".log").normalize();
        return resolved.startsWith(historyDir) ? resolved : null;
    }

    private static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
