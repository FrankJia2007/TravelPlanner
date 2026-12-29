export default function Select({
  className = "mt-2 block w-full rounded-md border bg-card p-3 font-normal",
  ...props
}: React.ComponentProps<"select">) {
  return <select className={className} {...props} />;
}
