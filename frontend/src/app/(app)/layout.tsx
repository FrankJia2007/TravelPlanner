"use client";
import Brand from "@/components/ui/Brand";
import { useQuery } from "@tanstack/react-query";
import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { currentUser } from "@/lib/api/auth";
import { ApiError } from "@/lib/api/client";
export default function Guard({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const user = useQuery({
    queryKey: ["me"],
    queryFn: currentUser,
    retry: false,
  });
  useEffect(() => {
    if (user.error instanceof ApiError && user.error.status === 401)
      router.replace("/login");
  }, [router, user.error]);
  if (!user.data)
    return <p className="p-8">{user.error?.message ?? "Loading…"}</p>;
  return (
    <>
      <header className="border-b bg-card">
        <div className="mx-auto flex h-header  items-center justify-between px-6">
          <Brand />
          <span className="hidden text-sm text-muted-foreground sm:block">
            {user.data.email}
          </span>
        </div>
      </header>
      <main className="min-w-0">{children}</main>
    </>
  );
}
