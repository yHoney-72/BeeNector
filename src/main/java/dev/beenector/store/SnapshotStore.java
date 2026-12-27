package dev.beenector.store;

import dev.beenector.model.ApiSnapshot;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class SnapshotStore {
    private final Map<String, ApiSnapshot> snapshots = new ConcurrentHashMap<>();

    public void save(ApiSnapshot snapshot){
        Objects.requireNonNull(snapshot, "snapshot cannot be null");
        snapshots.put(snapshot.key(),snapshot);
   }
   public Optional<ApiSnapshot> get(String key){
        if(key==null || key.isBlank()){
            return  Optional.empty();
        }
        return Optional.ofNullable(snapshots.get(key));
   }
   public List<ApiSnapshot> all(){
        return List.copyOf(snapshots.values());
   }
   public int size(){
        return snapshots.size();
   }
   public void clear(){
        snapshots.clear();
   }
   public List<ApiSnapshot> safeOnly(){
        return snapshots.values().stream().filter(ApiSnapshot::isSafeMethod).toList();
   }
}
