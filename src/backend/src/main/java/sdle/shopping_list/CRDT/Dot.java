package sdle.shopping_list.CRDT;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class Dot {
    private final Map<Integer, Integer> versions = new HashMap<>();

    public Dot() {}

    public Dot(Map<Integer, Integer> versions) {
        if (versions != null) {
            this.versions.putAll(versions);
        }
    }

    public Map<Integer, Integer> getAll() {
        return new HashMap<>(versions);
    }

    public Optional<Integer> get(int replicaId) {
        return Optional.ofNullable(versions.get(replicaId));
    }

    public int increment(int replicaId) {
        int next = versions.getOrDefault(replicaId, 0) + 1;
        versions.put(replicaId, next);
        return next;
    }

    public boolean hasSeen(int replicaId, int counter) {
        return versions.getOrDefault(replicaId, 0) >= counter;
    }

    public void merge(Dot other) {
        for (Map.Entry<Integer, Integer> entry : other.versions.entrySet()) {
            versions.merge(entry.getKey(), entry.getValue(), Math::max);
        }
    }

    public boolean isConcurrentWith(Dot other) {
        boolean thisGreater = false;
        boolean otherGreater = false;

        for (Integer id : allReplicaIds(other)) {
            int thisValue = versions.getOrDefault(id, 0);
            int otherValue = other.versions.getOrDefault(id, 0);

            if (thisValue > otherValue) thisGreater = true;
            if (thisValue < otherValue) otherGreater = true;

            if (thisGreater && otherGreater) return true;
        }
        return false;
    }

    public boolean isAtLeastAsRecentAs(Dot other) {
        for (Map.Entry<Integer, Integer> entry : other.versions.entrySet()) {
            if (versions.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    private Iterable<Integer> allReplicaIds(Dot other) {
        var all = new HashMap<>(versions);
        all.putAll(other.versions);
        return all.keySet();
    }

    @Override
    public String toString() {
        return "VersionVector" + versions;
    }
}