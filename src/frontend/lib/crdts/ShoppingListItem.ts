import { LWWRegister, SerializedLWWRegister } from "./LWWRegister";
import { PNCounter, SerializedPNCounter } from "./PNCounter";

export enum ItemType {
	CHECKBOX = "CHECKBOX",
	QUANTITY = "QUANTITY",
}

export type SerializedShoppingListItem = {
	replicaId: number;
	target: SerializedPNCounter;
	acquired: SerializedPNCounter;
	checked: SerializedLWWRegister<boolean>;
	itemType: SerializedLWWRegister<ItemType>;
};

export class ShoppingListItem {
	private readonly replicaId: number;
	target: PNCounter;
	acquired: PNCounter;
	checked: LWWRegister<boolean>;
	itemType: LWWRegister<ItemType>;
	static ItemType = ItemType;

	constructor(replicaId: number, itemType: ItemType = ItemType.QUANTITY) {
		this.replicaId = replicaId;
		this.target = new PNCounter(replicaId);
		this.acquired = new PNCounter(replicaId);
		this.checked = new LWWRegister<boolean>(false);
		this.itemType = new LWWRegister<ItemType>(itemType);
	}

	incrementTarget(amount = 1): void {
		this.target.increment(amount);
	}

	decrementTarget(amount = 1): void {
		this.target.decrement(amount);
	}

	incrementAcquired(amount = 1): void {
		this.acquired.increment(amount);
	}

	decrementAcquired(amount = 1): void {
		this.acquired.decrement(amount);
	}

	check(): void {
		this.checked.set(true);
	}

	uncheck(): void {
		this.checked.set(false);
	}

	merge(other: ShoppingListItem): this {
		if (!(other instanceof ShoppingListItem)) return this;
		this.target.merge(other.target);
		this.acquired.merge(other.acquired);
		this.checked.merge(other.checked);
		this.itemType.merge(other.itemType);
		return this;
	}

	getTarget(): PNCounter {
		return this.target;
	}

	getAcquired(): PNCounter {
		return this.acquired;
	}

	getChecked(): LWWRegister<boolean> {
		return this.checked;
	}

	getItemType(): LWWRegister<ItemType> {
		return this.itemType;
	}

	getReplicaId(): number {
		return this.replicaId;
	}

	getTargetValue(): number {
		return this.target.getValue();
	}

	getAcquiredValue(): number {
		return this.acquired.getValue();
	}

	isCheckedValue(): boolean {
		return this.checked.getValue();
	}

	getItemTypeValue(): ItemType {
		return this.itemType.getValue();
	}

	toString(): string {
		return "ShoppingListItem{" +
			"target=" + this.getTargetValue() +
			", acquired=" + this.getAcquiredValue() +
			", checked=" + this.isCheckedValue() +
			"}";
	}

	equals(o: unknown): boolean {
		if (this === o) return true;
		if (!(o instanceof ShoppingListItem)) return false;
		return this.target === o.target && this.acquired === o.acquired && this.checked === o.checked;
	}

	toSerializable(): SerializedShoppingListItem {
		return {
			replicaId: this.replicaId,
			target: this.target.toSerializable(),
			acquired: this.acquired.toSerializable(),
			checked: this.checked.toSerializable(),
			itemType: this.itemType.toSerializable(),
		};
	}

	static fromSerializable(serialized: unknown, replicaId = 0): ShoppingListItem {
		if (!serialized || typeof serialized !== "object") {
			return new ShoppingListItem(replicaId);
		}
		const { replicaId: incomingReplicaId, itemType, target, acquired, checked } = serialized as Partial<SerializedShoppingListItem>;
		const resolvedReplica = incomingReplicaId ?? replicaId;
		const typeRegister = LWWRegister.fromSerializable<ItemType>(itemType, ItemType.QUANTITY);
		const item = new ShoppingListItem(resolvedReplica, typeRegister.getValue());
		item.target = PNCounter.fromSerializable(target, resolvedReplica);
		item.acquired = PNCounter.fromSerializable(acquired, resolvedReplica);
		item.checked = LWWRegister.fromSerializable<boolean>(checked, false);
		item.itemType = typeRegister;
		return item;
	}
}

export default ShoppingListItem;
