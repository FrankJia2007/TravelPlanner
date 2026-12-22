export default function Button(props: React.ComponentProps<"button">) {
  return (
    <button
      className="cursor-pointer rounded-lg bg-primary px-6 py-3 font-semibold text-primary-foreground hover:opacity-90 disabled:cursor-wait disabled:opacity-60"
      {...props}
    />
  );
}
