package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ShoppingListItemMap<K> {

     @JsonProperty("replicaId")
     private int replicaId;

     @JsonProperty("keys")
     private AWSet<K> keys;

     @JsonProperty("values")
     private Map<K, ShoppingListItem> values;

     /** Jackson constructor */
     @JsonCreator
     public ShoppingListItemMap(
             @JsonProperty("replicaId") int replicaId,
             @JsonProperty("keys") AWSet<K> keys,
             @JsonProperty("values") Map<K,ShoppingListItem>  values
     ) {
         this.replicaId = replicaId;
         this.keys = keys != null ? keys : new AWSet<>(replicaId, null, null);
         this.values = values != null ? new HashMap<>(values) : new HashMap<>();
     }

     public ShoppingListItemMap(int replicaId) {
         this.replicaId = replicaId;
         this.keys = new AWSet<>(replicaId, null, null);
         this.values = new HashMap<>();
     }

     public synchronized int getReplicaId() {
        return replicaId;
    }

    public synchronized void setReplicaId(int replicaId) {
        this.replicaId = replicaId;
        this.keys.setReplicaId(replicaId);
    }



    public synchronized AWSet<K> getKeys() {
        return keys;
    }

    public synchronized void setKeys(AWSet<K> keys) {
        this.keys = keys;
    }

    public synchronized Map<K,ShoppingListItem> getShoppingListItemalues() {
        return new HashMap<>(values);
    }

    public synchronized void setShoppingListItemalues(Map<K, ShoppingListItem> values) {
        this.values = new HashMap<>(values);
    }

    public synchronized  ShoppingListItem getShoppingListItemValue(K key) {
        return values.get(key);
    }


    public synchronized void add(K key, ShoppingListItem value) {
        values.put(key, value);
        keys.add(key);
    }

    public synchronized void remove(K key) {
        if (values.remove(key) != null) {
            keys.remove(key);
        }
    }

    public synchronized void merge(ShoppingListItemMap<K> other) {
        // Make a copy of local keys before merging
        Set<K> oldKeys = new HashSet<>(this.keys.getElements());

        // Merge the key sets (AWSet)
        this.keys.merge(other.keys);

        // Remove local values whose keys are no longer present after merge
        for (K k : oldKeys) {
            if (!this.keys.contains(k)) {
                this.values.remove(k);
            }
        }

        // Merge values of keys present in either map
        for (Map.Entry<K, ShoppingListItem> remoteEntry : other.values.entrySet()) {
            K key = remoteEntry.getKey();
            ShoppingListItem remoteValue = remoteEntry.getValue();

            if (this.values.containsKey(key)) {
                this.values.get(key).merge(remoteValue);
            } else if (this.keys.contains(key)) {
                ShoppingListItem newValue = new ShoppingListItem(this.replicaId);
                newValue.merge(remoteValue);
                this.values.put(key, newValue);
            }
        }
    }


    @JsonIgnore
    public synchronized Map<K, ShoppingListItem> getAll() {
        Map<K, ShoppingListItem> plain = new HashMap<>();
        values.forEach((key, value) -> plain.put(key, value));
        return plain;
    }

    @Override
    public synchronized String toString() {
        return "AWMap{" +
                "replicaId=" + replicaId +
                ", values=" + getAll() +
                '}';
    }
}
