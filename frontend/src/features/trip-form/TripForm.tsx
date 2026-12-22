"use client";
import Tokyo from "@/components/ui/Tokyo";
import { useState } from "react";
import type { Schema } from "@/lib/api/client";
import { useForm, Controller, useWatch } from "react-hook-form";
import { useMutation } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { z } from "zod";
import Button from "@/components/ui/Button";
import { createTrip } from "@/lib/api/trips";
import { mockEnabled } from "@/lib/api/client";
import CityAutocomplete from "./components/CityAutocomplete";
import DateRangePicker from "./components/DateRangePicker";
import TravelerCountInput from "./components/TravelerCountInput";
import BudgetInput from "./components/BudgetInput";
import PreferencesSection from "./components/PreferencesSection";
import type { City } from "@/lib/types/itinerary";
const fields = z.object({
  start_date: z.iso.date(),
  end_date: z.iso.date(),
  traveler_count: z.number().int().min(1).max(20),
  amount: z.number().nonnegative().nullable(),
});
const cities = mockEnabled
  ? [{ place_id: "ChIJ51cu8IcbXWARiRtXIothAS4", name: "Tokyo, Japan" }]
  : [];
export default function TripForm() {
  const [city, setCity] = useState<City | null>(cities[0] ?? null);
  const [prefs, setPrefs] = useState<Schema["Preferences"]>({
    styles: ["shopping"],
    pace: "relaxed",
    transport_modes: ["WALK"],
  });
  const router = useRouter();
  const {
    control,
    setValue,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<z.input<typeof fields>>({
    defaultValues: {
      start_date: "2027-03-10",
      end_date: "2027-03-12",
      traveler_count: 2,
      amount: 1200,
    },
  });
  const [startDate, endDate] = useWatch({
    control,
    name: ["start_date", "end_date"],
  });
  const create = useMutation({
    mutationFn: createTrip,
    onSuccess: (trip) => router.push("/trips/" + trip.trip_id),
  });
  const submit = handleSubmit((values) => {
    const result = fields.safeParse(values);
    if (!result.success)
      return setError("root", {
        message: "Check the dates, traveler count and budget.",
      });
    const { amount, ...data } = result.data;
    const span = Date.parse(data.end_date) - Date.parse(data.start_date);
    if (span < 0 || span >= 30 * 86400000)
      return setError("root", { message: "Choose a trip of 1 to 30 days." });
    if (city)
      create.mutate({
        ...data,
        city_place_id: city.place_id,
        budget: { currency: "USD", amount },
        preferences: prefs,
      });
  });
  return (
    <div className="mx-auto max-w-5xl p-4 lg:py-12">
      <div className="flex overflow-hidden rounded-xl border bg-card">
        <aside className="relative hidden w-2/5 md:block">
          <Tokyo />
          <div className="absolute inset-x-8 bottom-8 text-card">
            <div className="font-mono text-xs tracking-widest">
              JAPAN &nbsp; / &nbsp; 東京
            </div>
            <p className="text-5xl font-semibold tracking-tight">Tokyo</p>
          </div>
        </aside>
        <section className="flex-1 p-6 sm:p-10">
          <h1 className="tracking-tight">Plan a new trip</h1>
          <p className="mt-2 text-sm text-muted-foreground">
            Set your dates and choose how you like to travel.
          </p>
          <form
            onSubmit={submit}
            className="mt-7 grid gap-5 text-sm font-medium sm:grid-cols-2"
          >
            <CityAutocomplete
              options={cities}
              value={city}
              onChange={setCity}
            />
            <DateRangePicker
              startDate={startDate}
              endDate={endDate}
              onChange={(range) => {
                setValue("start_date", range.startDate);
                setValue("end_date", range.endDate);
              }}
            />
            <Controller
              control={control}
              name="traveler_count"
              render={({ field }) => (
                <TravelerCountInput
                  value={field.value}
                  onChange={field.onChange}
                />
              )}
            />
            <Controller
              control={control}
              name="amount"
              render={({ field }) => (
                <BudgetInput
                  value={{ currency: "USD", amount: field.value }}
                  onChange={(budget) => field.onChange(budget.amount)}
                />
              )}
            />
            <PreferencesSection value={prefs} onChange={setPrefs} />
            {(errors.root || create.error) && (
              <p role="alert" className="text-destructive sm:col-span-2">
                {errors.root?.message ?? create.error?.message}
              </p>
            )}
            <div className="grid sm:col-span-2">
              <Button disabled={!city || create.isPending}>
                {create.isPending ? "Creating…" : "Create trip →"}
              </Button>
            </div>
          </form>
        </section>
      </div>
    </div>
  );
}
