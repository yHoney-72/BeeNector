package dev.beenector.store;

import dev.beenector.model.ApiSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory store holding the latest snapshot per "METHOD /path".
 */
public class SnapshotStore {

    private final ConcurrentHashMap<String, ApiSnapshot> snapshots = new ConcurrentHashMap<>();

    public void save(ApiSnapshot snapshot) {
        snapshots.put(snapshot.key(), snapshot);
    }

    public Optional<ApiSnapshot> get(String key) {
        return Optional.ofNullable(snapshots.get(key));
    }

    public List<ApiSnapshot> all() {
        return Collections.unmodifiableList(new ArrayList<>(snapshots.values()));
    }

    public List<ApiSnapshot> safeOnly() {
        return snapshots.values().stream()
                .filter(ApiSnapshot::isSafeMethod)
                .toList();
    }

    public int size() {
        return snapshots.size();
    }

    public void clear() {
        snapshots.clear();
    }
}