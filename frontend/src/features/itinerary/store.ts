import {
  chronological,
  activitySchema,
  itemsIn,
  locate,
  spliceItems,
} from "./activities";
import { createStore } from "zustand";
import type {
  Trip,
  Itinerary,
  Item,
  ItemPatch,
  MoveTarget,
  Day,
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
  | "checkingJob"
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
  addItem: (dayId: string, item: Item) => void;
  updateItem: (id: string, patch: ItemPatch) => void;
  moveItem: (id: string, target: MoveTarget) => void;
  removeItem: (id: string) => void;
  setHotel: (
    dayId: string,
    hotel: Day["hotel"],
    notes: Day["hotel_notes"],
  ) => void;
  receiveTrip: (trip: Trip) => void;
  checkJob: () => void;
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
function serverMode(trip: Trip): Mode {
  const status = trip.generation?.status;
  if (status === "running" || status === "pending") return "generating";
  if (
    status === "failed" &&
    !trip.unscheduled.length &&
    trip.days.every((day) => !day.items.length)
  )
    return "generateFailed";
  return "editing";
}
export function editor(trip: Trip) {
  const baseline = chronological({
    days: trip.days,
    unscheduled: trip.unscheduled,
  });

  return createStore<State>((set, get) => ({
    baseline,
    draft: baseline,
    version: trip.version,
    preview: null,
    selectedDayIndex: 0,
    selectedItemId: null,
    messages: [],
    itemErrors: {},
    mode: serverMode(trip),
    checkJob: () => set({ mode: "checkingJob" }),
    receiveTrip: (latest) => {
      const state = get();
      if (
        state.mode === "saving" ||
        state.mode === "aiPending" ||
        state.mode === "conflict" ||
        latest.version < state.version
      )
        return;
      const mode = serverMode(latest);
      if (mode === "generating") {
        set({ mode });
        return;
      }
      //后台刷新不能替换草稿或提升其版本
      if (isDirty(state) || state.preview) {
        if (latest.version !== state.version) set({ mode: "conflict" });
        else if (state.mode === "checkingJob" || state.mode === "generating")
          set({ mode: state.preview ? "previewing" : "editing" });
        return;
      }
      if (latest.version !== state.version) get().reloadFromServer(latest);
      else if (state.mode !== mode) set({ mode });
    },
    selectDay: (selectedDayIndex) =>
      set({ selectedDayIndex, selectedItemId: null }),
    selectItem: (selectedItemId) => set({ selectedItemId }),
    addItem: (dayId, item) => {
      const { draft } = get();
      const list = itemsIn(draft, dayId);
      if (readOnly(get()) || !list || locate(draft, item.item_id)) return;
      const fields = activitySchema(
        trip.budget.currency,
        !!item.place,
      ).safeParse(item);
      if (!fields.success) return;
      const next = spliceItems(draft, { dayId, index: list.length }, 0, {
        ...item,
        ...fields.data,
      });
      if (next) set({ draft: next, selectedItemId: item.item_id });
    },
    updateItem: (id, patch) => {
      const state = get();
      const src = locate(state.draft, id);
      if (readOnly(state) || !src) return;
      const fields = activitySchema(
        trip.budget.currency,
        !!src.item.place,
      ).safeParse({ ...src.item, ...patch });
      if (!fields.success) return;
      const draft = spliceItems(state.draft, src, 1, {
        ...src.item,
        ...fields.data,
      });
      const itemErrors = { ...state.itemErrors };
      delete itemErrors[id];
      if (draft) set({ draft, itemErrors });
    },
    moveItem: (id, target) => {
      const state = get();
      const src = locate(state.draft, id);
      if (readOnly(state) || !src) return;
      const rest = spliceItems(state.draft, src, 1);
      const draft = rest && spliceItems(rest, target, 0, src.item);
      if (!draft) return;
      const day = draft.days.findIndex((d) => d.day_id === target.dayId);
      set({
        draft,
        selectedItemId: id,
        selectedDayIndex:
          day < 0 || state.selectedDayIndex === null
            ? state.selectedDayIndex
            : day,
      });
    },
    removeItem: (id) => {
      const state = get();
      const src = locate(state.draft, id);
      if (readOnly(state) || !src) return;
      const draft = spliceItems(state.draft, src, 1);
      const itemErrors = { ...state.itemErrors };
      delete itemErrors[id];
      if (draft)
        set({
          draft,
          itemErrors,
          selectedItemId:
            state.selectedItemId === id ? null : state.selectedItemId,
        });
    },
    setHotel: (dayId, hotel, hotel_notes) => {
      const { draft } = get();
      if (readOnly(get()) || (hotel_notes?.length ?? 0) > 1000) return;
      set({
        draft: {
          ...draft,
          days: draft.days.map((day) =>
            day.day_id === dayId ? { ...day, hotel, hotel_notes } : day,
          ),
        },
      });
    },
    reloadFromServer: (latest) =>
      set({
        baseline: chronological({
          days: latest.days,
          unscheduled: latest.unscheduled,
        }),
        draft: chronological({
          days: latest.days,
          unscheduled: latest.unscheduled,
        }),
        version: latest.version,
        preview: null,
        mode: serverMode(latest),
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
        const preview = result.proposed_itinerary
          ? chronological(result.proposed_itinerary)
          : s.preview;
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
