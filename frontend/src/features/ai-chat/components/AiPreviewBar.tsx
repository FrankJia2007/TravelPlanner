import Button from "@/components/ui/Button";
export default function AiPreviewBar({
  reply,
  added,
  removed,
  changed,
  onApply,
  onDiscard,
  disabled,
}: {
  reply: string;
  added: number;
  removed: number;
  changed: number;
  onApply: () => void;
  onDiscard: () => void;
  disabled: boolean;
}) {
  return (
    <div className="flex flex-wrap items-center justify-center gap-5 bg-warning-soft p-3 text-sm">
      <strong title={reply}>AI preview</strong>
      <span>
        {added} added · {changed} changed · {removed} removed
      </span>
      <button
        className="cursor-pointer underline"
        disabled={disabled}
        onClick={onDiscard}
      >
        Discard
      </button>
      <Button disabled={disabled} onClick={onApply}>
        Apply
      </Button>
    </div>
  );
}
