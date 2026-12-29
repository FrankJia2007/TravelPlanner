"use client";

import { useEffect, useRef } from "react";
import { useMap } from "@vis.gl/react-google-maps";
import type { MapPin, Position } from "../model/markers";

export default function MapViewport({
  viewKey,
  visible,
  cityCenter,
  pins,
  selectedKey,
}: {
  viewKey: string;
  visible: boolean;
  cityCenter: Position;
  pins: MapPin[];
  selectedKey: string | null;
}) {
  const map = useMap();

  const fitted = useRef<{
    map: NonNullable<ReturnType<typeof useMap>>;
    key: string;
    hasPoints: boolean;
  } | null>(null);

  const { lat, lng } = cityCenter;

  useEffect(() => {
    if (!map || !visible) return;

    // Do not include ghost markers in the default viewport.
    const points = pins
      .filter((p) => !p.key.startsWith("ghost:"))
      .map((p) => p.position);

    const unique = Array.from(
      new Map(points.map((p) => [p.lat + "," + p.lng, p])).values(),
    );

    const previous = fitted.current;

    const needsFit =
      !previous ||
      previous.map !== map ||
      previous.key !== viewKey ||
      previous.hasPoints !== unique.length > 0;

    if (!needsFit) return;

    fitted.current = {
      map,
      key: viewKey,
      hasPoints: unique.length > 0,
    };

    if (!unique.length) {
      map.setCenter({ lat, lng });
      map.setZoom(12);
    } else if (unique.length === 1) {
      map.setCenter(unique[0]);
      map.setZoom(15);
    } else {
      const lats = unique.map((p) => p.lat);
      const lngs = unique.map((p) => p.lng);

      map.fitBounds(
        {
          north: Math.max(...lats),
          south: Math.min(...lats),
          east: Math.max(...lngs),
          west: Math.min(...lngs),
        },
        64,
      );
    }
  }, [map, visible, viewKey, pins, lat, lng]);

  const selected = pins.find((p) => p.key === selectedKey);

  const selectedLat = selected?.position.lat;
  const selectedLng = selected?.position.lng;

  useEffect(() => {
    if (!map || !visible || selectedLat == null || selectedLng == null) {
      return;
    }

    const position = {
      lat: selectedLat,
      lng: selectedLng,
    };

    const bounds = map.getBounds();

    if (bounds && !bounds.contains(position)) {
      map.panTo(position);
    }
  }, [map, visible, selectedKey, selectedLat, selectedLng]);

  return null;
}
