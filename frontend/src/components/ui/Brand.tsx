export default function Brand() {
  return (
    <strong className="flex items-center gap-2 text-lg tracking-tight text-primary">
      <svg aria-hidden width="34" height="34" viewBox="0 0 36 36">
        <rect width="36" height="36" rx="11" fill="currentColor" />
        <path d="M6 17 30 6 20 30 16 20 26 10 14 18Z" fill="var(--brand)" />
      </svg>
      Travel Planner
    </strong>
  );
}
