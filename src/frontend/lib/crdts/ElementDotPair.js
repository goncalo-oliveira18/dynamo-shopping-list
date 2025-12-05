import { Dot } from "./Dot.js"

export class ElementDotPair {
    constructor(element, dot) {
        this.element = element
        this.dot = dot
    }

    equals(other) {
        return other instanceof ElementDotPair &&
            this.dot?.equals(other.dot) &&
            this.element === other.element
    }

    toSerializable(valueSerializer = value => value) {
        return {
            element: valueSerializer(this.element),
            dot: this.dot?.toSerializable() ?? null,
        }
    }

    static fromSerializable(serialized, valueDeserializer = value => value) {
        if (!serialized || typeof serialized !== "object") {
            return null
        }
        const dot = Dot.fromSerializable(serialized.dot)
        return new ElementDotPair(valueDeserializer(serialized.element), dot)
    }
}
