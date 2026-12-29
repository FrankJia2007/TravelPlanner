import type { Item, ItemPatch, MoveTarget } from "@/lib/types/itinerary";
import ItineraryItemCard from "./ItineraryItemCard";
export type Destination = { dayId: string; label: string; size: number };
export type ItemActions = {
  warnings: ReadonlyMap<string, string[]>;
  currency: string;
  onTimePending: (pending: boolean) => void;
  destinations: Destination[];
  onMoveItem: (itemId: string, target: MoveTarget) => void;
  onRemoveItem: (itemId: string) => void;
  onAddItem: (dayId: string) => void;
  selectedItemId: string | null;
  changedItemIds: ReadonlySet<string>;
  itemErrors: Record<string, string>;
  readOnly: boolean;
  onSelectItem: (id: string) => void;
  onUpdateItem: (id: string, patch: ItemPatch) => void;
};
export default function ItemList({
  items,
  warnings,
  dayId,
  currency,
  onTimePending,
  destinations,
  onMoveItem,
  onRemoveItem,
  selectedItemId,
  changedItemIds,
  itemErrors,
  readOnly,
  onSelectItem,
  onUpdateItem,
}: ItemActions & { items: Item[]; dayId: string }) {
  return items.map((item, index) => (
    <ItineraryItemCard
      key={item.item_id}
      item={item}
      onTimePending={onTimePending}
      currency={currency}
      dayId={dayId}
      warnings={warnings.get(item.item_id)}
      destinations={destinations}
      onMove={(target) => onMoveItem(item.item_id, target)}
      onRemove={() => onRemoveItem(item.item_id)}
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
