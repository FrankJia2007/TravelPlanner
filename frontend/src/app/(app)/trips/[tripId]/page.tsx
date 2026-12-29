import TripPage from "@/features/itinerary/TripPage";
export default async function Page({
  params,
}: {
  params: Promise<{ tripId: string }>;
}) {
  return <TripPage tripId={(await params).tripId} />;
}
