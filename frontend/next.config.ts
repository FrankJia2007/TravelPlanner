import type { NextConfig } from "next";
const backend = process.env.BACKEND_URL?.replace(/\/$/, "");
const config: NextConfig = {
  agentRules: false,
  experimental: { agentUpgrade: false },
  devIndicators: false,
  async rewrites() {
    return backend
      ? [{ source: "/api/v1/:path*", destination: backend + "/api/v1/:path*" }]
      : [];
  },
};
export default config;
