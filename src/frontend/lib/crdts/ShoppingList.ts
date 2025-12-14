import { ShoppingListItem } from "./ShoppingListItem";
import { ShoppingListItemMap, SerializedShoppingListItemMap } from "./ShoppingListItemMap";

export type SerializedShoppingList = {
	id: string;
	replicaId: number;
	shoppingListItems: SerializedShoppingListItemMap;
	deleted: boolean;
};

export class ShoppingList {
	private id: string;
	private replicaId: number;
	private shoppingListItems: ShoppingListItemMap;
	private deleted: boolean;

	constructor(id: string, replicaId = 0) {
		this.id = id;
		this.replicaId = replicaId;
		this.shoppingListItems = new ShoppingListItemMap(replicaId);
		this.deleted = false;
	}

	getId(): string {
		return this.id;
	}

	getShoppingListItems(): ShoppingListItemMap {
		return this.shoppingListItems;
	}

	getReplicaId(): number {
		return this.replicaId;
	}

	getDeleted(): boolean {
		return this.deleted;
	}

	setDeleted(value: boolean) {
		this.deleted = Boolean(value);
	}

	addItem(itemId: string, itemInit: any = {}): ShoppingListItem {
		const item = itemInit instanceof ShoppingListItem
			? itemInit
			: ShoppingListItem.fromSerializable(itemInit, this.replicaId);
		this.shoppingListItems.add(itemId, item);
		return item;
	}

	removeItem(itemId: string): void {
		this.shoppingListItems.remove(itemId);
	}

	merge(other: ShoppingList): this | void {
		if (!(other instanceof ShoppingList)) return;
		this.shoppingListItems.merge(other.shoppingListItems);
		this.deleted = this.deleted || other.deleted;
		return this;
	}

	toSerializable(): SerializedShoppingList {
		return {
			id: this.id,
			replicaId: this.replicaId,
			shoppingListItems: this.shoppingListItems.toSerializable(),
			deleted: this.deleted
		};
	}

	static fromSerializable(serialized: unknown, replicaId = 0): ShoppingList {
		if (!serialized || typeof serialized !== "object") {
			return new ShoppingList("", replicaId);
		}
		const { id = "", replicaId: incomingReplicaId, shoppingListItems } = serialized as Partial<SerializedShoppingList>;
		const resolvedReplicaId = incomingReplicaId ?? replicaId;
		const list = new ShoppingList(id, resolvedReplicaId);
		list.shoppingListItems = ShoppingListItemMap.fromSerializable(shoppingListItems, resolvedReplicaId);
		list.deleted = Boolean((serialized as any)?.deleted ?? false);
		return list;
	}
}

export default ShoppingList;
