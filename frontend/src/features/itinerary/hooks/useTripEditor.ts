import { useEffect, useMemo, useState } from "react";
import { useStore } from "zustand";
import { useRouter } from "next/navigation";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import {
  editor,
  isDirty,
  readOnly,
  displayItinerary,
  previewChanges,
} from "../store";
import { ask, saveTrip } from "@/lib/api/editor";
import { getJob, getTrip } from "@/lib/api/trips";
import { ApiError } from "@/lib/api/client";
import type { Trip, Itinerary } from "@/lib/types/itinerary";

function errorsById(error: Error, data: Itinerary) {
  const errors: Record<string, string> = {};
  if (
    error instanceof ApiError &&
    error.code === "VALIDATION_ERROR" &&
    error.details
  ) {
    for (const [key, value] of Object.entries(error.details)) {
      const match = /^days\[(\d+)\]\.items\[(\d+)\]/.exec(key);
      const unscheduled = /^unscheduled\[(\d+)\]/.exec(key);
      const item = match
        ? data.days[Number(match[1])]?.items[Number(match[2])]
        : unscheduled && data.unscheduled[Number(unscheduled[1])];
      if (item) errors[item.item_id] = String(value);
    }
  }
  return errors;
}
export function useTripEditor(trip: Trip) {
  const [store] = useState(() => editor(trip));
  const state = useStore(store);
  const [timePending, setTimePending] = useState(false);
  useEffect(() => {
    store.getState().receiveTrip(trip);
  }, [store, trip]);
  const { draft, version, preview, mode } = state;
  const dirty = isDirty(state);
  const changes = useMemo(
    () => previewChanges(draft, preview),
    [draft, preview],
  );
  const client = useQueryClient();
  const router = useRouter();
  const checkJob = useMutation({
    mutationFn: () => getTrip(trip.trip_id),
    onSuccess: (latest) => {
      client.setQueryData(["trip", trip.trip_id], latest);
      store.getState().receiveTrip(latest);
    },
  });
  const save = useMutation({
    mutationFn: async () => {
      state.beginSave();
      return saveTrip(trip.trip_id, version, draft);
    },
    onSuccess: (r) => {
      state.saveSucceeded(r.version);
      client.setQueryData(["trip", trip.trip_id], {
        ...trip,
        ...draft,
        version: r.version,
      });
    },
    onError: (error) => {
      if (error instanceof ApiError && error.code === "JOB_IN_PROGRESS") {
        state.checkJob();
        checkJob.mutate();
        return;
      }
      state.saveFailed(
        error instanceof ApiError && error.code === "VERSION_CONFLICT",
        errorsById(error, draft),
      );
    },
  });
  const reload = useMutation({
    mutationFn: () => getTrip(trip.trip_id),
    onSuccess: (latest) => {
      state.reloadFromServer(latest);
      client.setQueryData(["trip", trip.trip_id], latest);
      save.reset();
    },
  });
  const chat = useMutation({
    mutationFn: async (content: string) => {
      state.sendChat(content);
      const current = store.getState();
      const { job_id } = await ask(
        trip.trip_id,
        current.messages,
        displayItinerary(current),
      );
      for (let i = 0; i <= 60; i++) {
        if (i) await new Promise((resolve) => setTimeout(resolve, 2000));
        const job = await getJob(job_id);
        if (job.status === "failed")
          throw new Error("Could not adjust the itinerary. Please try again.");
        if (job.result && "reply" in job.result) return job.result;
      }
      throw new Error("Still waiting for a reply. Try again later.");
    },

    onSuccess: state.chatSucceeded,
    onError: () => state.chatFailed(),
  });
  const locked = readOnly(state);
  const busy =
    mode === "checkingJob" ||
    mode === "generating" ||
    mode === "saving" ||
    mode === "aiPending";
  useEffect(() => {
    if (!dirty && !busy && !preview && !timePending) return;
    function warn(event: BeforeUnloadEvent) {
      event.preventDefault();
      event.returnValue = true;
    }
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty, busy, preview, timePending]);
  function leave() {
    if (locked || timePending) return;
    if (dirty)
      save.mutate(undefined, { onSuccess: () => router.push("/trips/new") });
    else router.push("/trips/new");
  }
  return {
    state,
    timePending,
    setTimePending,
    shown: displayItinerary(state),
    changes,
    dirty,
    locked,
    busy,
    save,
    checkJob,
    chat,
    reload,
    leave,
  };
}
