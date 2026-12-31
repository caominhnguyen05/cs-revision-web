import { cache } from "react";
import { headers } from "next/headers";
import { auth } from "./auth";

/** The current session. The layout and the page share one lookup per request. */
export const getSession = cache(async () =>
  auth.api.getSession({ headers: await headers() })
);
