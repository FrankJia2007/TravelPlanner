"use client";

import { Component, useEffect, useRef, useState, type ReactNode } from "react";

import {
  APIProvider,
  Map as GoogleMap,
  AdvancedMarker,
  APILoadingStatus,
  useApiLoadingStatus,
  useAdvancedMarkerRef,
} from "@vis.gl/react-google-maps";

import {
  groupPins,
  pinColors,
  type MapPin,
  type Position,
} from "../model/markers";

import MapViewport from "./MapViewport";

// ============================================================
// 1. Define shared map props
// ============================================================

export type ItineraryMapProps = {
  pins: MapPin[];
  cityCenter: Position;
  viewKey: string;

  selectedKey: string | null;
  hoveredKey: string | null;

  onSelectPin: (pin: MapPin) => void;
  onHoverKey: (key: string | null) => void;

  onViewItinerary: () => void;

  onReloadMap: () => void;
  reloadDisabled: boolean;
};

// ============================================================
// 2. Map loading failure fallback
// ============================================================

function MapFailure({
  message,
  onReload,
  disabled,
}: {
  message: string;
  onReload: () => void;
  disabled: boolean;
}) {
  return (
    <div className="flex min-h-96 flex-col items-center justify-center gap-3 p-4 text-center">
      <p role="alert">{message}</p>

      <button
        className="rounded-md border px-4 py-2 disabled:opacity-50"
        disabled={disabled}
        onClick={onReload}
      >
        Reload map
      </button>

      {disabled && (
        <p className="text-sm">
          Save or discard edits and finish the current job before reloading.
        </p>
      )}

      <p className="text-sm text-muted-foreground">
        You can still use the itinerary list.
      </p>
    </div>
  );
}

// ============================================================
// 3. React error boundary
// ============================================================

class MapErrorBoundary extends Component<
  {
    children: ReactNode;
    fallback: ReactNode;
  },
  {
    failed: boolean;
  }
> {
  state = {
    failed: false,
  };

  static getDerivedStateFromError() {
    return {
      failed: true,
    };
  }

  render() {
    return this.state.failed ? this.props.fallback : this.props.children;
  }
}

// ============================================================
// 4. Render an individual marker or marker group
// ============================================================

function MarkerGroup({
  entries,
  selectedKey,
  hoveredKey,
  onSelectPin,
  onHoverKey,
}: {
  entries: MapPin[];
  selectedKey: string | null;
  hoveredKey: string | null;
  onSelectPin: (pin: MapPin) => void;
  onHoverKey: (key: string | null) => void;
}) {
  const selected = entries.find((p) => p.key === selectedKey);

  const highlighted = entries.some((p) => p.key === hoveredKey);

  // Prefer a current pin if a ghost shares its coordinates.
  const pin =
    selected ?? entries.find((p) => !p.key.startsWith("ghost:")) ?? entries[0];

  const ghost = pin.key.startsWith("ghost:");

  // AI diff colors have priority over ordinary category colors.
  const color =
    pin.diff === "removed"
      ? "bg-diff-removed"
      : pin.diff === "added"
        ? "bg-diff-added"
        : pin.diff === "changed"
          ? "bg-diff-changed"
          : pinColors[pin.kind];

  const symbol =
    pin.diff === "added" ? "+ " : pin.diff === "changed" && !ghost ? "~ " : "";

  // Support keyboard focus in addition to mouse hover.
  const [markerRef, marker] = useAdvancedMarkerRef();

  useEffect(() => {
    if (!marker) return;

    const focus = () => onHoverKey(pin.key);
    const blur = () => onHoverKey(null);

    marker.addEventListener("focusin", focus);
    marker.addEventListener("focusout", blur);

    return () => {
      marker.removeEventListener("focusin", focus);
      marker.removeEventListener("focusout", blur);
    };
  }, [marker, onHoverKey, pin.key]);

  return (
    <AdvancedMarker
      ref={markerRef}

      position={pin.position}

      title={entries
        .map((p) => p.title + " (Day " + p.dayNumber + ")")
        .join(", ")}

      zIndex={selected ? 200 : highlighted ? 100 : ghost ? 1 : 10}

      onClick={() => onSelectPin(pin)}

      onMouseEnter={() => onHoverKey(pin.key)}

      onMouseLeave={() => onHoverKey(null)}
    >
      <span
        className={
          "inline-flex min-h-8 items-center justify-center rounded-full border-2 border-card px-2 text-xs font-bold " +
          (pin.diff ? "text-primary " : "text-card ") +
          color +
          (selected || highlighted ? " ring-2 ring-brand" : "") +
          (ghost ? " opacity-80" : "")
        }
      >
        {symbol}

        {pin.kind === "hotel" ? "🛏" : pin.label}

        {entries.length > 1 ? " +" + (entries.length - 1) : ""}
      </span>
    </AdvancedMarker>
  );
}

// ============================================================
// 5. Check Google Maps API loading status
// ============================================================

function MapContent(
  props: ItineraryMapProps & {
    visible: boolean;
    mapId: string;
  },
) {
  const status = useApiLoadingStatus();

  if (
    status === APILoadingStatus.FAILED ||
    status === APILoadingStatus.AUTH_FAILURE
  ) {
    return (
      <MapFailure
        message="Google Maps could not load."
        onReload={props.onReloadMap}
        disabled={props.reloadDisabled}
      />
    );
  }

  if (status !== APILoadingStatus.LOADED) {
    return (
      <div role="status" className="grid min-h-96 place-items-center">
        Loading map…
      </div>
    );
  }

  return <LoadedMap {...props} />;
}

// ============================================================
// 6. Render the loaded map and selected marker details
// ============================================================

function LoadedMap({
  pins,
  cityCenter,
  viewKey,
  selectedKey,
  hoveredKey,
  onSelectPin,
  onHoverKey,
  onViewItinerary,
  visible,
  mapId,
}: ItineraryMapProps & {
  visible: boolean;
  mapId: string;
}) {
  const groups = groupPins(pins);

  const selectedGroup = groups.find((g) =>
    g.entries.some((p) => p.key === selectedKey),
  );

  return (
    <>
      <GoogleMap
        mapId={mapId}
        defaultCenter={cityCenter}
        defaultZoom={12}
        className="absolute inset-0"
        reuseMaps
      >
        <MapViewport
          viewKey={viewKey}
          visible={visible}
          cityCenter={cityCenter}
          pins={pins}
          selectedKey={selectedKey}
        />

        {groups.map((group) => (
          <MarkerGroup
            key={group.key}
            entries={group.entries}

            selectedKey={selectedKey}
            hoveredKey={hoveredKey}

            onSelectPin={onSelectPin}
            onHoverKey={onHoverKey}
          />
        ))}
      </GoogleMap>

      {pins.length === 0 && (
        <div className="absolute left-4 top-4 rounded-md bg-card p-3 text-sm">
          No mappable locations for this day.
        </div>
      )}

      {selectedGroup && (
        <div className="absolute inset-x-4 bottom-12 max-h-48 overflow-y-auto rounded-xl border bg-card p-3 text-sm shadow-pop">
          {selectedGroup.entries.map((pin) => (
            <button
              key={pin.key}

              onClick={() => onSelectPin(pin)}

              onMouseEnter={() => onHoverKey(pin.key)}

              onMouseLeave={() => onHoverKey(null)}

              onFocus={() => onHoverKey(pin.key)}

              onBlur={() => onHoverKey(null)}

              aria-pressed={selectedKey === pin.key}

              className="block w-full rounded-md p-2 text-left aria-pressed:bg-warning-soft"
            >
              <strong
                className={pin.key.startsWith("ghost:") ? "line-through" : ""}
              >
                Day {pin.dayNumber} · {pin.label} · {pin.title}
              </strong>

              {pin.details && (
                <span className="block text-muted-foreground">
                  {pin.details}
                </span>
              )}
            </button>
          ))}

          <button className="p-2 underline" onClick={onViewItinerary}>
            View in itinerary
          </button>
        </div>
      )}
    </>
  );
}

// ============================================================
// 7. Main ItineraryMap component
// ============================================================

export default function ItineraryMap(props: ItineraryMapProps) {
  const host = useRef<HTMLElement>(null);

  const [visible, setVisible] = useState(false);

  const [started, setStarted] = useState(false);

  // Do not initialize the map until its container is visible.
  useEffect(() => {
    const element = host.current;

    if (!element) return;

    const observer = new ResizeObserver(([entry]) => {
      const hasSize =
        entry.contentRect.width > 0 && entry.contentRect.height > 0;

      setVisible(hasSize);

      if (hasSize) {
        setStarted(true);
      }
    });

    observer.observe(element);

    return () => observer.disconnect();
  }, []);

  const apiKey = process.env.NEXT_PUBLIC_GOOGLE_MAPS_API_KEY;

  const mapId =
    process.env.NEXT_PUBLIC_GOOGLE_MAP_ID ||
    (process.env.NODE_ENV === "development" ? "DEMO_MAP_ID" : "");

  const fallback = (
    <MapFailure
      message="Map unavailable. Check the API key, Map ID and network."
      onReload={props.onReloadMap}
      disabled={props.reloadDisabled}
    />
  );

  return (
    <section
      ref={host}
      aria-label="Itinerary map"
      className="relative h-full min-h-96 flex-1 overflow-hidden bg-secondary"
    >
      {!apiKey || !mapId ? (
        fallback
      ) : started ? (
        <MapErrorBoundary fallback={fallback}>
          <APIProvider apiKey={apiKey}>
            <MapContent {...props} visible={visible} mapId={mapId} />
          </APIProvider>
        </MapErrorBoundary>
      ) : null}
    </section>
  );
}
