import { createStore } from "zustand";
import type {
  Trip,
  Itinerary,
  Item,
  ChatMessage,
  ChatResult,
} from "@/lib/types/itinerary";
export type Mode =
  | "editing"
  | "generating"
  | "generateFailed"
  | "saving"
  | "aiPending"
  | "previewing"
  | "conflict";
type State = {
  baseline: Itinerary;
  draft: Itinerary;
  version: number;
  preview: Itinerary | null;
  mode: Mode;
  selectedDayIndex: number | null;
  selectedItemId: string | null;
  messages: ChatMessage[];
  itemErrors: Record<string, string>;
  selectDay: (day: number | null) => void;
  selectItem: (id: string) => void;
  updateItem: (id: string, patch: Partial<Pick<Item, "title">>) => void;
  reloadFromServer: (trip: Trip) => void;
  beginSave: () => void;
  saveSucceeded: (version: number) => void;
  saveFailed: (conflict: boolean, errors: Record<string, string>) => void;
  sendChat: (message: string) => void;
  chatSucceeded: (result: ChatResult) => void;
  chatFailed: () => void;
  applyPreview: () => void;
  discardPreview: () => void;
};
export const displayItinerary = (s: State) => s.preview ?? s.draft;
export const readOnly = (s: State) => s.mode !== "editing";
// API responses can serialize the same fields in different orders.
function snapshot(value: unknown) {
  return JSON.stringify(value, (_, v: unknown) =>
    v && typeof v === "object" && !Array.isArray(v)
      ? Object.fromEntries(
          Object.entries(v).sort(([a], [b]) => a.localeCompare(b)),
        )
      : v,
  );
}
export const isDirty = (s: State) =>
  s.baseline !== s.draft && snapshot(s.draft) !== snapshot(s.baseline);
export function previewChanges(draft: Itinerary, preview: Itinerary | null) {
  const index = (data: Itinerary) =>
    new Map(
      [...data.days.map((d) => d.items), data.unscheduled].flatMap(
        (items, day) =>
          items.map(
            (item, i) => [item.item_id, snapshot([item, day, i])] as const,
          ),
      ),
    );
  const changedItemIds = new Set<string>();
  let added = 0,
    removed = 0,
    changed = 0;
  if (preview) {
    const before = index(draft),
      after = index(preview);
    for (const [id, value] of after)
      if (before.get(id) !== value) {
        changedItemIds.add(id);
        if (before.has(id)) changed++;
        else added++;
      }
    for (const id of before.keys())
      if (!after.has(id)) {
        removed++;
        changedItemIds.add(id);
      }
  }
  return { added, removed, changed, changedItemIds };
}
export function editor(trip: Trip) {
  const baseline = { days: trip.days, unscheduled: trip.unscheduled };
  const status = trip.generation?.status;
  return createStore<State>((set, get) => ({
    baseline,
    draft: baseline,
    version: trip.version,
    preview: null,
    selectedDayIndex: 0,
    selectedItemId: null,
    messages: [],
    itemErrors: {},
    mode:
      status === "running" || status === "pending"
        ? "generating"
        : status === "failed"
          ? "generateFailed"
          : "editing",
    selectDay: (selectedDayIndex) =>
      set({ selectedDayIndex, selectedItemId: null }),
    selectItem: (selectedItemId) => set({ selectedItemId }),
    updateItem: (id, patch) => {
      const state = get();
      if (readOnly(state) || !patch.title?.trim()) return;
      const title = patch.title.trim();
      const itemErrors = { ...state.itemErrors };
      delete itemErrors[id];
      set({
        itemErrors,
        draft: {
          ...state.draft,
          days: state.draft.days.map((d) => ({
            ...d,
            items: d.items.map((item) =>
              item.item_id === id ? { ...item, title } : item,
            ),
          })),
        },
      });
    },
    reloadFromServer: (latest) =>
      set({
        baseline: { days: latest.days, unscheduled: latest.unscheduled },
        draft: { days: latest.days, unscheduled: latest.unscheduled },
        version: latest.version,
        preview: null,
        mode: "editing",
        itemErrors: {},
        selectedDayIndex: 0,
        selectedItemId: null,
        messages: [],
      }),
    beginSave: () => set({ mode: "saving" }),
    saveSucceeded: (version) =>
      set({ baseline: get().draft, version, mode: "editing", itemErrors: {} }),
    saveFailed: (conflict, itemErrors) =>
      set({ mode: conflict ? "conflict" : "editing", itemErrors }),
    sendChat: (content) =>
      set((s) => ({
        mode: "aiPending",
        messages: [...s.messages, { role: "user", content }],
      })),
    chatSucceeded: (result) =>
      set((s) => {
        const preview = result.proposed_itinerary ?? s.preview;
        return {
          mode: preview ? "previewing" : "editing",
          preview,
          messages: [
            ...s.messages,
            { role: "assistant", content: result.reply },
          ],
        };
      }),
    chatFailed: () => set({ mode: get().preview ? "previewing" : "editing" }),
    applyPreview: () => {
      const { mode, preview } = get();
      if (mode === "previewing" && preview)
        set({
          draft: preview,
          preview: null,
          mode: "editing",
          selectedItemId: null,
        });
    },
    discardPreview: () => {
      if (get().mode === "previewing")
        set({ preview: null, mode: "editing", selectedItemId: null });
    },
  }));
}
