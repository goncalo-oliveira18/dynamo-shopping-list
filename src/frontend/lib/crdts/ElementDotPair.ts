import { Dot } from "./Dot";

export class ElementDotPair<V> {
  private readonly element: V;
  private readonly dot: Dot;

  constructor(element: V, dot: Dot) {
    this.element = element;
    this.dot = dot;
  }

  getElement(): V {
    return this.element;
  }

  getDot(): Dot {
    return this.dot;
  }

  equals(other?: ElementDotPair<V>): boolean {
    if (!other) return false;
    const sameElement = this.element === other.element;
    return sameElement && this.dot.equals(other.dot);
  }

  toSerializable(valueSerializer: (value: V) => unknown = v => v): {
    element: unknown;
    dot: { replicaId: number; seq: number };
  } {
    return {
      element: valueSerializer(this.element),
      dot: this.dot.toSerializable(),
    };
  }

  static fromSerializable<V>(
    serialized: any,
    valueDeserializer: (value: any) => V = v => v as V,
  ): ElementDotPair<V> | null {
    if (!serialized || typeof serialized !== "object") return null;
    const dot = Dot.fromSerializable(serialized.dot);
    if (!dot) return null;
    return new ElementDotPair(valueDeserializer(serialized.element), dot);
  }
}

export default ElementDotPair;
