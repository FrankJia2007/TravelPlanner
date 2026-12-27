"use client";
import { useEffect, useMemo, useState } from "react";
import Button from "@/components/ui/Button";
import Spinner from "@/components/ui/Spinner";
import Toast from "@/components/ui/Toast";
import Modal from "@/components/ui/Modal";
import ItineraryMap from "../map/components/ItineraryMap";
import AiChatPanel from "../ai-chat/components/AiChatPanel";
import AiPreviewBar from "../ai-chat/components/AiPreviewBar";
import TripHeader from "./components/TripHeader";
import ItineraryPanel from "./components/ItineraryPanel";
import { useTrip } from "./hooks/useTrip";
import { useTripEditor } from "./hooks/useTripEditor";
import type { Trip } from "@/lib/types/itinerary";

import {
  buildPins,
  buildGhosts,
  itemKey,
  cardId,
  type MapPin,
} from "../map/model/markers";

export default function TripPage({ tripId }: { tripId: string }) {
  const { trip, error, retry, start, active } = useTrip(tripId);
  if (!trip)
    return error ? (
      <Button onClick={retry}>Reload trip</Button>
    ) : (
      <Spinner label="Loading itinerary…" />
    );
  const empty =
    !trip.unscheduled.length && trip.days.every((d) => !d.items.length);
  return (
    <>
      {error && (
        <Toast>
          {error.message}{" "}
          <button className="underline" onClick={retry}>
            Retry
          </button>
        </Toast>
      )}
      <Workspace
        key={tripId + (empty ? (trip.generation?.status ?? "empty") : "ready")}
        trip={trip}
        empty={empty}
        generating={active || start.isPending}
        generate={() => start.mutate()}
        failure={start.error?.message}
      />
    </>
  );
}
function Workspace({
  trip,
  empty,
  generating,
  generate,
  failure,
}: {
  trip: Trip;
  empty: boolean;
  generating: boolean;
  generate: () => void;
  failure?: string;
}) {
  const [tab, switchTo] = useState("Itinerary");
  const [confirmReload, setConfirmReload] = useState(false);

  const [hoveredKey, setHoveredKey] = useState<string | null>(null);

  const [extraKey, setExtraKey] = useState<string | null>(null);

  const [scrollTarget, setScrollTarget] = useState<{ key: string } | null>(
    null,
  );

  const {
    state,
    shown,
    dirty,
    locked,
    busy,
    changes,
    save,
    chat,
    reload,
    leave,
  } = useTripEditor(trip);
  const { mode, preview, messages, selectedDayIndex, selectedItemId } = state;
  const message = failure ?? save.error?.message ?? chat.error?.message;

  const pins = useMemo(
    () => buildPins(shown.days, selectedDayIndex, changes.diffById),
    [shown.days, selectedDayIndex, changes.diffById],
  );

  const ghosts = useMemo(
    () => buildGhosts(changes.diffById),
    [changes.diffById],
  );

  const markerLabels = useMemo(
    () =>
      new Map(
        pins
          .filter((p) => p.key.startsWith("item:"))
          .map((p) => [p.key.slice("item:".length), p.label]),
      ),
    [pins],
  );

  const selectedKey = selectedItemId ? itemKey(selectedItemId) : extraKey;

  useEffect(() => {
    if (!scrollTarget) return;

    const frame = requestAnimationFrame(() => {
      const element = document.getElementById(cardId(scrollTarget.key));

      if (element?.getClientRects().length) {
        element.scrollIntoView({
          block: "nearest",
          behavior: "smooth",
        });
      }
    });

    return () => cancelAnimationFrame(frame);
  }, [scrollTarget, tab, selectedDayIndex]);

  function selectItem(id: string) {
    setExtraKey(null);
    setScrollTarget(null);

    state.selectItem(id);
  }

  function selectExtra(key: string) {
    state.selectItem(null);

    setScrollTarget(null);
    setExtraKey(key);
  }

  function selectDay(index: number | null) {
    setExtraKey(null);
    setHoveredKey(null);
    setScrollTarget(null);

    state.selectDay(index);
  }

  function selectPin(pin: MapPin) {
    if (selectedDayIndex !== null && selectedDayIndex !== pin.dayIndex) {
      selectDay(pin.dayIndex);
    }

    if (pin.key.startsWith("item:")) {
      selectItem(pin.key.slice("item:".length));
    } else {
      selectExtra(pin.key);
    }

    setScrollTarget({
      key: pin.key,
    });
  }

  function clearMapInteraction() {
    setExtraKey(null);
    setHoveredKey(null);
    setScrollTarget(null);
  }

  const shared = {
    days: shown.days,

    selectedDayIndex,
    selectedItemId,
    selectedKey,
    hoveredKey,

    changedItemIds: changes.changedItemIds,
    diffById: changes.diffById,

    markerLabels,
    ghosts,

    onSelectItem: selectItem,
    onSelectExtra: selectExtra,
    onHoverKey: setHoveredKey,

    onViewMap: () => switchTo("Map"),
  };
  return (
    <div className="flex min-h-screen flex-col lg:h-[calc(100dvh-var(--spacing-header))] lg:min-h-0">
      <TripHeader
        trip={trip}
        readOnly={(locked && mode !== "generateFailed") || generating}
        isDirty={dirty}
        isSaving={mode === "saving"}
        onSave={() => save.mutate()}
        onLeave={leave}
        empty={empty}
      />
      {message && (
        <Toast>
          {message}{" "}
          {mode === "conflict" && (
            <button
              className="underline"
              onClick={() => setConfirmReload(true)}
            >
              Reload
            </button>
          )}
        </Toast>
      )}
      {confirmReload && (
        <Modal
          title="Discard unsaved edits?"
          onClose={() => setConfirmReload(false)}
        >
          {reload.error && <Toast>{reload.error.message}</Toast>}
          <p>Reloading replaces this draft with the saved trip.</p>
          <div className="mt-4 flex justify-between">
            <button onClick={() => setConfirmReload(false)}>Keep draft</button>
            <Button
              disabled={reload.isPending}
              onClick={() =>
                reload.mutate(undefined, {
                  onSuccess: () => {
                    clearMapInteraction();
                    setConfirmReload(false);
                  },
                })
              }
            >
              Reload
            </Button>
          </div>
        </Modal>
      )}
      {preview && (
        <AiPreviewBar
          reply={messages.at(-1)?.content ?? ""}
          {...changes}
          disabled={busy}
          onApply={() => {
            clearMapInteraction();
            state.applyPreview();
          }}

          onDiscard={() => {
            clearMapInteraction();
            state.discardPreview();
          }}
        />
      )}
      <nav className="flex justify-center gap-5 border-b bg-card xl:hidden">
        {["Itinerary", "Map", "AI chat"].map((t) => (
          <button
            key={t}
            className="cursor-pointer border-b-2 border-transparent py-3 text-sm font-medium aria-pressed:border-brand"
            aria-pressed={tab === t}
            onClick={() => switchTo(t)}
          >
            {t}
          </button>
        ))}
      </nav>
      <div className="flex min-h-0 flex-1">
        <section
          className={
            (tab === "Itinerary" ? "block " : "hidden ") +
            "w-full overflow-y-auto border-r bg-card p-5 lg:block lg:w-panel"
          }
        >
          <ItineraryPanel
            {...shared}
            empty={empty}
            generation={trip.generation}
            generating={generating}
            onRetry={generate}
            onSelectDay={selectDay}
            onUpdateItem={state.updateItem}
            itemErrors={state.itemErrors}
            readOnly={locked}
          />
        </section>
        <div
          className={
            (tab === "Map" ? "block " : "hidden ") +
            (tab === "AI chat" ? "" : "lg:block ") +
            "min-w-0 flex-1 xl:block"
          }
        >
          <ItineraryMap
            pins={pins}

            cityCenter={{
              lat: trip.city_lat,
              lng: trip.city_lng,
            }}

            viewKey={trip.trip_id + ":" + (selectedDayIndex ?? "all")}

            selectedKey={selectedKey}
            hoveredKey={hoveredKey}

            onSelectPin={selectPin}
            onHoverKey={setHoveredKey}

            onViewItinerary={() => {
              switchTo("Itinerary");

              if (selectedKey) {
                setScrollTarget({
                  key: selectedKey,
                });
              }
            }}

            reloadDisabled={dirty || busy || generating || !!preview}

            onReloadMap={() => window.location.reload()}
          />
        </div>
        <div
          className={
            (tab === "AI chat" ? "block " : "hidden ") +
            "w-full border-l lg:flex-1 xl:block xl:w-chat xl:flex-none"
          }
        >
          <AiChatPanel
            messages={messages}
            onSend={(v) => {
              clearMapInteraction();
              chat.mutate(v);
            }}
            status={
              chat.isPending ? "pending" : chat.isError ? "failed" : "idle"
            }
            disabled={busy || generating || mode === "conflict" || empty}
            empty={empty}
          />
        </div>
      </div>
    </div>
  );
}
