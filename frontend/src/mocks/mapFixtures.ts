import type { Item, Place } from "@/lib/types/itinerary";

type MockStop = {
  title: string;
  type: Item["type"];
  place: Place | null;
};

// Approximate coordinates for development/test fixtures only.
function stop(
  id: number,
  name: string,
  lat: number,
  lng: number,
  type: "attraction" | "restaurant" | "transport",
): MockStop {
  const place: Place = {
    place_id: "00000000-0000-4000-8000-" + String(id).padStart(12, "0"),
    name,
    category: type === "transport" ? "other" : type,
    lat,
    lng,
    resolved: true,
    tags: [],
  };

  return { title: name, type, place };
}

export const temple = stop(
  1,
  "Sensō-ji Temple",
  35.7148,
  139.7967,
  "attraction",
);

export const extraStop = stop(
  13,
  "Tokyo Tower",
  35.6586,
  139.7454,
  "attraction",
);

const unresolved: MockStop = {
  title: "Unresolved local spot",
  type: "custom",
  place: {
    place_id: "00000000-0000-4000-8000-000000000014",
    name: "Unresolved local spot",
    category: "other",
    lat: null,
    lng: null,
    resolved: false,
    tags: [],
  },
};

export const mockRoutes: MockStop[][] = [
  [
    temple,
    {
      title: "Free time",
      type: "custom",
      place: null,
    },
    stop(2, "Sumida Park", 35.7145, 139.808, "attraction"),
    stop(3, "Tokyo Skytree", 35.7101, 139.8107, "attraction"),
  ],
  [
    stop(4, "Ueno Park", 35.7156, 139.7745, "attraction"),
    stop(5, "Ameyoko food stop", 35.71, 139.7746, "restaurant"),
    unresolved,
    stop(6, "Akihabara Station", 35.6984, 139.7731, "transport"),
  ],
  [
    stop(7, "Kappabashi Street", 35.7135, 139.7888, "attraction"),
    stop(8, "Asakusa Culture Center", 35.7107, 139.7965, "attraction"),
    { ...temple },
    stop(9, "Ryogoku Museum area", 35.6967, 139.7963, "attraction"),
  ],
];

export const fixturePlaces = [...mockRoutes.flat(), extraStop].flatMap((s) =>
  s.place ? [s.place] : [],
);
