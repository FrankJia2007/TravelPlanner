"use client";
import Spinner from "@/components/ui/Spinner";
import {
  QueryClient,
  QueryClientProvider,
  useQuery,
} from "@tanstack/react-query";
import { useState } from "react";
import { initializeCsrf, mockEnabled } from "@/lib/api/client";
async function initialize() {
  if (mockEnabled) await (await import("@/mocks/browser")).start();
  // TODO(contract): Confirm CSRF initialization with Group 1.
  await initializeCsrf();
  return true;
}
export default function Providers({ children }: { children: React.ReactNode }) {
  const [client] = useState(() => new QueryClient());
  const init = useQuery(
    {
      queryKey: ["initialize"],
      queryFn: initialize,
      staleTime: Infinity,
      retry: false,
    },
    client,
  );
  return (
    <QueryClientProvider client={client}>
      {init.isSuccess ? (
        children
      ) : (
        <main className="p-10">
          {init.isError ? (
            <button onClick={() => init.refetch()}>
              {init.error.message} Retry
            </button>
          ) : (
            <Spinner label="Loading Travel Planner…" />
          )}
        </main>
      )}
    </QueryClientProvider>
  );
}
