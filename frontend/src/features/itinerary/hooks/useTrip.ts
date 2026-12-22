import { useEffect } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { generate, getTrip, getJob } from "@/lib/api/trips";
export function useTrip(tripId: string) {
  const client = useQueryClient();
  const {
    data: trip,
    error,
    refetch,
  } = useQuery({
    queryKey: ["trip", tripId],
    queryFn: () => getTrip(tripId),
    refetchOnWindowFocus: false,
  });
  const start = useMutation({
    mutationFn: () => generate(tripId),
    onSuccess: async () => {
      await refetch();
    },
  });
  const generation = trip?.generation;
  const active =
    generation?.status === "pending" || generation?.status === "running";
  const job = useQuery({
    queryKey: ["job", generation?.job_id],
    enabled: active,
    queryFn: () => getJob(generation!.job_id),
    refetchInterval: (q) =>
      ["failed", "succeeded"].includes(q.state.data?.status ?? "")
        ? false
        : 2000,
  });
  const status = job.data?.status;
  useEffect(() => {
    if (active && (status === "failed" || status === "succeeded"))
      void client.invalidateQueries({ queryKey: ["trip", tripId] });
  }, [status, active, client, tripId]);

  return {
    trip,
    error: error ?? job.error,
    retry: () => (job.error ? job.refetch() : refetch()),
    start,
    active,
  };
}
