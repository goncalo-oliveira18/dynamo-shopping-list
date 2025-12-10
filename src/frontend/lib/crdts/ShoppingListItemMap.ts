import { AWSet, SerializedAWSet } from "./AWSet";
import { ShoppingListItem, SerializedShoppingListItem } from "./ShoppingListItem";

export type SerializedShoppingListItemMap = {
	replicaId: number;
	keys: SerializedAWSet<string>;
	values: Record<string, SerializedShoppingListItem | null>;
	shoppingListItemValues?: Record<string, SerializedShoppingListItem | null>;
};

export class ShoppingListItemMap {
	private replicaId: number;
	private keys: AWSet<string>;
	private values: Map<string, ShoppingListItem>;

	constructor(replicaId: number, { keys = null, values = null }: { keys?: AWSet<string> | null; values?: Map<string, ShoppingListItem> | null } = {}) {
		this.replicaId = replicaId;
		this.keys = keys instanceof AWSet ? keys : new AWSet<string>(replicaId);
		this.values = values instanceof Map ? new Map(values) : new Map();
	}

	getReplicaId(): number {
		return this.replicaId;
	}

	setReplicaId(replicaId: number): void {
		this.replicaId = replicaId;
		this.keys.setReplicaId(replicaId);
	}

	getKeys(): AWSet<string> {
		return this.keys;
	}

	getValues(): Map<string, ShoppingListItem> {
		return new Map(this.values);
	}

	get(key: string): ShoppingListItem | null {
		return this.values.get(key) ?? null;
	}

	add(key: string, value: ShoppingListItem): void {
		this.values.set(key, value);
		this.keys.add(key);
	}

	remove(key: string): void {
		if (this.values.delete(key)) {
			this.keys.remove(key);
		}
	}

	merge(other: ShoppingListItemMap): this {
		if (!(other instanceof ShoppingListItemMap)) return this;

		const oldKeys = new Set(this.keys.getElements());
		this.keys.merge(other.keys);

		for (const key of oldKeys) {
			if (!this.keys.contains(key)) {
				this.values.delete(key);
			}
		}

		for (const [key, remoteValue] of other.values.entries()) {
			if (this.values.has(key)) {
				this.values.get(key)?.merge(remoteValue);
			} else if (this.keys.contains(key)) {
				const serialized = remoteValue?.toSerializable?.() ?? remoteValue;
				const cloned = ShoppingListItem.fromSerializable(serialized, this.replicaId);
				this.values.set(key, cloned);
			}
		}
		return this;
	}

	getAll(): Map<string, ShoppingListItem> {
		return new Map(this.values);
	}

	toSerializable(): SerializedShoppingListItemMap {
		const values: Record<string, SerializedShoppingListItem | null> = {};
		this.values.forEach((value, key) => {
			values[key] = value?.toSerializable?.() ?? null;
		});
		// Keep both fields for compatibility with existing snapshots/consumers.
		return {
			replicaId: this.replicaId,
			keys: this.keys.toSerializable(v => v),
			values,
			shoppingListItemValues: values,
		};
	}

	static fromSerializable(serialized: unknown, replicaId = 0): ShoppingListItemMap {
		if (!serialized || typeof serialized !== "object") {
			return new ShoppingListItemMap(replicaId);
		}

		const { replicaId: incomingReplicaId, keys: rawKeys, shoppingListItemValues, values } = serialized as Partial<SerializedShoppingListItemMap>;
		const resolvedReplicaId = incomingReplicaId ?? replicaId;
		const keys = AWSet.fromSerializable<string>(rawKeys, { replicaId: resolvedReplicaId });
		const map = new ShoppingListItemMap(resolvedReplicaId, { keys });

		const serializedValues =
			shoppingListItemValues && typeof shoppingListItemValues === "object"
				? shoppingListItemValues
				: values;

		const entries = serializedValues && typeof serializedValues === "object"
			? Object.entries(serializedValues as Record<string, SerializedShoppingListItem | null>)
			: [];
		entries.forEach(([key, payload]) => {
			map.values.set(key, ShoppingListItem.fromSerializable(payload ?? undefined, resolvedReplicaId));
		});
		return map;
	}
}

export default ShoppingListItemMap;
