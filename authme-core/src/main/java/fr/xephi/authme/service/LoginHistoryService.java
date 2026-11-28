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
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks recent successful and failed logins per player (last 10 entries) with async file persistence.
 */
public class LoginHistoryService {

    private static final int MAX_ENTRIES = 10;
    private static final DateTimeFormatter TIME_FMT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    public record Entry(long timestampMs, String maskedIp, boolean success) {
        public String formattedTime() {
            return TIME_FMT.format(Instant.ofEpochMilli(timestampMs));
        }
    }

    private final Path historyDir;
    private final BukkitService bukkitService;
    private final Map<String, Deque<Entry>> cache = new ConcurrentHashMap<>();

    @Inject
    LoginHistoryService(@DataFolder File dataFolder, BukkitService bukkitService) {
        this.historyDir = dataFolder.toPath().resolve("login-history");
        this.bukkitService = bukkitService;
    }

    /**
     * Records a successful login and returns the previous masked IP if it differs from the current one,
     * or {@code null} if this is the first login or the same IP.
     */
    public String recordSuccess(Player player) {
        String key = normalize(player.getName());
        String masked = maskIp(PlayerUtils.getPlayerIp(player));
        Deque<Entry> deque = getOrLoad(key);

        String previousIp = null;
        synchronized (deque) {
            for (Entry e : deque) {
                if (e.success()) {
                    previousIp = e.maskedIp();
                    break;
                }
            }
            addBounded(deque, new Entry(System.currentTimeMillis(), masked, true));
        }
        saveAsync(key, deque);

        if (previousIp != null && !previousIp.equals(masked)) {
            return previousIp;
        }
        return null;
    }

    public void recordFailure(String playerName, String rawIp) {
        String key = normalize(playerName);
        String masked = maskIp(rawIp);
        Deque<Entry> deque = getOrLoad(key);
        synchronized (deque) {
            addBounded(deque, new Entry(System.currentTimeMillis(), masked, false));
        }
        saveAsync(key, deque);
    }

    public List<Entry> getHistory(String playerName) {
        Deque<Entry> deque = getOrLoad(normalize(playerName));
        synchronized (deque) {
            return new ArrayList<>(deque);
        }
    }

    public void clearHistory(String playerName) {
        String key = normalize(playerName);
        cache.remove(key);
        bukkitService.runTaskAsynchronously(() -> {
            try {
                Files.deleteIfExists(fileFor(key));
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

    private Deque<Entry> getOrLoad(String key) {
        return cache.computeIfAbsent(key, this::loadFromDisk);
    }

    private Deque<Entry> loadFromDisk(String key) {
        Deque<Entry> deque = new ArrayDeque<>(MAX_ENTRIES);
        Path file = fileFor(key);
        if (!Files.exists(file)) {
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
            try {
                Files.createDirectories(historyDir);
                try (BufferedWriter writer = Files.newBufferedWriter(fileFor(key), StandardCharsets.UTF_8)) {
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
        // Safe filename (only alphanumeric + underscore)
        String safe = key.replaceAll("[^a-z0-9_]", "_");
        return historyDir.resolve(safe + ".log");
    }

    private static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
