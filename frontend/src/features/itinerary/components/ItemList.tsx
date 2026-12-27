import type { Item, ItemPatch, MoveTarget } from "@/lib/types/itinerary";

import type { ItemChange } from "../previewChanges";

import { itemKey, type Ghost } from "../../map/model/markers";

import ItineraryItemCard from "./ItineraryItemCard";

export type Destination = {
  dayId: string;
  label: string;
  size: number;
};

export type ItemActions = {
  // Existing itinerary editing props.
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

  // Google Maps P0 shared props.
  diffById: ReadonlyMap<string, ItemChange>;

  selectedKey: string | null;
  hoveredKey: string | null;

  markerLabels: ReadonlyMap<string, string>;
  ghosts: Ghost[];

  onSelectExtra: (key: string) => void;
  onHoverKey: (key: string | null) => void;
  onViewMap: () => void;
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
  diffById,
  hoveredKey,
  markerLabels,
  onHoverKey,
  onViewMap,
}: ItemActions & {
  items: Item[];
  dayId: string;
}) {
  return items.map((item) => (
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

      label={markerLabels.get(item.item_id)}

      isSelected={selectedItemId === item.item_id}

      isHovered={hoveredKey === itemKey(item.item_id)}

      isChanged={changedItemIds.has(item.item_id)}

      change={diffById.get(item.item_id)}

      error={itemErrors[item.item_id]}
      readOnly={readOnly}

      onSelect={() => onSelectItem(item.item_id)}

      onHover={(active) => onHoverKey(active ? itemKey(item.item_id) : null)}

      onViewMap={onViewMap}

      onEdit={(patch) => onUpdateItem(item.item_id, patch)}
    />
  ));
}
