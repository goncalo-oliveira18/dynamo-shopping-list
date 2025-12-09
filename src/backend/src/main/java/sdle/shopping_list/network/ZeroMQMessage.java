package sdle.shopping_list.network;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.dataformat.smile.databind.SmileMapper;

public class ZeroMQMessage<T> {
    private String messageType;
    private T payload;

    public ZeroMQMessage() {}

    public ZeroMQMessage(String messageType, T payload) {
        this.messageType = messageType;
        this.payload = payload;
    }

    public String getMessageType() { return messageType; }
    public void setMessageType(String messageType) { this.messageType = messageType; }

    public T getPayload() { return payload; }
    public void setPayload(T payload) { this.payload = payload; }

    // Serialize to Smile binary bytes
    public byte[] toBytes() throws Exception {
        SmileMapper mapper = new SmileMapper();
        return mapper.writeValueAsBytes(this);
    }

    // Deserialize from Smile binary bytes
    public static <T> ZeroMQMessage<T> fromBytes(byte[] bytes, Class<T> payloadClass) throws Exception {
        SmileMapper mapper = new SmileMapper();
        // Use Jackson's TypeFactory to bind generic type
        JavaType type = mapper.getTypeFactory().constructParametricType(ZeroMQMessage.class, payloadClass);
        return mapper.readValue(bytes, type);
    }
}
