"use client";
import Brand from "@/components/ui/Brand";
import Tokyo from "@/components/ui/Tokyo";
import { useState } from "react";
import { useRouter } from "next/navigation";
import LoginForm from "@/features/auth/components/LoginForm";
export default function Login() {
  const [mode, setMode] = useState<"signin" | "signup">("signin");
  const router = useRouter();
  return (
    <main className="grid min-h-screen lg:grid-cols-2">
      <aside className="relative hidden lg:block">
        <Tokyo />
        <span className="absolute bottom-10 left-10 font-mono text-sm tracking-widest text-card">
          TYO &nbsp; / &nbsp; TOKYO, JAPAN
        </span>
      </aside>
      <section className="m-auto w-full max-w-md p-8">
        <Brand />

        <LoginForm
          mode={mode}
          onModeChange={setMode}
          onSuccess={() => router.replace("/trips/new")}
        />
      </section>
    </main>
  );
}
