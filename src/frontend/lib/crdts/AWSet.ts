import { Dot } from "./Dot";
import { ElementDotPair } from "./ElementDotPair";

export type SerializedAWSet<V> = {
  replicaId: number;
  set: ReturnType<ElementDotPair<V>["toSerializable"]>[];
  causalContext: ReturnType<Dot["toSerializable"]>[];
  elements: V[];
};

const hasDot = (context: Set<Dot>, dot?: Dot): boolean => {
  if (!dot) return false;
  for (const existing of context) {
    if (existing.equals(dot)) return true;
  }
  return false;
};

const addDotIfMissing = (context: Set<Dot>, dot?: Dot): void => {
  if (dot && !hasDot(context, dot)) {
    context.add(dot);
  }
};

const dotKey = (dot?: Dot): string | undefined => dot?.toKey();

export class AWSet<V> {
  private replicaId: number;
  private set: Map<string, ElementDotPair<V>>;
  private causalContext: Set<Dot>;

  constructor(replicaId: number, set?: Map<string, ElementDotPair<V>>, causalContext?: Set<Dot>) {
    this.replicaId = replicaId;
    this.set = set ? new Map(set) : new Map();
    this.causalContext = causalContext ? new Set(causalContext) : new Set();
  }

  add(value: V): void {
    const dot = Dot.next(this.replicaId, this.causalContext);
    const pair = new ElementDotPair(value, dot);
    const key = dotKey(dot);
    if (key) {
      this.set.set(key, pair);
      addDotIfMissing(this.causalContext, dot);
    }
  }

  remove(value: V): void {
    if (value === null || value === undefined) return;
    const nextSet = new Map<string, ElementDotPair<V>>();

    for (const [key, pair] of this.set.entries()) {
      if (pair.getElement() === value) {
        addDotIfMissing(this.causalContext, pair.getDot());
        continue;
      }
      nextSet.set(key, pair);
    }
    this.set = nextSet;
  }

  getElements(): Set<V> {
    return new Set([...this.set.values()].map(pair => pair.getElement()));
  }

  contains(value: V): boolean {
    for (const pair of this.set.values()) {
      if (pair.getElement() === value) return true;
    }
    return false;
  }

  getReplicaId(): number {
    return this.replicaId;
  }

  setReplicaId(replicaId: number): void {
    this.replicaId = replicaId;
  }

  getCausalContext(): Set<Dot> {
    return new Set(this.causalContext);
  }

  getRawPairs(): Set<ElementDotPair<V>> {
    return new Set(this.set.values());
  }

  merge(other: AWSet<V>): this {
    const merged = new Map<string, ElementDotPair<V>>();

    // Keep common entries
    for (const [key, pair] of this.set.entries()) {
      if (other.set.has(key)) {
        merged.set(key, pair);
      }
    }

    // Add unseen from this
    for (const pair of this.set.values()) {
      if (!hasDot(other.causalContext, pair.getDot())) {
        const key = dotKey(pair.getDot());
        if (key) merged.set(key, pair);
      }
    }

    // Add unseen from other
    for (const pair of other.set.values()) {
      if (!hasDot(this.causalContext, pair.getDot())) {
        const key = dotKey(pair.getDot());
        if (key) merged.set(key, pair);
      }
    }

    this.set = merged;
    for (const dot of other.causalContext) {
      addDotIfMissing(this.causalContext, dot);
    }
    return this;
  }

  toString(): string {
    return "AWSet{" +
      "replicaId=" + this.replicaId +
      ", elements=" + JSON.stringify([...this.getElements()]) +
      ", causalContext=" + JSON.stringify([...this.causalContext].map(dot => dot.toSerializable())) +
      "}";
  }

  toSerializable(valueSerializer: (value: V) => unknown = v => v): SerializedAWSet<V> {
    return {
      replicaId: this.replicaId,
      set: [...this.set.values()].map(pair => pair.toSerializable(valueSerializer)),
      causalContext: [...this.causalContext].map(dot => dot.toSerializable()),
      elements: [...this.getElements()],
    };
  }

  static fromSerializable<V>(
    serialized: unknown,
    { replicaId = 0, valueDeserializer = (value: any) => value as V }: { replicaId?: number; valueDeserializer?: (value: any) => V } = {},
  ): AWSet<V> {
    if (!serialized || typeof serialized !== "object") {
      return new AWSet<V>(replicaId);
    }
    const { replicaId: incomingReplicaId, set: rawSet, causalContext: rawContext } = serialized as Partial<SerializedAWSet<V>>;
    const resolvedReplicaId = replicaId ?? incomingReplicaId ?? 0;
    const set = new AWSet<V>(resolvedReplicaId);

    const entries = Array.isArray(rawSet) ? rawSet : [];
    set.set = new Map();
    entries.forEach((entry: any) => {
      const pair = ElementDotPair.fromSerializable(entry, valueDeserializer);
      const key = dotKey(pair?.getDot());
      if (pair && key) {
        set.set.set(key, pair);
      }
    });

    const dots = Array.isArray(rawContext) ? rawContext : [];
    set.causalContext = new Set();
    dots.forEach((payload: any) => {
      const dot = Dot.fromSerializable(payload);
      addDotIfMissing(set.causalContext, dot ?? undefined);
    });

    return set;
  }
}

export default AWSet;