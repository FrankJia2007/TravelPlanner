import { useState } from "react";
import type { Schema } from "@/lib/api/client";
// Approximate positions for each stop in the three demo routes.
const routes = [
  [
    [62, 23],
    [62, 32],
    [72, 40],
    [85, 33],
  ],
  [
    [26, 22],
    [31, 35],
    [23, 46],
    [35, 52],
  ],
  [
    [50, 26],
    [60, 40],
    [71, 32],
    [68, 60],
  ],
];
export type ItineraryMapProps = {
  days: Schema["Day"][];
  selectedDayIndex: number | null;
  selectedItemId: string | null;
  changedItemIds: ReadonlySet<string>;
  onSelectItem: (id: string) => void;
};
export default function ItineraryMap({
  days,
  selectedDayIndex,
  selectedItemId,
  changedItemIds,
  onSelectItem,
}: ItineraryMapProps) {
  const [scale, zoom] = useState(1);
  const pins = days
    .flatMap((day, index) =>
      selectedDayIndex === null || selectedDayIndex === index
        ? day.items.map((item, i) => ({
            item,
            i,
            pos: routes[index % routes.length][i],
          }))
        : [],
    )
    .filter((p) => p.pos && p.item.place?.resolved !== false);
  const current = pins.find((p) => p.item.item_id === selectedItemId);
  const center = current?.pos ?? [50, 45];
  return (
    <section
      aria-label="Tokyo map"
      className="relative h-full min-h-96 flex-1 overflow-hidden bg-secondary"
    >
      <div
        className="absolute inset-0 transition-transform"
        style={{
          transform: "scale(" + scale + ")",
          transformOrigin: center[0] + "% " + center[1] + "%",
        }}
      >
        <svg
          viewBox="0 0 500 650"
          preserveAspectRatio="none"
          aria-hidden
          className="absolute size-full"
        >
          <defs>
            <pattern
              id="streets"
              width="52"
              height="68"
              patternUnits="userSpaceOnUse"
              patternTransform="rotate(-15)"
            >
              <rect width="52" height="68" fill="var(--secondary)" />
              <path
                d="M0 0V68H52V0H0M17 0V68M39 0V35M0 35H52M0 17H17M17 53H52"
                fill="none"
                stroke="var(--card)"
                strokeWidth="2"
              />
            </pattern>
            <pattern
              id="blocks"
              href="#streets"
              patternTransform="rotate(13)"
            />
          </defs>
          <rect width="500" height="650" fill="url(#streets)" />
          <path
            fill="url(#blocks)"
            d="M0 0H240L159 337 326 650H0ZM350 0H500V650H420L320 370Z"
          />
          <g
            fill="var(--success-soft)"
            stroke="var(--success)"
            strokeOpacity=".18"
          >
            <path d="M60 156L83 78 141 55 171 107 132 183Z M275 119L326 111 327 150 281 167Z M334 184L359 165 384 211 361 219Z M61 479L157 445 198 527 97 560Z M363 409L403 395 424 462 376 466Z" />
          </g>
          <g fill="none" stroke="var(--attraction)" opacity=".3">
            <path
              strokeWidth="25"
              d="M501 -10Q482 118 385 186T303 343L340 503Q362 582 276 664"
            />
            <path
              strokeWidth="8"
              d="M-10 334Q123 308 161 349L312 386M345 517L510 486M364 213L510 173M409 204L510 634M227 660L285 581"
            />
          </g>
          <g fill="none" stroke="var(--card)" strokeWidth="6">
            {[
              "M0 90L158 140 328 96 510 114",
              "M0 214L140 235 351 184 520 233",
              "M0 308L141 291 343 230 500 270",
              "M37 0L166 320 204 660",
              "M253 0L174 316 342 650",
              "M0 441L319 365 510 332",
              "M0 580L337 471 510 450",
              "M308 0L286 109 277 194 317 312 242 443 202 650",
              "M406 0L311 262 44 550",
            ].map((d) => (
              <path key={d} d={d} />
            ))}
          </g>
          <path
            d="M95 0L151 197 172 334 212 430 200 650"
            fill="none"
            stroke="var(--muted-foreground)"
            strokeDasharray="5 2"
            strokeWidth="3"
            opacity=".5"
          />
          <polyline
            points={pins
              .map(({ pos }) => [pos[0] * 5, pos[1] * 6.5].join(","))
              .join(" ")}
            fill="none"
            stroke="var(--primary)"
            strokeWidth="3"
            strokeDasharray="5 4"
          />
        </svg>
        {[
          "UENO",
          "TAITO",
          "ASAKUSA",
          "SUMIDA",
          "AKIHABARA",
          "RYOGOKU",
          "NIHONBASHI",
          "TOKYO",
        ].map((n, i) => (
          <span
            key={n}
            className="absolute -translate-x-1/2 text-2xs font-semibold tracking-widest text-muted-foreground"
            style={{
              left: [21, 43, 61, 86, 26, 71, 47, 25][i] + "%",
              top: [29, 14, 47, 24, 56, 67, 78, 89][i] + "%",
            }}
          >
            {n}
          </span>
        ))}
        {pins.map(({ item, i, pos }) => (
          <button
            key={item.item_id}
            title={item.title ?? ""}
            aria-label={item.title ?? ""}
            aria-pressed={selectedItemId === item.item_id}
            onClick={() => onSelectItem(item.item_id)}
            style={{ left: pos[0] + "%", top: pos[1] + "%" }}
            data-changed={changedItemIds.has(item.item_id)}
            className="data-[changed=true]:ring-2 data-[changed=true]:ring-brand absolute size-8 -translate-1/2 cursor-pointer rounded-full border-2 border-card bg-primary font-bold text-card shadow-pop aria-pressed:z-10 aria-pressed:bg-brand aria-pressed:text-primary"
          >
            {i + 1}
          </button>
        ))}
      </div>
      <div className="absolute left-4 top-4 rounded-lg border bg-card px-3 py-2 text-xs font-semibold">
        Tokyo · Schematic map
      </div>
      <div className="absolute right-4 top-4 grid divide-y rounded-md border bg-card text-xl">
        {[1, -1].map((n) => (
          <button
            key={n}
            aria-label={n === 1 ? "Zoom in" : "Zoom out"}
            className="size-10 cursor-pointer disabled:text-muted-foreground"
            disabled={scale + n * 0.25 < 1 || scale + n * 0.25 > 2}
            onClick={() => zoom(scale + n * 0.25)}
          >
            {n === 1 ? "+" : "−"}
          </button>
        ))}
      </div>
      {current && (
        <div className="absolute inset-x-4 bottom-5 rounded-xl border bg-card p-4 text-sm shadow-pop">
          <strong>
            {current.i + 1}. {current.item.title}
          </strong>
          <p className="text-muted-foreground">
            {current.item.start_time} – {current.item.end_time}
          </p>
        </div>
      )}
    </section>
  );
}
