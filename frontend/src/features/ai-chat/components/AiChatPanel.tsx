import Input from "@/components/ui/Input";
import { useState } from "react";
import type { Schema } from "@/lib/api/client";
export default function AiChatPanel({
  messages,
  onSend,
  status,
  disabled,
  empty = false,
}: {
  messages: Schema["ChatMessage"][];
  status: "idle" | "pending" | "failed";
  disabled: boolean;
  onSend: (text: string) => void;
  empty?: boolean;
}) {
  const busy = status === "pending";
  const [text, set] = useState("");
  return (
    <section className="flex h-full min-h-96 flex-col bg-card p-5">
      <h2 className="flex items-center gap-3 text-lg">
        <span className="grid size-9 place-items-center rounded-xl bg-primary text-xl text-brand">
          ✦
        </span>
        AI assistant
      </h2>
      <div
        className="my-5 flex-1 space-y-4 overflow-auto text-sm leading-relaxed"
        aria-live="polite"
      >
        <p className="rounded-xl rounded-tl-sm bg-secondary p-4">
          {empty
            ? "Generate a first itinerary, then we can adjust each day together."
            : "How would you like to change your Tokyo trip?"}
        </p>
        {messages.map((m, i) => (
          <p
            key={i}
            className={
              m.role === "user"
                ? "ml-6 rounded-xl bg-primary p-3 text-card"
                : "mr-4 rounded-xl bg-secondary p-3"
            }
          >
            {m.content}
          </p>
        ))}
        {busy && <p>Working on your trip…</p>}
      </div>
      {!empty && (
        <div className="mb-4 flex flex-wrap gap-2">
          {["Start an hour later", "Make each day lighter"].map((s) => (
            <button
              disabled={disabled || busy}
              key={s}
              className="cursor-pointer rounded-full border px-3 py-2 text-xs font-medium hover:bg-secondary"
              onClick={() => onSend(s)}
            >
              {s} ↗
            </button>
          ))}
        </div>
      )}
      <form
        className="flex items-center gap-2 rounded-xl border bg-background p-2 focus-within:ring-2"
        onSubmit={(e) => {
          e.preventDefault();
          if (!disabled && !busy && !empty && text.trim()) {
            onSend(text.trim());
            set("");
          }
        }}
      >
        <Input
          className="min-w-0 flex-1 p-2 text-sm outline-none"
          aria-label="Message"
          value={text}
          onChange={(e) => set(e.target.value)}
          disabled={disabled || empty || busy}
          maxLength={2000}
          placeholder="Ask for a change…"
        />
        <button
          disabled={disabled || busy || empty || !text.trim()}
          aria-label="Send"
          className="size-9 cursor-pointer rounded-lg bg-primary text-lg text-card disabled:opacity-40"
        >
          ↑
        </button>
      </form>
    </section>
  );
}
