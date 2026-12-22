export default function Input({
  className = "mt-2 block w-full rounded-md border bg-card p-3 font-normal",
  ...props
}: React.ComponentProps<"input">) {
  return <input className={className} {...props} />;
}
