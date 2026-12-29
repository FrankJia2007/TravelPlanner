"use client";
import ActivityDialog from "./components/ActivityDialog";
import { customActivity, overlapWarnings } from "./activities";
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
        key={tripId}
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
  const [addDay, setAddDay] = useState<string | null>(null);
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
    timePending,
    setTimePending,
    dirty,
    locked,
    busy,
    changes,
    save,
    checkJob,
    chat,
    reload,
    leave,
  } = useTripEditor(trip);
  const { mode, preview, messages, selectedDayIndex, selectedItemId } = state;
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
  const message =
    mode === "conflict"
      ? "The saved trip has changed. Your draft is still here."
      : mode === "checkingJob"
        ? (checkJob.error?.message ?? "Checking AI job status…")
        : (failure ??
          (save.error &&
          "code" in save.error &&
          save.error.code === "JOB_IN_PROGRESS"
            ? undefined
            : save.error?.message) ??
          chat.error?.message);
  const canGenerate = empty && !dirty && !preview && !busy;
  const destinations = [
    ...shown.days.map((day) => ({
      dayId: day.day_id,
      label: "Day " + day.day_index,
      size: day.items.length,
    })),
    {
      dayId: "unscheduled",
      label: "Unscheduled",
      size: shown.unscheduled.length,
    },
  ];
  function canSwitch() {
    return (
      !timePending ||
      window.confirm(
        "Discard unapplied time changes? Cancel to go back and apply them.",
      )
    );
  }
  function clearMapInteraction() {
    setExtraKey(null);
    setHoveredKey(null);
    setScrollTarget(null);
  }

  function selectItem(id: string) {
    if (id === selectedItemId) return;

    if (!canSwitch()) return;

    clearMapInteraction();

    state.selectItem(id);
  }

  function selectExtra(key: string) {
    if (selectedKey === key) return;

    if (!canSwitch()) return;

    clearMapInteraction();

    state.selectItem(null);
    setExtraKey(key);
  }

  function selectDay(index: number | null) {
    if (!canSwitch()) return;

    clearMapInteraction();

    state.selectDay(index);
  }

  function selectPin(pin: MapPin) {
    const differentDay =
      selectedDayIndex !== null && selectedDayIndex !== pin.dayIndex;

    const differentSelection = selectedKey !== pin.key;

    if ((differentDay || differentSelection) && !canSwitch()) {
      return;
    }

    if (differentDay) {
      state.selectDay(pin.dayIndex);
      setHoveredKey(null);
    }

    if (differentDay || differentSelection) {
      setExtraKey(null);

      if (pin.key.startsWith("item:")) {
        state.selectItem(pin.key.slice("item:".length));
      } else {
        state.selectItem(null);
        setExtraKey(pin.key);
      }
    }

    setScrollTarget({
      key: pin.key,
    });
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
        readOnly={locked || generating || timePending}
        timePending={timePending}
        isDirty={dirty}
        isSaving={mode === "saving"}
        onSave={() => save.mutate()}
        onLeave={leave}
        empty={empty && !dirty}
      />
      {message && (
        <Toast>
          {message}{" "}
          {mode === "checkingJob" && checkJob.isError && (
            <button className="underline" onClick={() => checkJob.mutate()}>
              Retry
            </button>
          )}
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
          onClose={reload.isPending ? undefined : () => setConfirmReload(false)}
        >
          {reload.error && <Toast>{reload.error.message}</Toast>}
          <p>Reloading replaces this draft with the saved trip.</p>
          <div className="mt-4 flex justify-between">
            <button
              disabled={reload.isPending}
              className="disabled:opacity-40"
              onClick={() => setConfirmReload(false)}
            >
              Keep draft
            </button>
            <Button
              aria-live="polite"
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
              {reload.isPending ? "Reloading…" : "Reload"}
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
          {addDay && !locked && !generating && (
            <ActivityDialog
              currency={trip.budget.currency}
              onClose={() => setAddDay(null)}
              onSubmit={(fields) => {
                clearMapInteraction();

                state.addItem(addDay, customActivity(fields));
              }}
            />
          )}
          <ItineraryPanel
            {...shared}
            currency={trip.budget.currency}
            warnings={overlapWarnings(shown.days)}
            destinations={destinations}
            unscheduled={shown.unscheduled}
            onTimePending={setTimePending}
            onAddItem={(day) => {
              if (canSwitch()) setAddDay(day);
            }}
            onMoveItem={(id, target) => {
              if (!canSwitch()) return;

              clearMapInteraction();

              state.moveItem(id, target);
            }}
            onRemoveItem={(id) => {
              clearMapInteraction();
              state.removeItem(id);
            }}
            empty={canGenerate || (empty && generating)}
            generation={trip.generation}
            generating={generating}
            onRetry={generate}
            onSelectDay={selectDay}
            onUpdateItem={state.updateItem}
            itemErrors={state.itemErrors}
            readOnly={locked || generating}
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

            reloadDisabled={
              dirty || busy || generating || !!preview || timePending
            }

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
            disabled={
              timePending || busy || generating || mode === "conflict" || empty
            }
            empty={empty}
          />
        </div>
      </div>
    </div>
  );
}
