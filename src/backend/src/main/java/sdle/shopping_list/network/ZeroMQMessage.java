package sdle.shopping_list.network;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.smile.SmileFactory;

/**
 * Generic wrapper for messages sent between nodes. Serialized with Smile.
 * Only carries the typed payload; the outer ZMQ frame already transports the message type.
 */
//contains either a CRDT operation or a gossip membership list
public class ZeroMQMessage<T> {
    private T payload;

    private static final ObjectMapper SMILE = new ObjectMapper(new SmileFactory());

    public ZeroMQMessage() {}

    public ZeroMQMessage(T payload) {
        this.payload = payload;
    }

    public T getPayload() { return payload; }
    public void setPayload(T payload) { this.payload = payload; }

    // Serialize to Smile bytes
    public byte[] toBytes() throws Exception {
        return SMILE.writeValueAsBytes(this);
    }

    // Deserialize from Smile bytes with known payload class
    public static <T> ZeroMQMessage<T> fromBytes(byte[] bytes, Class<T> payloadClass) throws Exception {
        JavaType type = SMILE.getTypeFactory().constructParametricType(ZeroMQMessage.class, payloadClass);
        return SMILE.readValue(bytes, type);
    }
}

