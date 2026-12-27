import type { Item } from "@/lib/types/itinerary";
import type { ItemChange } from "../previewChanges";
import type { Ghost } from "../../map/model/markers";

import ItineraryItemCard from "./ItineraryItemCard";

export type ItemActions = {
  selectedItemId: string | null;

  changedItemIds: ReadonlySet<string>;
  diffById: ReadonlyMap<string, ItemChange>;

  selectedKey: string | null;
  hoveredKey: string | null;

  markerLabels: ReadonlyMap<string, string>;
  ghosts: Ghost[];

  itemErrors: Record<string, string>;
  readOnly: boolean;

  onSelectItem: (id: string) => void;
  onSelectExtra: (key: string) => void;
  onHoverKey: (key: string | null) => void;
  onViewMap: () => void;

  onUpdateItem: (id: string, patch: Pick<Item, "title">) => void;
};

export default function ItemList({
  items,
  selectedItemId,
  changedItemIds,
  diffById,
  hoveredKey,
  markerLabels,
  itemErrors,
  readOnly,
  onSelectItem,
  onHoverKey,
  onViewMap,
  onUpdateItem,
}: ItemActions & { items: Item[] }) {
  return items.map((item) => (
    <ItineraryItemCard
      key={item.item_id}
      item={item}

      label={markerLabels.get(item.item_id)}

      isSelected={selectedItemId === item.item_id}

      isHovered={hoveredKey === "item:" + item.item_id}

      isChanged={changedItemIds.has(item.item_id)}

      change={diffById.get(item.item_id)}

      error={itemErrors[item.item_id]}
      readOnly={readOnly}

      onSelect={() => onSelectItem(item.item_id)}

      onHover={(active) => onHoverKey(active ? "item:" + item.item_id : null)}

      onViewMap={onViewMap}

      onEdit={(patch) => onUpdateItem(item.item_id, patch)}
    />
  ));
}
