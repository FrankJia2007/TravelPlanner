import { setupWorker } from "msw/browser";
import { handlers } from "./handlers";
const worker = setupWorker(...handlers);
export const start = () =>
  worker.start({ quiet: true, onUnhandledRequest: "bypass" });
