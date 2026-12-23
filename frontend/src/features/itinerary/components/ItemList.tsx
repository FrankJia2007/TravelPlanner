import type { Item } from "@/lib/types/itinerary";
import ItineraryItemCard from "./ItineraryItemCard";
export type ItemActions = {
  selectedItemId: string | null;
  changedItemIds: ReadonlySet<string>;
  itemErrors: Record<string, string>;
  readOnly: boolean;
  onSelectItem: (id: string) => void;
  onUpdateItem: (id: string, patch: Pick<Item, "title">) => void;
};
export default function ItemList({
  items,
  selectedItemId,
  changedItemIds,
  itemErrors,
  readOnly,
  onSelectItem,
  onUpdateItem,
}: ItemActions & { items: Item[] }) {
  return items.map((item, index) => (
    <ItineraryItemCard
      key={item.item_id}
      item={item}
      index={index}
      isSelected={selectedItemId === item.item_id}
      isChanged={changedItemIds.has(item.item_id)}
      error={itemErrors[item.item_id]}
      readOnly={readOnly}
      onSelect={() => onSelectItem(item.item_id)}
      onEdit={(patch) => onUpdateItem(item.item_id, patch)}
    />
  ));
}
