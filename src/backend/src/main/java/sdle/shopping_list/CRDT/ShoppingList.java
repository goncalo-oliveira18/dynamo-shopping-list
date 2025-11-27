package sdle.shopping_list.CRDT;
import com.fasterxml.jackson.databind.ObjectMapper;

public class ShoppingList {
    private String id;
    private AWMap<String, ShoppingListItem> shoppingListItems;
    private LWWRegister<Boolean> deleted; // to mark the shopping list as deleted

    public ShoppingList(String id,
                        AWMap<String, ShoppingListItem> shoppingListItems,
                        LWWRegister<Boolean> deleted) {
        this.id = id;
        this.shoppingListItems = shoppingListItems;
        this.deleted = deleted;
    }

    // convenience ctor for a new list
    public ShoppingList(String id, int localReplicaId) {
        this.id = id;
        this.shoppingListItems = new AWMap<>(localReplicaId);
        this.deleted = new LWWRegister<>(false);
    }

    public String getId() { return id; }
    public AWMap<String, ShoppingListItem> getShoppingListItems() { return shoppingListItems; }
    public LWWRegister<Boolean> getDeleted() { return deleted; }


    // merge must combine AWMap and LWW register using their merge rules
    public void merge(ShoppingList other) {
        this.shoppingListItems.merge(other.shoppingListItems);
        this.deleted.merge(other.deleted);
    }

    public String toJson() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        return mapper.writeValueAsString(this);
    }

    // Deserialize JSON string to ShoppingList instance
    public static ShoppingList fromJson(String json) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        return mapper.readValue(json, ShoppingList.class);
    }
}
