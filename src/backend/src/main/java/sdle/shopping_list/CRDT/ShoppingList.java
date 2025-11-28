package sdle.shopping_list.CRDT;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

public class ShoppingList implements CRDTSingleMergeable<ShoppingList> {
    @JsonProperty("id")
    private String id;
    @JsonProperty("shoppingListItems")
    private AWMap<String, ShoppingListItem> shoppingListItems;
    @JsonProperty("deleted")
    private LWWRegister<Boolean> deleted; // to mark the shopping list as deleted

    @JsonCreator
    public ShoppingList(@JsonProperty("id") String id,
                        @JsonProperty("shoppingListItems") AWMap<String, ShoppingListItem> shoppingListItems,
                        @JsonProperty("deleted") LWWRegister<Boolean> deleted) {
        this.id = id;
        this.shoppingListItems = shoppingListItems != null ? shoppingListItems : new AWMap<>(0);
        this.deleted = deleted != null ? deleted : new LWWRegister<>(false);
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
    public ShoppingList merge(ShoppingList other) {
        this.shoppingListItems.merge(other.shoppingListItems);
        this.deleted.merge(other.deleted);
        return this;
    }

    public String toJson() throws Exception {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return mapper.writeValueAsString(this);
    }

    // Deserialize JSON string to ShoppingList instance
    public static ShoppingList fromJson(String json) throws Exception {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return mapper.readValue(json, ShoppingList.class);
    }
}
