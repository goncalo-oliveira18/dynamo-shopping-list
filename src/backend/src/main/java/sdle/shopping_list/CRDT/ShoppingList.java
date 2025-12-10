package sdle.shopping_list.CRDT;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.smile.databind.SmileMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

public class ShoppingList implements Mergeable<ShoppingList> {
    @JsonProperty("id")
    private String id;

    @JsonProperty("shoppingListItems")
    private ShoppingListItemMap<String> shoppingListItems;

    @JsonProperty("deleted")
    private LWWRegister<Boolean> deleted; // to mark the shopping list as deleted

    @JsonProperty("replicaId")
    private Integer replicaId;


    @JsonCreator
    public ShoppingList(@JsonProperty("id") String id,
                        @JsonProperty("shoppingListItems") ShoppingListItemMap<String> shoppingListItems,
                        @JsonProperty("deleted") LWWRegister<Boolean> deleted, @JsonProperty("replicaId") Integer replicaId) {
        this.id = id;
        this.shoppingListItems =  shoppingListItems;
        this.deleted = deleted;
        this.replicaId = replicaId;
    }

    // convenience ctor for a new list
    public ShoppingList(String id, Integer replicaId) {
        this.id = id;
        this.shoppingListItems = new ShoppingListItemMap<>(replicaId);
        this.deleted = new LWWRegister<>(false);
        this.replicaId = replicaId;
    }

    public String getId() { return id; }
    public ShoppingListItemMap<String> getShoppingListItems() { return shoppingListItems; }
    public LWWRegister<Boolean> getDeleted() { return deleted; }
    public Integer getReplicaId() {
        return replicaId;
    }

    // merge must combine AWMap and LWW register using their merge rules
    public void merge(ShoppingList other) {
        this.shoppingListItems.merge(other.shoppingListItems);
        this.deleted.merge(other.deleted);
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

        // Smile binary serialization
        public byte[] toBinaryJson() {
            try {
                SmileMapper smileMapper = new SmileMapper();
                smileMapper.registerModule(new JavaTimeModule());
                smileMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
                return smileMapper.writeValueAsBytes(this);
            } catch (Exception e) {
                throw new RuntimeException("Failed to serialize shopping list to binary", e);
            }
        }

        public static ShoppingList fromBinaryJson(byte[] smileData) {
            try {
                SmileMapper smileMapper = new SmileMapper();
                smileMapper.registerModule(new JavaTimeModule());
                smileMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
                return smileMapper.readValue(smileData, ShoppingList.class);
            } catch (Exception e) {
                throw new RuntimeException("Failed to deserialize shopping list from binary", e);
            }
        }
    }
