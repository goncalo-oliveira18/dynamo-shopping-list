package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ShoppingListItemMap<K> {

     @JsonProperty("replicaId")
     private Integer replicaId;

     @JsonProperty("keys")
     private AWSet<K> keys;

    @JsonProperty("values")
    @JsonAlias("shoppingListItemValues")
     private Map<K, ShoppingListItem> values;

     /** Jackson constructor */
     @JsonCreator
     public ShoppingListItemMap(
             @JsonProperty("replicaId") Integer replicaId,
             @JsonProperty("keys") AWSet<K> keys,
             @JsonProperty("values") Map<K,ShoppingListItem>  values
     ) {
         this.replicaId = replicaId;
         this.keys = keys != null ? keys : new AWSet<>(replicaId, null, null);
         this.values = values != null ? new HashMap<>(values) : new HashMap<>();
     }

     public ShoppingListItemMap(Integer replicaId) {
         this.replicaId = replicaId;
         this.keys = new AWSet<>(replicaId, null, null);
         this.values = new HashMap<>();
     }

     public synchronized Integer getReplicaId() {
        return replicaId;
    }

    public synchronized void setReplicaId(Integer replicaId) {
        this.replicaId = replicaId;
        this.keys.setReplicaId(replicaId);
    }



    public synchronized AWSet<K> getKeys() {
        return keys;
    }

    public synchronized void setKeys(AWSet<K> keys) {
        this.keys = keys;
    }

    public Map<K, ShoppingListItem> getValues() {
        return values;
    }

    @JsonProperty("shoppingListItemValues")
    public synchronized Map<K,ShoppingListItem> getShoppingListItemValues() {
        return new HashMap<>(values);
    }

    @JsonProperty("shoppingListItemValues")
    public synchronized void setShoppingListItemValues(Map<K, ShoppingListItem> values) {
        this.values = values != null ? new HashMap<>(values) : new HashMap<>();
    }

    @JsonIgnore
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

            // valores e do hashmap
            if (this.values.containsKey(key)) {
                this.values.get(key).merge(remoteValue);
            } else if (this.keys.contains(key)) {
                ShoppingListItem newValue = new ShoppingListItem(this.replicaId, remoteValue.getItemType().getValue());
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
