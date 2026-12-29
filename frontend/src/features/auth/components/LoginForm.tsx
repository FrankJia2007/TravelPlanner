import { useMutation, useQueryClient } from "@tanstack/react-query";
import { authenticate } from "@/lib/api/auth";
import { mockEnabled, type Schema } from "@/lib/api/client";
import Button from "@/components/ui/Button";
import Input from "@/components/ui/Input";
type Mode = "signin" | "signup";
export default function LoginForm({
  mode,
  onModeChange,
  onSuccess,
}: {
  mode: Mode;
  onModeChange: (mode: Mode) => void;
  onSuccess: () => void;
}) {
  const signup = mode === "signup";
  const client = useQueryClient();
  const auth = useMutation({
    mutationFn: (data: Schema["SignInRequest"]) => authenticate(data, signup),
    onSuccess: (user) => {
      client.setQueryData(["me"], user);
      onSuccess();
    },
  });

  return (
    <>
      <h1 className="mt-12 tracking-tight">
        {signup ? "Create your account" : "Welcome back"}
      </h1>
      <p className="mt-2 text-muted-foreground">
        {signup
          ? "Start planning your first trip."
          : "Sign in to continue planning."}
      </p>
      <form
        className="my-6 grid gap-4"
        onSubmit={(e) => {
          e.preventDefault();
          const data = new FormData(e.currentTarget);
          auth.mutate({
            email: String(data.get("email")),
            password: String(data.get("password")),
          });
        }}
      >
        <label>
          Email
          <Input
            className="mt-2 bg-card w-full rounded-md border p-3"
            type="email"
            name="email"
            required
            defaultValue={mockEnabled ? "traveler@example.com" : ""}
          />
        </label>
        <label>
          Password
          <Input
            className="mt-2 bg-card w-full rounded-md border p-3"
            type="password"
            name="password"
            required
            minLength={signup ? 8 : 1}
            defaultValue={mockEnabled ? "demo-only" : ""}
          />
        </label>
        {auth.error && <p role="alert">{auth.error.message}</p>}
        <Button disabled={auth.isPending}>
          {signup ? "Create account" : "Sign in"}
        </Button>
      </form>
      <button
        className="cursor-pointer text-sm font-medium underline"
        onClick={() => {
          auth.reset();
          onModeChange(signup ? "signin" : "signup");
        }}
      >
        {signup ? "Sign in" : "Create account"}
      </button>
    </>
  );
}
