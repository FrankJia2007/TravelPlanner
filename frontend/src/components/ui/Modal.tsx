import { useEffect, useRef } from "react";
export default function Modal({
  title,
  children,
  onClose,
}: {
  title: string;
  children: React.ReactNode;
  onClose: () => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    dialog.current?.showModal();
  }, []);
  return (
    <dialog
      ref={dialog}
      aria-label={title}
      onCancel={onClose}
      className="m-auto max-w-sm rounded-xl border bg-card p-6 text-foreground backdrop:bg-primary/30"
    >
      <h2 className="mb-4">{title}</h2>
      {children}
    </dialog>
  );
}
