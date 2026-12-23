# Travel Planner frontend

Run these commands from `frontend/` with Node.js 24 and Corepack. Copy the
example only on first setup if you have no local environment file.

```sh
cp -n .env.example .env.local
corepack pnpm install --frozen-lockfile
corepack pnpm dev --hostname 127.0.0.1
```

Open http://127.0.0.1:3000/trips/new. The development mock starts signed in.
Create a Tokyo trip and select **Generate with AI**. MSW returns sample activities
after polling. Reloading in the same tab keeps mock trips. Closing the tab
clears them. The login and registration forms at /login use a fixed demo user.

For backend integration, set NEXT_PUBLIC_USE_MOCK=false and BACKEND_URL to
the backend origin in .env.local, then restart. The city picker currently
uses a Tokyo fixture only in mock mode. Real creation is disabled until
Places Autocomplete is integrated.

Run `corepack pnpm gen:api` after changes to ../openapi.yaml. Run
`corepack pnpm typecheck` and `corepack pnpm lint` for static checks.
See [the component tree](AGENTS.md) and [design decisions](DESIGN.md) for editor behavior and planned mock scenarios.
