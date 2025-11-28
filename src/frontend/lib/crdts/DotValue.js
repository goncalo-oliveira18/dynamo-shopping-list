export class DotValue {
    constructor(id, event, value) {
        this.id = id;
        this.event = event;
        this.value = value;
    }

    getValue() {
        return this.value
    }

    toSerializable(valueSerializer = value => value) {
        return {
            id: this.id,
            event: this.event,
            value: valueSerializer(this.value),
        }
    }

    static fromSerializable(serialized, valueDeserializer = value => value) {
        if (!serialized) return null
        return new DotValue(
            serialized.id,
            serialized.event,
            valueDeserializer(serialized.value)
        )
    }

    toString() {
        return "DottedValue{" +
                "id=" + this.id +
                ", event=" + this.event +
                ", value=" + this.value +
                '}';
    }
}
