export default function Tokyo() {
  return (
    <svg
      aria-hidden
      className="absolute inset-0 size-full"
      viewBox="0 0 600 540"
      preserveAspectRatio="xMidYMid slice"
    >
      <defs>
        <linearGradient id="sky" x2="0" y2="1">
          <stop stopColor="var(--transport-soft)" />
          <stop offset=".58" stopColor="var(--warning-soft)" />
          <stop offset="1" stopColor="var(--brand)" />
        </linearGradient>
        <filter id="grain">
          <feTurbulence
            baseFrequency=".5"
            numOctaves="3"
            stitchTiles="stitch"
          />
        </filter>
      </defs>
      <path fill="url(#sky)" d="M0 0h600v540H0z" />
      <circle cx="370" cy="201" r="82" fill="var(--brand)" />
      <g fill="var(--background)" opacity=".8">
        {[95, 132, 222, 248, 305].map((y, i) => (
          <rect
            key={y}
            x={i % 2 ? 340 : -55}
            y={y}
            rx="7"
            height={i + 5}
            width={180 + i * 50}
          />
        ))}
      </g>
      <path
        fill="var(--transport)"
        opacity=".65"
        d="M-90 369Q110 312 229 161L267 161Q372 310 650 357V470H0"
      />
      <path
        fill="var(--background)"
        d="M134 254Q185 222 229 161H267Q298 206 357 246L278 207 294 237 259 198 247 225 238 196 178 250 207 205Z"
      />
      <path
        fill="var(--attraction-ink)"
        opacity=".5"
        d="M0 280L103 330 171 319 287 364 499 300 600 320V540H0Z"
      />
      <g fill="var(--primary)">
        {Array.from({ length: 50 }, (_, i) => (
          <rect
            key={i}
            x={i * 13}
            y={392 - ((i * 31) % 52)}
            width="15"
            height="165"
            opacity=".6"
          />
        ))}
        <g transform="translate(433 140)">
          <path d="M-3 55L0 -52 4 55M-9 35H9V230H-9Z" />
          {[0, 1, 2, 3, 4].map((i) => (
            <g
              key={i}
              transform={
                "translate(0 " +
                (40 + i * 42) +
                ") scale(" +
                (0.74 + i * 0.11) +
                ")"
              }
            >
              <rect x="-47" width="94" height="52" fill="var(--restaurant)" />
              {[-37, -18, 0, 18, 37].map((x) => (
                <rect key={x} x={x - 5} y="20" width="10" height="24" />
              ))}
              <path d="M-88 8Q-58 14 0 -20 55 13 88 8L69 21H-69Z" />
              <path stroke="var(--brand)" d="M-67 22H67" />
            </g>
          ))}
        </g>
        <path d="M0 358 Q186 437 323 402L600 342V540H0Z" />
        {[0, 30, 63, 85, 144, 317, 530, 570, 602].map((x, i) => (
          <path
            key={x}
            transform={"translate(" + x + " " + (375 - ((i * 31) % 68)) + ")"}
            d="M0 -40L-20 9 -11 5 -34 39 -24 33 -50 83H50L23 33 34 39 11 5 20 9Z"
          />
        ))}
      </g>
      <path filter="url(#grain)" opacity=".18" d="M0 0h600v540H0z" />
    </svg>
  );
}
