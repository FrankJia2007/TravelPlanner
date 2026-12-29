export default function Toast({ children }: { children: React.ReactNode }) {
  return (
    <div role="alert" className="bg-destructive-soft p-3 text-destructive-ink">
      {children}
    </div>
  );
}
