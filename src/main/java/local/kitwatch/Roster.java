package local.kitwatch;

import java.util.*;

/** All time values are monotonic milliseconds. No player data is saved to disk. */
final class Roster {
    final Map<UUID,PlayerLog> logs = new HashMap<>();
    private final Map<UUID,Long> projectiles = new LinkedHashMap<>();
    int minutes = 5;

    long timeout() { return minutes * 60_000L; }

    boolean expired(PlayerLog log, long now) {
        return !log.nearby && now - log.lastSeen >= timeout();
    }

    void expireAway(long now) {
        logs.values().removeIf(log -> expired(log, now));
    }

    PlayerLog enter(UUID id, long now) {
        PlayerLog log = logs.get(id);
        if (log == null || expired(log, now)) {
            log = new PlayerLog(id);
            logs.put(id, log);
        }
        log.nearby = true;
        log.lastSeen = now;
        return log;
    }

    void removeAbsent(Set<UUID> present, long now) {
        logs.values().removeIf(log -> {
            if (present.contains(log.id)) return false;
            if (log.nearby) log.leave();
            return expired(log, now);
        });
        var it = projectiles.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() < 600_000L) break;
            it.remove();
        }
    }

    boolean newProjectile(UUID id, long now) {
        if (projectiles.putIfAbsent(id, now) != null) return false;
        if (projectiles.size() > 4096) projectiles.remove(projectiles.keySet().iterator().next());
        return true;
    }

    void clear() { logs.clear(); projectiles.clear(); }
}
