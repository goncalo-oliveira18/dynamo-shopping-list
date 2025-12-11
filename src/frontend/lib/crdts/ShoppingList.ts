import { LWWRegister, SerializedLWWRegister } from "./LWWRegister";
import { ShoppingListItem } from "./ShoppingListItem";
import { ShoppingListItemMap, SerializedShoppingListItemMap } from "./ShoppingListItemMap";

export type SerializedShoppingList = {
	id: string;
	replicaId: number;
	shoppingListItems: SerializedShoppingListItemMap;
	deleted: SerializedLWWRegister<boolean>;
};

export class ShoppingList {
	private id: string;
	private replicaId: number;
	private shoppingListItems: ShoppingListItemMap;
	private deleted: LWWRegister<boolean>;

	constructor(id: string, replicaId = 0) {
		this.id = id;
		this.replicaId = replicaId;
		this.shoppingListItems = new ShoppingListItemMap(replicaId);
		this.deleted = new LWWRegister<boolean>(false);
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

	getDeleted(): LWWRegister<boolean> {
		return this.deleted;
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
		this.deleted.merge(other.deleted);
		return this;
	}

	toSerializable(): SerializedShoppingList {
		return {
			id: this.id,
			replicaId: this.replicaId,
			shoppingListItems: this.shoppingListItems.toSerializable(),
			deleted: this.deleted.toSerializable(),
		};
	}

	static fromSerializable(serialized: unknown, replicaId = 0): ShoppingList {
		if (!serialized || typeof serialized !== "object") {
			return new ShoppingList("", replicaId);
		}
		const { id = "", replicaId: incomingReplicaId, shoppingListItems, deleted } = serialized as Partial<SerializedShoppingList>;
		const resolvedReplicaId = incomingReplicaId ?? replicaId;
		const list = new ShoppingList(id, resolvedReplicaId);
		list.shoppingListItems = ShoppingListItemMap.fromSerializable(shoppingListItems, resolvedReplicaId);
		list.deleted = LWWRegister.fromSerializable<boolean>(deleted, false);
		return list;
	}
}

export default ShoppingList;
